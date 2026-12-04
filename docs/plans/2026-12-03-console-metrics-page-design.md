# Console metrics page — design

**Date:** 2026-12-03
**Status:** Draft, awaiting Pat's approval

## Intent

Browse what the running Prometheus has collected without leaving the console and without
opening Prometheus's own UI or writing PromQL. The first use is diagnostic (a page fails —
which checks were violated, where, since when); the second is showing the app's
observability as part of demonstrating the engineering behind it.

## Goals

- One console page, `/admin/metrics`, for exploring the running Prometheus's error metrics
  by their tags, over **curated** metrics and tags (no PromQL from the browser).
- SVG **bar charts** (Pat prefers bars to lines), rendered on the server: ranked bars per
  tag value, and stacked bars over time.
- Access to every tag the metrics carry: group by any tag, filter on any value.
- The page works when Prometheus is down: it says so, and the failure is observed.

## Non-goals

- A query box or any user-supplied PromQL. The browser picks a source, a group-by tag,
  filter values and a window, all validated; it never sends query text.
- Public access. The page is admin-only for now (see *Exposure* below).
- Grafana, a client-side chart library, zoom/pan.
- New metrics. This reads what is already scraped.

## Anti-goals

- Vendor types (Prometheus client, JSON shapes) leaking into the console controller.
- A page that turns a Prometheus outage into a console 500.
- A view that, if later made public, would reveal account-enumeration signals or
  visitors' search text without someone deciding so.

## Constraints

- Prometheus runs as the `prometheus` compose service on `:9090` (published to
  `127.0.0.1:9090` locally and in production). The app is on the `internal` network only;
  Prometheus is on `internal` and `default`, so the app reaches `http://prometheus:9090`
  with no network change. The call is plain HTTP, so the `https.proxyHost` egress proxy
  (ADR-029) does not apply. Run outside Docker (`spring-boot:run`) the address is
  `http://localhost:9090`; the address is configuration, not code.
- Prometheus has `mem_limit: 256m`; every query is server-built and bounded (range ≤ 24h,
  about 24 buckets per time chart, topk caps on series count).
- Observability rules (`docs/observability-standards.md`): the adapter's failures are
  noticed through the Observer, never swallowed; the console decides how to render.
- CLAUDE.md non-negotiables: versions in the root pom only, no `var`, no star imports,
  IntelliJ format, rewrite gate clean.

## Approaches considered

1. **Console page that queries Prometheus's HTTP API (chosen).** Fixed named views; the
   app queries `/api/v1/query` and `/api/v1/query_range` and renders tables and SVG.
   Fits the existing `/admin/*` pages (`AdminResilienceController` pattern: read live
   state, render JTE, no vendor imports in the controller).
2. **Reverse-proxy Prometheus's own UI under `/admin/prometheus/**`.** Cheap and complete,
   but it is still Prometheus's UI and PromQL — what Pat wants to avoid — and the UI
   assumes it is served at the root.
3. **Grafana.** Real dashboards, but another service with its own login, too heavy for a
   one-operator app.

Charts: **server-rendered inline SVG bar charts (chosen)** over a vendored chart library (uPlot /
Chart.js). SVG needs no JS and no third-party asset outside the root-pom version rule; the
trade is no zoom/pan, and hover is an SVG `<title>` per bar.

## The page: an error explorer

The purpose is to find **where errors are occurring** and estimate the root cause from the
tags, e.g. a failing insect page. So the page is an explorer over the tags, not a set of
fixed dashboards.

**Two error sources, side by side, same window** (1h / 6h / 24h):

- **Checks** — `naturalist_invariant_check_total{outcome="violated"}`. Tags: `class`,
  `method`, `name`, `constraint`, `kind` (argument / state / caught), `exception`,
  `handling`, `level`.
- **Requests** — `http_server_requests_seconds_count`. Tags: `uri`, `status`, `method`,
  `exception`, `outcome`.

**How it works:**

1. Pick a source and a **group-by tag** (default: checks by `class`, requests by `uri`).
   A horizontal **bar chart** ranks the tag values by count in the window.
2. **Click a bar** to add that value as a filter (`class=ConsoleErrorController`), then
   group by another tag. Filters show as removable chips; the whole state is in the URL
   (`?source=checks&by=name&class=ConsoleErrorController&window=6h`), so a diagnosis is a
   link you can keep.
3. Under the bars, a **vertical bar chart over time** (about 24 buckets across the window,
   stacked by the top 5 values of the group-by tag) answers "when did this start".
4. Under that, a **table of every matching series with all its tags**, so nothing the
   metric carries is hidden behind the grouping.
5. A filter on a tag both sources carry (`exception`) can be carried to the other source
   with one click, to line up a 500 with the check that caught it.

**Worked example (data in the local Prometheus on 2026-12-03):** requests grouped by `uri`
show `/insects/orders/{name}` → `status=500`, `exception=BadSqlGrammarException`. Carrying
`exception` to checks shows `class=ConsoleErrorController`, `kind=caught`,
`handling=swallowed`, `name=ConsoleErrorController.error.unhandled.$Proxy128.selectByNaturalistAndSubjects`
— a MyBatis mapper's SQL failing, so the redirect is the error page. (The `$Proxy128` in
the tag is an existing-code observability gap: the mapper interface name would read
better. Not in scope here.)

**Health** — a second, smaller section: JVM heap and DB connections (current, as bars
against their max) and free disk per path (bar against total). No explorer.

**What the browser may send** — nothing free-form. `source` and `by` come from fixed
enums (each source's tag list is fixed in code); filter values and `window` are validated:
`window` against the fixed set, each filter value against the label values Prometheus
returns for that tag (`/api/v1/label/<tag>/values`, the whole retention, so links stay
valid when the window changes). An unknown value shows a message on the page, never an
error page; a filter that matches nothing shows an empty chart saying so. PromQL is built
only by the server from those validated parts, with label values escaped.

*(Claude's call)* The explorer is one view per request (the URL is the state); health
loads beside it. Each section carries its own result, so a failed query shows "Prometheus
did not answer" in that section while the others render.

## Shape of the code

- **Port** `MetricsSource`, an interface returning plain records: instant vector
  (`labels → value`), range series (`labels → [(time, value)]`) and label values. No
  Prometheus types. *(Claude's call, at planning)* It lives in the console's own package
  `com.naturalist.console.metrics`, with its Prometheus implementation beside it, not in a
  kernel plus an `adapters/metrics-prometheus` module: the console is its only caller and
  already an adapter, `RestClient` and Jackson are already on its classpath, and a module
  for one caller is the layer Pat pushes back on. The interface stays, so tests swap in a
  fake and the controller never sees Prometheus JSON. Moving it out later is mechanical.
  Base URL from `naturalist.metrics.prometheus.url`. Short connect/read timeouts.
- **PromQL** is built in one place (`ExplorerQuery`) from validated parts. Nothing else
  builds PromQL.
- **Controller** `AdminMetricsController` in `com.naturalist.console.admin`, JTE template
  `admin/metrics.jte`, linked from `admin/nav.jte`. `/admin/**` is already `hasRole("ADMIN")`.
  **Changed 2026-12-03 (Pat):** the page is `/metrics` for any signed-in naturalist —
  `MetricsController` in `com.naturalist.console.metrics`, templates under `metrics/`, linked
  from the primary nav for signed-in visitors. `anyRequest().authenticated()` already covers it.
  Exposure notes: PL-24.
- **SVG chart builder**: a small pure-Java class turning ranked values and time buckets into
  an SVG bar model (scaled bars, stacking, axis ticks, legend), rendered by a JTE fragment. Unit-tested on its geometry.
- **Prometheus down / error answer**: the adapter notices the failure through the Observer
  and returns an empty-with-reason result. *(Claude's call)* Failure is per section (see the
  page section).

## Exposure

Admin-only now. Making the page public is a separate decision before production, recorded
as a parking-lot entry with what a public page would expose:

- **Account enumeration.** Account and login classes (`RegistrationController`,
  `PasswordResetCommand`, `AccountCommandImpl`, `NaturalistUserDetailsService`, …) run
  `MonitoringMode.ALWAYS` with predicate names like `emailUnregistered`; a live public
  counter would let someone test whether an email is registered, undoing the uniform
  answers (e.g. `9012ae0a`).
- **Visitors' search text** in `naturalist.catalog.search.miss{query=…}`. Not in any view
  above; must stay out of a public one.

If made public, the public views would filter by an allowlist of classes, never a blocklist.

## Left to the builder

Table and chart layout and styling (Pico, explicit display rules per the nav/details
trap), exact PromQL wording, step sizes, colour choice for series, test split between the
adapter (against a stub HTTP server) and the controller (`@WebMvcTest` slice with a fake
port, per `adapters/spring-console-test`).
