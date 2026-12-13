# Metrics page: About menu, severity filter, series tree — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move Metrics under an About menu, add a one-click severity filter, and show the Series section
as a compressed, collapsible tree of dotted names.

**Architecture:** All changes are in `apps/management-console`, package `com.naturalist.console.metrics`,
plus the shared layout. A new `SeverityFilter` names each source's closed severity vocabulary. The
explorer accepts those values without asking Prometheus. A new `SeriesTree` value turns the series
samples into a path-compressed tree, and a recursive JTE template renders it as nested `<details>`.
No kernel changes and no new Prometheus queries.

**Tech Stack:** Java 25 records, Spring MVC, JTE, Pico CSS, JUnit 5 + AssertJ, `@WebMvcTest`-style
`MetricsControllerWebMvcTest`.

**Spec:** `docs/plans/2026-12-13-metrics-page-grouping-design.md`

## Global Constraints

- No `var`, no star imports, in main and test code.
- Argument and state checks go through the `Observer` (`docs/observability-standards.md`): one
  `MethodObserver` per method that observes more than once, and a degraded result rather than a throw,
  as `RankedBars.of` does.
- Pat has uncommitted edits to `layout/page.jte` (`naturalist.css?v=46`) and `naturalist.css`. Build on
  them and never revert them. This change bumps the stylesheet to `?v=47`.
- `layout/page.jte` is compiled by every console module, so it may reference spring-web types only.
- Pico's `nav ul` / `details` defaults leak into custom markup. Declare `display`, `margin` and `padding`
  explicitly on every new list, item and summary.
- Git: stage only. Pat commits.
- Completion gate: `mvn verify -pl apps/management-console`, then `mvn install -DskipTests && mvn rewrite:run`
  (no `-q`, no trailing command). Fix every `/*~~>*/` marker it leaves. Run the credential grep from
  CLAUDE.md. Then dispatch `observability-reviewer` with the pinned `src/main/java` diff.

## Review Focus

1. **WARN (or 500) has no samples in the window.** Clicking it must show the empty state ("Nothing in
   the last 24h"), not the message "No level "warn" in Prometheus" with an unfiltered page. → Task 1
   `severityValueIsAcceptedWithoutAskingPrometheus`.
2. **A name that is both a leaf and a parent** (`A.b` and `A.b.c` both present). `A.b` keeps its own
   series and its child, and is not merged into the child. → Task 2 `nodeWithOwnSeriesIsNotCompressed`.
3. **Rounded counts that don't add up.** Counts are fractional (`increase` extrapolates). Each sample is
   rounded first and the rounded values summed, so a parent always equals the sum of its children.
   → Task 2 `totalsSumRoundedChildren`.
4. **URIs split on `/`** keep the leading slash in the label, and the bare `/` URI gets a node labelled
   `/`. → Task 2 `uriTreeKeepsLeadingSlash`.
5. **A severity filter in the URL must not also show as a chip** (it would appear twice) and must survive
   "Group by" and window links. → Task 3 `severityFilterIsALinkNotAChip`.

---

### Task 1: Severity vocabulary, accepted by the explorer

**Files:**
- Create: `apps/management-console/src/main/java/com/naturalist/console/metrics/SeverityFilter.java`
- Modify: `apps/management-console/src/main/java/com/naturalist/console/metrics/MetricsExplorer.java`
  (`filtered`, ~line 95)
- Test: `apps/management-console/src/test/java/com/naturalist/console/metrics/MetricsExplorerTest.java`

**Interfaces:**
- Produces:
  - `final class SeverityFilter` (package-private, no instances), with:
  - `record Choice(String label, String value)`
  - `static String tag(Source source)`: `MeterNames.LEVEL` for OBSERVATIONS, `"outcome"` for REQUESTS.
  - `static List<Choice> choices(Source source)`:
    - OBSERVATIONS: `ERROR→"error"`, `WARN→"warn"`, `INFO→"info"`, in that order. Build the values
      from `Level.ERROR.tagValue()` and so on.
    - REQUESTS: `200→"SUCCESS"`, `400→"CLIENT_ERROR"`, `500→"SERVER_ERROR"`.
  - `static boolean isChoice(Source source, String tag, String value)`

- [ ] **Step 1: Write the failing tests** in `MetricsExplorerTest`. The fake's `tagValues` has no `level`
  or `outcome` values scripted.

```java
@Test
void severityValueIsAcceptedWithoutAskingPrometheus() {
    ExplorerView view = explorer.explore(params("level", "warn"), true);
    assertThat(view.query().filters()).containsExactly(Map.entry("level", "warn"));
    assertThat(view.messages()).isEmpty();
}

@Test
void requestOutcomeIsAcceptedWithoutAskingPrometheus() {
    ExplorerView view = explorer.explore(params("source", "requests", "outcome", "SERVER_ERROR"), true);
    assertThat(view.query().filters()).containsExactly(Map.entry("outcome", "SERVER_ERROR"));
}

@Test
void severityOutsideTheVocabularyIsStillVerified() {
    metrics.tagValues("level", List.of("error"));
    ExplorerView view = explorer.explore(params("level", "fatal"), true);
    assertThat(view.query().filters()).isEmpty();
    assertThat(view.messages()).containsExactly("No level \"fatal\" in Prometheus");
}
```

- [ ] **Step 2: Run them and see them fail**

Run: `mvn -pl apps/management-console test -Dtest=MetricsExplorerTest`
Expected: the first two FAIL (filters empty, message "No level "warn" in Prometheus").

- [ ] **Step 3: Implement `SeverityFilter` and, in `MetricsExplorer.filtered`, return `query.with(tag, value)`
  right after the `tagKnown` check when `SeverityFilter.isChoice(query.source(), tag, value)`.** Observe
  that shortcut with the existing `filterValueKnown` constraint as true, so the counts stay the same.

- [ ] **Step 4: Run the tests and see them pass**

Run: `mvn -pl apps/management-console test -Dtest=MetricsExplorerTest`
Expected: PASS, including every existing test.

- [ ] **Step 5: Stage** `SeverityFilter.java`, `MetricsExplorer.java`, `MetricsExplorerTest.java`.

---

### Task 2: `SeriesTree`, the path-compressed tree

**Files:**
- Create: `apps/management-console/src/main/java/com/naturalist/console/metrics/SeriesTree.java`
- Test: `apps/management-console/src/test/java/com/naturalist/console/metrics/SeriesTreeTest.java`

**Interfaces:**
- Produces:
  ```java
  public record SeriesTree(List<Node> roots) {
      public record Node(String label, long total, List<Node> children, List<Series> series) {}
      public record Series(long count, List<Tag> tags) {}
      public record Tag(String name, String value) {}
      public static SeriesTree of(List<MetricSample> samples, String keyTag, String separator,
                                  List<String> shownTags) { ... }
  }
  ```
  Copy every list defensively in the compact constructors, using `MetricViewCopies.list` (as `RankedBars`
  does).

**Algorithm (what the tests pin):**
1. Check the arguments with one `MethodObserver` (`of`): `samples`, `keyTag`, `separator`, `shownTags`
   not null, observed at WARN. If any check fails, return `new SeriesTree(List.of())`. Drop invalid
   samples with `validArguments(Level.WARN, (a, s) -> a.valueObject(s, "sample"))`.
2. Key = `sample.label(keyTag)`, which gives `(none)` when the tag is missing. Split it on the literal
   separator with limit `-1` (`Pattern.quote`). When the first segment is `""`, drop it and prefix the
   next segment with the separator. So `/insects/orders` gives `["/insects", "orders"]`, and `/` gives
   `["/"]`.
3. Insert into a mutable trie. The sample lands on its final segment's node as a `Series`:
   `count = Math.round(value)`, and `tags` = each `shownTags` entry other than `keyTag` whose value is
   present and not blank, in `shownTags` order.
4. Compress: a node with **exactly one child and no series of its own** merges with that child. The
   label becomes `parent + separator + child`. Repeat until no node qualifies.
5. `total` = the sum of its own series counts and its children's totals.
6. Sort siblings by `total` descending, then label ascending. Sort each node's series by `count` descending.

- [ ] **Step 1: Write the failing tests** (helper `sample(String name, double count, String... tagPairs)`
  builds a `MetricSample` whose labels hold `name` plus the pairs):

```java
@Test
void singleChildChainsCollapse() {
    SeriesTree tree = SeriesTree.of(List.of(
            sample("ConsoleErrorController.error.status404", 398),
            sample("ConsoleErrorController.error.status500", 14)), "name", ".", List.of("name", "level"));
    assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("ConsoleErrorController.error");
    assertThat(tree.roots().getFirst().children()).extracting(SeriesTree.Node::label)
            .containsExactly("status404", "status500");
    assertThat(tree.roots().getFirst().total()).isEqualTo(412);
}

@Test
void nodeWithOwnSeriesIsNotCompressed() {
    SeriesTree tree = SeriesTree.of(List.of(sample("A.b", 2), sample("A.b.c", 3)), "name", ".", List.of("name"));
    SeriesTree.Node ab = tree.roots().getFirst();
    assertThat(ab.label()).isEqualTo("A.b");
    assertThat(ab.series()).extracting(SeriesTree.Series::count).containsExactly(2L);
    assertThat(ab.children()).extracting(SeriesTree.Node::label).containsExactly("c");
    assertThat(ab.total()).isEqualTo(5);
}

@Test
void totalsSumRoundedChildren() {
    SeriesTree tree = SeriesTree.of(List.of(sample("A.x", 1.4), sample("A.y", 1.4)), "name", ".", List.of("name"));
    assertThat(tree.roots().getFirst().total()).isEqualTo(2);  // 1 + 1, not round(2.8)
}

@Test
void siblingsSortByTotalThenLabel() {
    SeriesTree tree = SeriesTree.of(List.of(sample("B.x", 1), sample("C.x", 5), sample("A.x", 1)),
            "name", ".", List.of("name"));
    assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("C.x", "A.x", "B.x");
}

@Test
void leafSeriesCarryTheOtherNonBlankTags() {
    SeriesTree tree = SeriesTree.of(List.of(
            sample("A.x", 3, "level", "error", "exception", "BadSql", "constraint", ""),
            sample("A.x", 1, "level", "warn")), "name", ".", List.of("name", "constraint", "level", "exception"));
    SeriesTree.Node ax = tree.roots().getFirst();
    assertThat(ax.series()).extracting(SeriesTree.Series::count).containsExactly(3L, 1L);
    assertThat(ax.series().getFirst().tags()).containsExactly(
            new SeriesTree.Tag("level", "error"), new SeriesTree.Tag("exception", "BadSql"));
}

@Test
void uriTreeKeepsLeadingSlash() {
    List<MetricSample> samples = List.of(uri("/insects/orders", 2), uri("/insects/orders/{name}", 3), uri("/", 1));
    SeriesTree tree = SeriesTree.of(samples, "uri", "/", List.of("uri", "status"));
    assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("/insects/orders", "/");
    assertThat(tree.roots().getFirst().children()).extracting(SeriesTree.Node::label).containsExactly("{name}");
}

@Test
void missingKeyIsNone() {
    SeriesTree tree = SeriesTree.of(List.of(new MetricSample(Map.of(), 1.0)), "name", ".", List.of("name"));
    assertThat(tree.roots()).extracting(SeriesTree.Node::label).containsExactly("(none)");
}

@Test
void argumentsItCannotBuildFromGiveAnEmptyTree() {
    assertThat(SeriesTree.of(null, "name", ".", List.of()).roots()).isEmpty();
    assertThat(SeriesTree.of(List.of(), "name", ".", List.of()).roots()).isEmpty();
}
```

  Note on `uriTreeKeepsLeadingSlash`: `/insects/orders` has its own series and one child, so it stays
  one node above `{name}`. `/insects` has no series and one child, so it merges with `orders` into
  `/insects/orders`. `/` is a root of its own.

- [ ] **Step 2: Run them and see them fail**

Run: `mvn -pl apps/management-console test -Dtest=SeriesTreeTest`
Expected: compile failure, `SeriesTree` does not exist.

- [ ] **Step 3: Implement `SeriesTree.of`** following the algorithm above. A private mutable builder node
  (a `LinkedHashMap<String, Builder>` of children plus a series list) is converted to the records after
  compression.

- [ ] **Step 4: Run the tests and see them pass**

Run: `mvn -pl apps/management-console test -Dtest=SeriesTreeTest`
Expected: PASS.

- [ ] **Step 5: Stage** `SeriesTree.java`, `SeriesTreeTest.java`.

---

### Task 3: The page shows the severity row and the tree

**Files:**
- Modify: `apps/management-console/src/main/java/com/naturalist/console/metrics/MetricsController.java`
  (`page`, `MetricsPage`, `seriesColumns`)
- Modify: `apps/management-console/src/main/jte/metrics/page.jte` (choices nav, Series section)
- Create: `apps/management-console/src/main/jte/metrics/tree-node.jte`
- Modify: `apps/management-console/src/main/resources/static/css/naturalist.css`
- Modify: `apps/management-console/src/main/jte/layout/page.jte` (`?v=46` → `?v=47` only)
- Test: `apps/management-console/src/test/java/com/naturalist/console/metrics/MetricsControllerWebMvcTest.java`

**Interfaces:**
- Consumes: `SeverityFilter.tag/choices` (Task 1), `SeriesTree.of` (Task 2).
- Produces: `MetricsPage` loses `columns` and `rows` and gains `List<Link> severities` (after `groupBys`)
  and `SeriesTree tree` (after `seriesAnswered`).

- [ ] **Step 1: Write the failing tests.** Replace `observationsSeriesLeavesOutClassAndMethodTheNameRepeats`
  and `seriesCellForATagTheSampleLacksIsBlank`, which test the flat table that goes away, with:

```java
@Test
void severityRowOffersAllErrorWarnInfo() throws Exception {
    String html = render("/metrics");
    assertThat(html).contains("aria-label=\"Severity\"")
            .contains(">All</a>").contains(">ERROR</a>").contains(">WARN</a>").contains(">INFO</a>")
            .contains("level=warn");
}

@Test
void requestsSeverityRowOffersStatusClasses() throws Exception {
    assertThat(render("/metrics?source=requests"))
            .contains(">200</a>").contains(">400</a>").contains(">500</a>").contains("outcome=SERVER_ERROR");
}

@Test
void severityFilterIsALinkNotAChip() throws Exception {
    String html = render("/metrics?level=error");
    assertThat(html).doesNotContain("class=\"metrics-chips\"");
    assertThat(html).containsPattern("<a href=\"[^\"]*level=error[^\"]*\" aria-current=\"page\">ERROR</a>");
    // Group-by links keep the filter.
    assertThat(html).containsPattern("href=\"[^\"]*by=kind[^\"]*level=error");
}

@Test
void seriesRendersAsTreeOfTheDottedName() throws Exception {
    String html = render("/metrics");
    assertThat(html).contains("class=\"metrics-tree\"").contains("BadSqlGrammarException")
            .doesNotContain("<table class=\"metrics-grid metrics-series\">");
}
```

  The fixture's single sample makes one compressed root, the whole `SQL_FAILURE` name. That is enough
  for these tests; `SeriesTreeTest` covers the shapes.

- [ ] **Step 2: Run them and see them fail**

Run: `mvn -pl apps/management-console test -Dtest=MetricsControllerWebMvcTest`
Expected: the four new tests FAIL.

- [ ] **Step 3: Controller.** In `page`:
  - Build `severities`. First `new Link("All", href(query.without(tag)), !query.filters().containsKey(tag))`,
    then one link per `SeverityFilter.choices(source)`: `href(query.with(tag, choice.value()))`, current
    when the filter equals the choice's value.
  - Leave the severity tag out of `chips`.
  - Replace the rows loop with `SeriesTree.of(series, keyTag, separator, seriesColumns(source))`. `keyTag`
    and `separator` are `name` and `.` when the source has `MeterNames.NAME`, otherwise `uri` and `/`.
    Keep the existing `validState` filter on the samples.

- [ ] **Step 4: Templates.**
  - In `metrics/page.jte`, add `<nav class="metrics-choices" aria-label="Severity">` after the source and
    window nav. Use the same markup as Group by, with a `<span>Severity</span>` lead-in.
  - Replace the Series `<table>` with `<ul class="metrics-tree">`, one `@template.metrics.tree-node(node = n, open = true)`
    per root.
  - `metrics/tree-node.jte` takes `SeriesTree.Node node` and `boolean open`. A node with children or
    series renders as `<li><details open?><summary><span class="metrics-tree-label">label</span>
    <span class="metrics-tree-count">total</span></summary>`, then a nested `<ul>` of its series rows
    (count plus `name: value` tags) and of its children, each with `open = false`.
  - Keep the `<wbr>` after each separator in labels, as the old table did, so long names wrap.

- [ ] **Step 5: CSS.** Add `.metrics-tree` rules. Lists get `list-style: none` and explicit
  `margin`/`padding`/`display: block` (Pico leaks). Nested lists indent by `1.25rem` with a left border.
  The count is right-aligned and tabular-nums. The summary's marker shows open/closed. Bump `?v=47` in
  `layout/page.jte`. Remove `.metrics-series` rules that nothing uses any more.

- [ ] **Step 6: Run the tests and see them pass**

Run: `mvn -pl apps/management-console test -Dtest=MetricsControllerWebMvcTest`
Expected: PASS, including the existing tests.

- [ ] **Step 7: Look at it.** Start the local stack (`docs/runbooks/local-stack.md`) and open `/metrics`.
  Check that the tree expands and collapses, that ERROR/WARN/INFO and 200/400/500 narrow every section,
  and that nothing in Pico's nav/details styling leaks in. Take a screenshot for Pat.

- [ ] **Step 8: Stage** the files above.

---

### Task 4: About menu

**Files:**
- Modify: `apps/management-console/src/main/jte/layout/page.jte` (lines ~134-136)
- Test: `apps/management-console/src/test/java/com/naturalist/console/metrics/MetricsControllerWebMvcTest.java`

- [ ] **Step 1: Write the failing test**

```java
@Test
void navPutsMetricsUnderAbout() throws Exception {
    String home = render("/");
    String about = home.substring(home.indexOf("<summary>About"));
    assertThat(about.substring(0, about.indexOf("</details>"))).contains("href=\"/metrics\"");
}
```

- [ ] **Step 2: Run it and see it fail**

Run: `mvn -pl apps/management-console test -Dtest=MetricsControllerWebMvcTest#navPutsMetricsUnderAbout`
Expected: FAIL (no "About" summary).

- [ ] **Step 3: Replace the bare `<li><a href="/metrics">Metrics</a></li>`** with an `<li>` holding
  `<details class="nav-menu"><summary>About <span class="nav-menu-caret">▾</span></summary><ul class="nav-menu-panel"><li><a href="/metrics">Metrics</a></li></ul></details>`,
  inside the same `naturalistAuthenticated` guard. Copy the Library menu's markup exactly so the existing
  `.nav-menu` CSS applies.

- [ ] **Step 4: Run the whole test class and see it pass**

Run: `mvn -pl apps/management-console test -Dtest=MetricsControllerWebMvcTest`
Expected: PASS, including `navLinksMetricsForSignedIn` and `navHidesMetricsFromAnonymous`.

- [ ] **Step 5: Stage** `layout/page.jte`, the test.

---

### Task 5: Completion gate

- [ ] `mvn verify -pl apps/management-console`. Expected: BUILD SUCCESS. Because `layout/page.jte` is shared,
  also run `mvn verify -pl apps/management-console -amd` if any other console module's template tests use it.
- [ ] `mvn install -DskipTests && mvn rewrite:run` from the root, no `-q`. Review `git diff`, keep the fixes,
  hand-fix any marker, and rerun only if markers were fixed.
- [ ] Credential grep from CLAUDE.md. Expected: no output.
- [ ] Once no `mvn` is running, dispatch `observability-reviewer` with `checkout: /Users/pat/dev/naturalist`,
  `base: HEAD` and `pin:` = `git diff HEAD -- '*/src/main/java/*' | git hash-object --stdin`. Fix
  main-section findings and re-dispatch until it reports `No findings`. Report the Existing-code rows to Pat.
