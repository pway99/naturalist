# Metrics page: About menu, severity filter, series tree

A small change to `/metrics` (`apps/management-console`, package `com.naturalist.console.metrics`).

## Intent

Three changes:

- "Metrics" by itself is an unclear name for a menu item.
- Pat wants to narrow the page to one severity.
- The Series table is flat. A check's dotted name (`ConsoleErrorController.error.status404`) shows where
  it sits in the object graph, and Pat wants the table grouped the same way.

## Goals

Group by is a single select, not a row of links (Pat, 2026-12-13).

1. **Nav.** The top-level "Metrics" link moves into a new **System ▾** dropdown, built like the Library and
   Admin menus (`details.nav-menu`). It keeps the same visibility: authenticated users only.
2. **Severity filter.** A row of single-choice links above "Group by":
   - Observations: **All · ERROR · WARN · INFO**. These set the existing `level` filter
     (`level=error|warn|info`).
   - Requests: **All · 200 · 400 · 500**. These set a filter on Spring's `outcome` tag
     (`SUCCESS` / `CLIENT_ERROR` / `SERVER_ERROR`). `outcome` is already one of `Source.REQUESTS`' tags.
   - The choice is an ordinary filter in the query, so the ranked bars, the timeline and the tree all
     respect it. It shows as the current link, not as a chip. "All" removes it.
3. **Series tree.** The Series section is shown as a collapsible tree instead of the flat table.
   - Observations are split on `.` in `name`. Requests are split on `/` in `uri`.
   - **Path compression:** a node with exactly one child merges with that child into a single node,
     whose label is the joined segments (`ConsoleErrorController.error`). The tree only branches where a
     parent has more than one child.
   - Every node shows the total count of its subtree. Siblings are sorted by count, highest first.
   - A leaf (one full name or URI) lists its series beneath it: count plus the other tag values (level,
     kind, constraint, exception, handling…). Blank tags are left out.
   - Rendered on the server as nested `<details>/<summary>` in JTE. No JavaScript.

## Non-goals

- No drawn node-and-edge graph (approach B, rejected).
- No change to the ranked bars, the timeline, Health now or Caches beyond the filter applying to them.
- No new Prometheus queries: the tree is built from the series rows the page already fetches.

## Anti-goals

- A tree with chains of one-child levels you have to click through. Path compression is what prevents
  this.
- Counts that don't add up. A parent's count must equal the sum of its children's.

## Approaches

- **A. Collapsible indented tree, server-rendered (chosen by Pat).** Readable with long names, scales to
  hundreds of nodes, easy to scan for the hot spot, no JS.
- **B. SVG node-and-edge graph.** Looks more like an object graph, but with dozens of long-labelled nodes
  it becomes a wide diagram you scroll sideways, and the largest count is hard to find. Rejected.

## Constraints

- Project rules apply: no `var` in Java (JTE templates are not checked), Observer-based checks per
  `docs/observability-standards.md`, IntelliJ format via `rewrite:run`. The observability reviewer runs
  on the `src/main/java` diff.
- `naturalist.css` changes bump the `?v=` in `layout/page.jte`. Pat has uncommitted edits to both files
  (v=46); build on them and don't revert them.
- Pico's `nav ul` / `details` defaults leak into custom markup (memory: pico nav/details overrides).
  Declare display and margin explicitly on the new menu and the tree.

## Builder's calls (Claude's)

- The tree is a small immutable value built in Java (e.g. `SeriesTree` with nodes of label, total,
  children, leaf rows), from the `MetricSample`s the controller already filters. It replaces
  `MetricsPage.rows()`/`columns()` for the Series section.
- Default expansion: top-level nodes open, deeper nodes closed. A node with a single leaf child renders
  that leaf inline.
- A series with no `name` / `uri` goes under a `(none)` node, as the charts already do.
- The severity row's labels come from the source: `level` values for observations, `outcome` values
  (shown as 200/400/500) for requests.
- Unit tests cover the tree builder: compression, totals, sort order and the empty input. The controller
  slice test covers the filter links and the About menu.
