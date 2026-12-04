# Console metrics page Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An admin page, `/admin/metrics`, that explores the running Prometheus's error metrics by their tags with server-rendered SVG bar charts, so a failing page's root cause can be estimated without opening Prometheus.

**Architecture:** A `MetricsSource` interface (plain records, no Prometheus types) with a `RestClient` implementation over Prometheus's HTTP API, both in `apps/management-console` package `com.naturalist.console.metrics`. `ExplorerQuery` is the only place PromQL is built, from enums and values validated against Prometheus's own label values. `MetricsExplorer` turns a request into an `ExplorerView` (ranking, timeline, series table, messages); pure chart builders turn that into SVG geometry; `AdminMetricsController` + JTE render it.

**Tech Stack:** Java 25, Spring Boot 4.1 (`RestClient`, `@ConfigurationProperties`), Jackson 2 (`com.fasterxml.jackson.databind`, the reactor's line — do not use `tools.jackson`), JTE, Pico CSS, JUnit 5 + AssertJ, Spring `MockRestServiceServer`.

**Spec:** [`docs/plans/2026-12-03-console-metrics-page-design.md`](2026-12-03-console-metrics-page-design.md)

## Global Constraints

- No `var`, no star imports, IntelliJ format; `mvn install -DskipTests && mvn rewrite:run` clean (CLAUDE.md).
- No new third-party dependency or version literal; everything used is already on `management-console`'s classpath.
- Argument checks go through the Observer (`observer.arguments("m", ...).throwWhenInvalid()`), not `requireNonNull` (bean constructors excepted). Caught failures are `noticeError(..., Handling.SWALLOWED)`. Rubric: `docs/observability-standards.md`.
- The browser never sends PromQL. `source`, `by` and `window` come from enums; every filter key must be a tag of the chosen source; every filter value must be one Prometheus returns from `/api/v1/label/<tag>/values`.
- Every query is bounded: range ≤ 24h, 24 time buckets, `topk(20, …)` on rankings, `topk(5, …)` series stacked in the timeline, series table capped at 100 rows.
- The page never answers 500 because of Prometheus: a failed section shows `Prometheus did not answer`, the rest render.
- Bars, not lines (Pat's preference).
- Admin-only (`/admin/**` is already `hasRole("ADMIN")`). Public exposure is PL-24, not this plan.
- Leave the `/insects/orders/araneae` bug alone: it is the page's acceptance case (Pat, 2026-12-03).
- Commit only when Pat says "commit" (memory: git workflow). Commit steps below are *stage* steps until he does.

## Review Focus

1. **Label values with PromQL metacharacters** — `uri="/insects/orders/{name}"`, a `name` containing `$Proxy128`, a value with `"` or `\`. Must reach PromQL escaped and survive the round trip through the bar's link (URL-encoded). Test: Task 2 `escapesQuotesAndBackslashes`, Task 5 `barLinkRoundTripsBraces`.
2. **A filter value that has aged out or never existed** — a kept link after a restart. Expected: page renders, message `No class "X" in Prometheus`, no 500. Test: Task 3 `unknownFilterValueIsAMessageNotAnError`.
3. **Prometheus down or slow** — container stopped, or a query past the timeout. Expected: each section says `Prometheus did not answer`, 200. Test: Task 1 `connectionRefusedIsUnanswered`, Task 5 `prometheusDownRendersEverySectionUnanswered`.
4. **A source with no data in the window** — a fresh start, where `increase` returns nothing. Expected: `Nothing in the last 1h` rather than an empty SVG. Test: Task 4 `noBarsHasNoGeometry`, Task 5 `emptyWindowSaysNothing`.
5. **NaN / +Inf samples** — Prometheus returns `"NaN"` for some ratio queries and `increase` can produce fractional counts. Expected: NaN/Inf skipped, fractions rounded for display. Test: Task 1 `nanSamplesAreDropped`, Task 4 `fractionalCountsRound`.

---

## File Structure

All new code in `apps/management-console`:

| File | Responsibility |
|------|----------------|
| `src/main/java/com/naturalist/console/metrics/MetricsSource.java` | The port: three queries, plain records out |
| `…/metrics/MetricSample.java`, `MetricSeries.java`, `TimedValue.java`, `MetricsAnswer.java` | Plain answer records |
| `…/metrics/PrometheusMetricsSource.java` | `RestClient` + Jackson 2 implementation |
| `…/metrics/MetricsProperties.java`, `MetricsConfiguration.java` | URL + timeout binding, bean wiring |
| `…/metrics/Source.java`, `Window.java`, `ExplorerQuery.java` | Enums of what may be asked; the one PromQL builder |
| `…/metrics/MetricsExplorer.java`, `ExplorerView.java` | Request → validated query → view model |
| `…/metrics/RankedBars.java`, `StackedTimeline.java` | Pure SVG geometry |
| `…/metrics/HealthGauges.java` | Heap, DB connections, disk as used/limit bars |
| `src/main/java/com/naturalist/console/admin/AdminMetricsController.java` | `GET /admin/metrics` |
| `src/main/jte/admin/metrics.jte`, `metricsRanked.jte`, `metricsTimeline.jte` | Page and SVG fragments |
| `src/main/jte/admin/nav.jte` | Add the Metrics link |
| `src/main/resources/static/css/naturalist.css` | `.admin-metrics*` rules |
| `src/main/resources/application.yml` | `naturalist.metrics.prometheus.*` |
| `compose.yaml` (repo root) | `NATURALIST_METRICS_PROMETHEUS_URL` for the app service |
| `docs/notes/parking-lot.md` | PL-24 public exposure |

---

### Task 1: MetricsSource port and Prometheus implementation

**Files:**
- Create: `apps/management-console/src/main/java/com/naturalist/console/metrics/{MetricsSource,MetricSample,MetricSeries,TimedValue,MetricsAnswer,PrometheusMetricsSource,MetricsProperties,MetricsConfiguration}.java`
- Modify: `apps/management-console/src/main/resources/application.yml` (under `naturalist:`), `compose.yaml` (app `environment`)
- Test: `apps/management-console/src/test/java/com/naturalist/console/metrics/PrometheusMetricsSourceTest.java`

**Interfaces:**
- Produces:
  - `record MetricSample(Map<String, String> labels, double value)`
  - `record TimedValue(Instant at, double value)`
  - `record MetricSeries(Map<String, String> labels, List<TimedValue> values)`
  - `record MetricsAnswer<T>(List<T> rows, boolean answered)` with `static <T> MetricsAnswer<T> of(List<T> rows)` and `static <T> MetricsAnswer<T> unanswered()`
  - `interface MetricsSource { MetricsAnswer<MetricSample> instant(String promQl); MetricsAnswer<MetricSeries> range(String promQl, Instant start, Instant end, Duration step); MetricsAnswer<String> labelValues(String label); }`
  - `@ConfigurationProperties("naturalist.metrics.prometheus") record MetricsProperties(URI url, Duration timeout)`
  - `PrometheusMetricsSource(RestClient restClient)` — package-private constructor used by tests with a `MockRestServiceServer`-bound builder.

- [ ] **Step 1: Write the failing tests** — `PrometheusMetricsSourceTest`, building `RestClient.Builder builder = RestClient.builder().baseUrl("http://prometheus.test")`, `MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build()`:
  - `instantParsesVector`: `GET /api/v1/query?query=up` → `{"status":"success","data":{"resultType":"vector","result":[{"metric":{"class":"ConsoleErrorController","kind":"caught"},"value":[1764763200.0,"3.11"]}]}}`; assert one row, `labels` = `{class=ConsoleErrorController, kind=caught}`, `value` = `3.11`, `answered` true.
  - `rangeParsesMatrix`: `GET /api/v1/query_range` with `start`, `end`, `step=150s` → a matrix with two `[t,"v"]` pairs; assert `TimedValue(Instant.ofEpochSecond(t), v)` in order.
  - `labelValuesParsesList`: `GET /api/v1/label/class/values` → `{"status":"success","data":["A","B"]}`; assert `["A","B"]`.
  - `nanSamplesAreDropped`: vector with values `"NaN"`, `"+Inf"`, `"2"`; assert one row, value `2`.
  - `errorStatusIsUnanswered`: `{"status":"error","errorType":"bad_data","error":"parse error"}` with HTTP 400; `answered` false, `rows` empty.
  - `serverErrorIsUnanswered`: HTTP 503; `answered` false.
  - `malformedJsonIsUnanswered`: body `not json`; `answered` false.
  - `connectionRefusedIsUnanswered`: a real `RestClient` at `http://127.0.0.1:1` (no mock); `answered` false, no exception.
  - `nullPromQlThrows`: `instant(null)` throws `InvariantViolationException`.

- [ ] **Step 2: Run to verify they fail**

  Run: `mvn -pl apps/management-console test -Dtest=PrometheusMetricsSourceTest`
  Expected: compilation failure — `MetricsSource` not found.

- [ ] **Step 3: Implement**
  - `PrometheusMetricsSource implements MetricsSource`: `private static final Observer observer = Observer.forClass(PrometheusMetricsSource.class)`. Each method checks arguments through `observer.arguments(...)`, calls the endpoint with `uri(b -> b.path(...).queryParam(...).build())` (let `UriBuilder` encode the PromQL), reads the body as `String`, parses with a static Jackson 2 `ObjectMapper`. On `RestClientException`, `JsonProcessingException` or `status != "success"`: `observer.noticeError("<method>", "prometheusQuery", failure, Handling.SWALLOWED)` (for `status=error`, wrap `errorType: error` in an `IllegalStateException` to notice) and return `MetricsAnswer.unanswered()`. Values parsed with `Double.parseDouble`; skip `!Double.isFinite`. `step` is sent as `<seconds>s`, `start`/`end` as epoch seconds.
  - `MetricsConfiguration` (`@Configuration`, `@EnableConfigurationProperties(MetricsProperties.class)`): `@Bean MetricsSource metricsSource(MetricsProperties p)` building a `RestClient` with `JdkClientHttpRequestFactory` over an `HttpClient` whose connect timeout and the factory's read timeout are `p.timeout()`.
  - `MetricsProperties` defaults: `url` `http://localhost:9090`, `timeout` `PT3S` (compact constructor fills nulls).
  - `application.yml`: `naturalist.metrics.prometheus.url: http://localhost:9090`, `timeout: 3s`, with a one-line comment that compose overrides the URL.
  - `compose.yaml` app `environment`: `NATURALIST_METRICS_PROMETHEUS_URL: http://prometheus:9090` with a comment: plain HTTP over `internal`, so not through the egress proxy.

- [ ] **Step 4: Run to verify they pass** — same command; Expected: `Tests run: 9, Failures: 0, Errors: 0`.

- [ ] **Step 5: Stage** — `git add` the files above.

---

### Task 2: Sources, windows and the PromQL builder

**Files:**
- Create: `…/metrics/Source.java`, `Window.java`, `ExplorerQuery.java`
- Test: `…/metrics/ExplorerQueryTest.java`

**Interfaces:**
- Produces:
  - `enum Source { CHECKS, REQUESTS; String metric(); String fixedSelector(); List<String> tags(); String defaultBy(); }`
    - `CHECKS`: metric `naturalist_invariant_check_total`, fixed selector `outcome="violated"`, tags `class, method, name, constraint, kind, exception, handling, level`, default by `class`.
    - `REQUESTS`: metric `http_server_requests_seconds_count`, fixed selector empty, tags `uri, status, method, exception, outcome`, default by `uri`.
    - `static Optional<Source> parse(String)` (lowercase names `checks`, `requests`).
  - `enum Window { H1(Duration.ofHours(1), "1h"), H6(Duration.ofHours(6), "6h"), H24(Duration.ofHours(24), "24h"); Duration length(); String promQl(); Duration step(); static Optional<Window> parse(String) }` — `step()` = `length / 24`.
  - `record ExplorerQuery(Source source, String by, SequencedMap<String, String> filters, Window window)` — compact constructor throws (via Observer arguments) if `by` or any filter key is not in `source.tags()`.
    - `String ranking()` → `topk(20, sum by (<by>) (increase(<metric>{<selector>}[<window>]))) > 0`
    - `String timeline()` → `topk(5, sum by (<by>) (increase(<metric>{<selector>}[<step>])))`
    - `String series()` → `topk(100, sum by (<all tags joined by ", ">) (increase(<metric>{<selector>}[<window>]))) > 0`
    - `ExplorerQuery with(String tag, String value)`, `ExplorerQuery without(String tag)`, `ExplorerQuery by(String tag)`, `ExplorerQuery window(Window w)` — return new queries.
    - `static String escape(String value)` — `\` → `\\`, `"` → `\"`, newline → `\n`.
  - Selector = fixed selector then filters in insertion order, each `tag="escaped"`, joined by `,`.

- [ ] **Step 1: Write the failing tests** — `ExplorerQueryTest`:
  - `checksRankingDefault`: `new ExplorerQuery(CHECKS, "class", empty, H1).ranking()` equals `topk(20, sum by (class) (increase(naturalist_invariant_check_total{outcome="violated"}[1h]))) > 0`.
  - `requestsWithFilter`: `REQUESTS`, by `status`, filter `uri=/insects/orders/{name}`, `H6`; ranking equals `topk(20, sum by (status) (increase(http_server_requests_seconds_count{uri="/insects/orders/{name}"}[6h]))) > 0`.
  - `timelineUsesStep`: `CHECKS`, `H24` → contains `[1h]` and starts `topk(5, sum by (class)`.
  - `seriesGroupsByEveryTag`: `CHECKS` series contains `sum by (class, method, name, constraint, kind, exception, handling, level)`.
  - `escapesQuotesAndBackslashes`: `escape("a\"b\\c")` equals `a\"b\\c` (Java literal `"a\\\"b\\\\c"`).
  - `unknownByThrows`: by `password` on `CHECKS` → `InvariantViolationException`.
  - `unknownFilterKeyThrows`: filter `uri` on `CHECKS` → `InvariantViolationException`.
  - `withAndWithoutKeepOrder`: `with("class","A").with("kind","caught").without("class")` leaves only `kind`.
  - `windowStep`: `H6.step()` equals `Duration.ofMinutes(15)`.

- [ ] **Step 2: Run to verify they fail** — `mvn -pl apps/management-console test -Dtest=ExplorerQueryTest`; Expected: compilation failure.
- [ ] **Step 3: Implement** the three types to the interfaces above.
- [ ] **Step 4: Run to verify they pass** — Expected: `Tests run: 9, Failures: 0`.
- [ ] **Step 5: Stage.**

---

### Task 3: MetricsExplorer — request to view

**Files:**
- Create: `…/metrics/MetricsExplorer.java`, `ExplorerView.java`
- Test: `…/metrics/MetricsExplorerTest.java` (with a hand-written `FakeMetricsSource` in the test package that answers by exact PromQL string or by label, and can be set unanswered)

**Interfaces:**
- Consumes: `MetricsSource`, `ExplorerQuery`, `Source`, `Window` (Tasks 1–2).
- Produces:
  - `MetricsExplorer(MetricsSource source, Clock clock)` — a `@Component`; `Clock` bean is `Clock.systemUTC()` declared in `MetricsConfiguration` if none exists.
  - `ExplorerView explore(Map<String, String> params)` — params as the request gives them (`source`, `by`, `window`, and any other key is a filter).
  - `record ExplorerView(ExplorerQuery query, MetricsAnswer<MetricSample> ranking, MetricsAnswer<MetricSeries> timeline, MetricsAnswer<MetricSample> series, Instant start, List<String> messages)`
- Behaviour:
  - Unknown/absent `source` → `CHECKS`; unknown/absent `window` → `H1`; unknown `by` → the source's default. Each fallback from a *present* bad value adds a message (`Unknown source "x"; showing checks`).
  - A filter key that is not a tag of the source is dropped with message `"<key>" is not a tag of <source>`.
  - A filter value is checked against `labelValues(key)`: absent → dropped with message `No <key> "<value>" in Prometheus`. If `labelValues` is unanswered, the filter is kept (Prometheus is down; the sections will say so).
  - Every refusal is observed: `observer.state("explore", c -> c.isTrue(known, "filterValueKnown")).observe(Level.INFO)` (and `tagKnown`, `sourceKnown`, `windowKnown`, `byKnown`).
  - Then `ranking` = `instant(q.ranking())`, `timeline` = `range(q.timeline(), now - window, now, window.step())`, `series` = `instant(q.series())`.

- [ ] **Step 1: Write the failing tests**:
  - `defaultsToChecksByClassOneHour`: `explore(Map.of())` → query source `CHECKS`, by `class`, window `H1`, no messages; the fake saw the ranking PromQL from Task 2's `checksRankingDefault`.
  - `filtersFromParams`: `{source=requests, by=status, uri=/insects/orders/{name}}` with label values for `uri` containing it → query filters `{uri=/insects/orders/{name}}`.
  - `unknownFilterValueIsAMessageNotAnError`: `{class=Gone}` with label values `[ConsoleErrorController]` → no filter, messages `[No class "Gone" in Prometheus]`.
  - `filterKeyNotATagIsDropped`: `{source=checks, uri=/x}` → message `"uri" is not a tag of checks`.
  - `badWindowFallsBack`: `{window=7d}` → `H1`, message `Unknown window "7d"; showing 1h`.
  - `prometheusDownKeepsFiltersAndReportsUnanswered`: fake unanswered for everything; `{class=X}` → filter kept, `ranking.answered()` false, no messages.
  - `timelineRangeIsTheWindow`: fixed clock `2026-12-03T12:00:00Z`, `H6` → fake saw `range(_, 06:00Z, 12:00Z, PT15M)`.

- [ ] **Step 2: Run to verify they fail** — `-Dtest=MetricsExplorerTest`; compilation failure.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run to verify they pass** — `Tests run: 7, Failures: 0`.
- [ ] **Step 5: Stage.**

---

### Task 4: SVG bar geometry

**Files:**
- Create: `…/metrics/RankedBars.java`, `StackedTimeline.java`
- Test: `…/metrics/RankedBarsTest.java`, `StackedTimelineTest.java`

**Interfaces:**
- Produces:
  - `record RankedBars(List<Bar> bars, int width, int height)`; `record Bar(String label, long count, int y, int length)`; `static RankedBars of(List<MetricSample> samples, String by, int width)` — sorted descending by value; `count` = `Math.round(value)`; `length` = `round(value / max * (width - LABEL_GUTTER))` where `LABEL_GUTTER = 320`; row height 22, `y = index * 22`, `height = bars.size() * 22`. A sample missing the `by` label is labelled `(none)`.
  - `record StackedTimeline(List<Column> columns, List<String> legend, int width, int height)`; `record Column(Instant start, List<Segment> segments)`; `record Segment(int series, int y, int height, long count)`; `static StackedTimeline of(List<MetricSeries> series, String by, Instant start, Duration step, int buckets, int width, int height)` — bucket `i` covers `[start + i*step, start + (i+1)*step)`; a series' value at the bucket's end timestamp (Prometheus `query_range` evaluation point) is its count, missing = 0; segments stacked bottom-up in legend order; column heights scaled to the tallest column; `legend` = each series' `by` label in input order.
  - Colours are CSS classes `series-0` … `series-4` in the template, not in Java.

- [ ] **Step 1: Write the failing tests**:
  - `largestBarSpansTheChart`: samples 3, 1.5 at width 1000 → lengths 680, 340.
  - `fractionalCountsRound`: 3.11 → count 3; 0.4 → count 0 but still drawn at its scaled length.
  - `noBarsHasNoGeometry`: empty list → `bars` empty, `height` 0.
  - `missingLabelIsNone`: sample without `class` → label `(none)`.
  - `timelineStacksSeriesInLegendOrder`: two series, 24 buckets of 15 min from `06:00Z`; bucket 3 has 2 and 1 → segment 0 below segment 1, heights proportional 2:1, column top at `height - total`.
  - `missingPointsAreZero`: a series with one point → 23 columns without its segment.
  - `tallestColumnFillsHeight`: tallest column's segments sum to `height`.

- [ ] **Step 2: Run to verify they fail.** **Step 3: Implement.** **Step 4: Run to verify they pass** — `Tests run: 7, Failures: 0`. **Step 5: Stage.**

---

### Task 5: Health gauges, controller, templates

**Files:**
- Create: `…/metrics/HealthGauges.java`; `apps/management-console/src/main/java/com/naturalist/console/admin/AdminMetricsController.java`; `src/main/jte/admin/metrics.jte`, `metricsRanked.jte`, `metricsTimeline.jte`
- Modify: `src/main/jte/admin/nav.jte` (add `metrics` link first — it is the diagnostic entry point), `src/main/resources/static/css/naturalist.css` (`.admin-metrics*`, `.series-0`…`.series-4` fills; explicit `display` on chips and nav per the Pico trap)
- Test: `src/test/java/com/naturalist/console/admin/AdminMetricsControllerWebMvcTest.java` (`@SpringBootTest` like `AdminResilienceControllerWebMvcTest`, plus a `@TestConfiguration` with a `@Primary` `FakeMetricsSource` bean seeded with the araneae fixture below)

**Interfaces:**
- Consumes: `MetricsExplorer.explore`, `ExplorerView`, `RankedBars.of`, `StackedTimeline.of` (Tasks 3–4).
- Produces:
  - `record Gauge(String label, double used, double limit, String unit)`; `HealthGauges(MetricsSource source)` `@Component` with `MetricsAnswer<Gauge> read()` from three instant queries: heap `sum(jvm_memory_used_bytes{area="heap"})` vs `sum(jvm_memory_max_bytes{area="heap"} > 0)`; DB `sum(hikaricp_connections_active)` vs `sum(hikaricp_connections_max)`; disk per `path`: `disk_total_bytes - disk_free_bytes` vs `disk_total_bytes`. Unanswered if any query is.
  - `GET /admin/metrics` with `@RequestParam Map<String, String> params`; model: `view` (`ExplorerView`), `ranked` (`RankedBars`, width 1000), `timeline` (`StackedTimeline`, 24 buckets, 1000×240), `health` (`MetricsAnswer<Gauge>`), `links` — a small record of pre-built hrefs (each bar's "add filter" href, each chip's "remove" href, each group-by tag's href, each window's href, and the `exception` carry-over href to the other source). Hrefs are built in Java with `UriComponentsBuilder.fromPath("/admin/metrics").queryParam(...).encode().build()`, never in the template.
- Page (top to bottom): nav; heading; source tabs (Checks / Requests); window buttons (1h 6h 24h); filter chips with ×; "Group by" tag list (current bold); messages; ranked SVG (each bar an `<a>` to its add-filter href, `<title>` = `label: count`); timeline SVG (`<title>` per segment = `label, HH:mm: count`) with legend; series table (one column per tag of the source + count); health section. A section whose answer is unanswered shows `Prometheus did not answer`; answered but empty shows `Nothing in the last <window>`.

- [ ] **Step 1: Write the failing tests** — fixture: checks ranking by class → `ConsoleErrorController` 3.11; checks series → `{class=ConsoleErrorController, method=error, name=ConsoleErrorController.error.unhandled.$Proxy128.selectByNaturalistAndSubjects, kind=caught, exception=BadSqlGrammarException, handling=swallowed}` 3.11; requests ranking by uri → `/insects/orders/{name}` 3.11, `/insects/orders` 3.11; label values `class=[ConsoleErrorController]`, `uri=[/insects/orders/{name}, /insects/orders]`, `exception=[BadSqlGrammarException, none]`.
  - `anonymousRedirectsToLogin`.
  - `adminRendersChecksByClass`: 200, body contains `ConsoleErrorController` inside `<svg`, and the series table contains `selectByNaturalistAndSubjects` and `BadSqlGrammarException`.
  - `barLinkRoundTripsBraces`: GET `?source=requests` → bar href for `/insects/orders/{name}` is URL-encoded (`%7Bname%7D`); following that href renders a chip `uri: /insects/orders/{name}`.
  - `exceptionCarriesToOtherSource`: GET `?source=requests&exception=BadSqlGrammarException` → body contains a link to `?source=checks&exception=BadSqlGrammarException` (encoded as built).
  - `unknownFilterShowsMessage`: `?class=Gone` → 200, body contains `No class "Gone" in Prometheus` (HTML-escaped quotes accepted).
  - `prometheusDownRendersEverySectionUnanswered`: fake set unanswered → 200, `Prometheus did not answer` appears for ranking, timeline, series and health.
  - `emptyWindowSaysNothing`: fake answers empty → `Nothing in the last 1h`.
  - `navLinksMetrics`: `/admin/resilience` body contains `href="/admin/metrics"`.

- [ ] **Step 2: Run to verify they fail** — `-Dtest=AdminMetricsControllerWebMvcTest`.
- [ ] **Step 3: Implement** `HealthGauges`, controller, templates, nav, CSS.
- [ ] **Step 4: Run to verify they pass** — `Tests run: 8, Failures: 0`; then the whole module: `mvn -pl apps/management-console verify` green (other admin tests still pass with the nav change).
- [ ] **Step 5: Stage.**

---

### Task 6: Parking-lot entry, gates, and the live check

**Files:**
- Modify: `docs/notes/parking-lot.md` (append PL-24)

- [ ] **Step 1: Add PL-24** — *Public metrics page.* Raised 2026-12-03, console metrics page. Not blocking. Making `/admin/metrics` public would expose account-enumeration signals (account/login classes run `MonitoringMode.ALWAYS`; predicate names like `emailUnregistered` move per request) and visitors' search text (`naturalist.catalog.search.miss{query}`, not in any view). Resolution path: a public route over an allowlist of classes and sources, decided before production.
- [ ] **Step 2: Gates** (no engine call while Maven runs):
  - `mvn install -DskipTests && mvn rewrite:run` — review `git diff`, keep fixes, resolve any `/*~~>*/` marker by hand, re-run only if markers were fixed.
  - `mvn -pl apps/management-console verify` — `BUILD SUCCESS`.
  - Credential grep from CLAUDE.md — no output.
- [ ] **Step 3: Observability review** — dispatch `observability-reviewer` with `checkout: /Users/pat/dev/naturalist`, `base: main`, `pin:` `git diff main -- '*/src/main/java/*' | git hash-object --stdin`. Fix the main section's findings; report unsettled ones and every "Existing code" row (expect the `$Proxy128` tag) to Pat.
- [ ] **Step 4: Live check against the real Prometheus** — `docker compose up -d --build app`, sign in as admin at `http://localhost:8080/admin/metrics`, load `/insects/orders/araneae` once more to make fresh data, then confirm on the page: Requests by `uri` shows `/insects/orders/{name}` with status 500; carrying `exception=BadSqlGrammarException` to Checks shows `ConsoleErrorController` → `selectByNaturalistAndSubjects`. Stop Prometheus (`docker compose stop prometheus`), reload: every section says `Prometheus did not answer`, page 200; `docker compose start prometheus`.
- [ ] **Step 5: Stage, and stop for Pat** — he reads the metrics and then decides about the araneae bug.
