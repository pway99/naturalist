# Kernel cache Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Named in-memory caches in `kernels/framework` (`SnapshotCache`, the `KeyedCache` port) that register their own
Micrometer meters, the two existing caches moved onto them, and a Caches table on `/metrics`.

**Architecture:** New package `com.naturalist.cache` in `kernels/framework`: `CacheName`, `CacheMeters` (meter
registration), `SnapshotCache<T>` (the logic now hand-written in `TreeOfLifeQueryImpl`), `KeyedCache<K, V>` +
`KeyedCaches` factory port + `InMemoryKeyedCaches`. Consumers move with no change in behaviour. The `/metrics` page reads
the cache meters through a new `MetricsSource.caches(Window)` port method, the way it reads `health()`.

**Tech Stack:** Java 25, Micrometer, JUnit 5 + AssertJ, Spring Boot 4 (management-console), Prometheus (PromQL), JTE.

**Spec:** [`docs/plans/2026-12-12-kernel-cache-design.md`](2026-12-12-kernel-cache-design.md) (approved by Pat
2026-12-13).

## Global Constraints

- `kernels/framework` depends only on Jackson, Commons, Micrometer, JSpecify: no Spring, no Caffeine.
- No `var`, no star imports, IntelliJ format (`mvn rewrite:run`).
- Argument checks through the Observer (`observer.arguments("m", ...)`); bean constructors keep `Objects.requireNonNull`.
  Every throw observed first; every caught exception noticed (`noticeError`).
- Meter and tag names spelled once, in `MeterNames`.
- Meters: `naturalist.cache.entries` (gauge; tags `cache`, `type` = `snapshot` | `keyed`), `naturalist.cache.age`
  (gauge, seconds since last successful build; snapshot only; NaN before the first), `naturalist.cache.builds`
  (counter; tags `cache`, `outcome` = `succeeded` | `failed`; snapshot only).
- Cache names: `tree-of-life`, `compound-depiction-svg`.
- `TreeOfLifeQueryImpl` and `DepictionRenderer` behave exactly as before; their existing tests pass unchanged except
  `ChemistryControllerTestConfig`'s constructor call.
- Commit only when Pat says so (feedback: print commands, commit on "commit"); the commit steps below are the points
  where a commit would go. The design doc and this plan are committed with the first task's work.

## Review Focus

1. **Two instances under one name in one JVM** (test graphs build `TreeOfLifeQueryImpl` repeatedly): the gauge reports
   the newest instance, and the old instance is not pinned by its gauge. Test in Task 1.
2. **A build that throws on every attempt after a good one**: readers keep the last good value indefinitely and
   `builds{outcome=failed}` climbs; no retry loop. Test in Task 2.
3. **An event delivered during the first build, inside the constructor** (`DomainEvents.immediate()` delivers on the
   publishing thread): subscription happens after the first build, so no event reaches a half-built cache. Test in
   Task 2.
4. **A loader that throws** in `KeyedCache.get`: the exception reaches the caller, nothing is stored, a later call tries
   again. Test in Task 3.
5. **Prometheus has no cache series yet** (fresh app, scrape not run): `caches(...)` answers an empty list, not
   unanswered; the page shows "No caches reported" rather than an error. Tests in Tasks 6 and 7.

---

### Task 1: `CacheName`, meter names, `CacheMeters`

**Files:**
- Create: `kernels/framework/src/main/java/com/naturalist/cache/CacheName.java`
- Create: `kernels/framework/src/main/java/com/naturalist/cache/CacheMeters.java`
- Modify: `kernels/framework/src/main/java/com/naturalist/observability/MeterNames.java` (add constants)
- Test: `kernels/framework/src/test/java/com/naturalist/cache/CacheNameTest.java`,
  `kernels/framework/src/test/java/com/naturalist/cache/CacheMetersTest.java`

**Interfaces:**
- Produces:
  - `public record CacheName(@JsonValue String value)`: kebab-case checked in the compact constructor exactly as
    `secrets.SecretName` does (`observer.arguments("constructor", ...).isTrue(..., "kebabCase").throwWhenInvalid()`);
    `public static CacheName of(String)`; `toString()` returns `value`.
  - `MeterNames.CACHE_ENTRIES = "naturalist.cache.entries"`, `CACHE_AGE = "naturalist.cache.age"`,
    `CACHE_BUILDS = "naturalist.cache.builds"`, tag `CACHE = "cache"`, tag `CACHE_TYPE = "type"`, values
    `SNAPSHOT = "snapshot"`, `KEYED = "keyed"`, `SUCCEEDED = "succeeded"`, `FAILED = "failed"` (tag `OUTCOME` exists).
  - `final class CacheMeters` (package-private), static:
    - `static <S> void gauge(String meter, CacheName name, String type, Class<?> owner, S state, ToDoubleFunction<S> value)`
      registers on `Metrics.globalRegistry` with a **weak** reference to `state` (Micrometer's default; do not use
      `Metric.registerGauge`, which holds strongly). If a gauge with the same meter and `cache` tag exists it is removed
      first (`Metrics.globalRegistry.remove(meter)`), then the new one registered. Remembers `owner` per `CacheName`
      in a static `ConcurrentHashMap<CacheName, Class<?>>`; when the remembered owner differs from `owner`, observes
      `observer.state("gauge", s -> s.isTrue(false, "nameUnique")).observe(Level.WARN)` (spell it the way the
      Observer's state API takes it).
    - `static void build(CacheName name, boolean succeeded)` increments `naturalist.cache.builds`.

- [ ] **Step 1: Write the failing tests**

`CacheNameTest`: `of("tree-of-life").value()` is `"tree-of-life"`; `of("Tree_Of_Life")`, `of("")`, `of(null)` throw
`InvariantViolationException`; Jackson writes `CacheName.of("a-b")` as `"a-b"`.

`CacheMetersTest` (adds a `SimpleMeterRegistry` to `Metrics` in `@BeforeEach`, removes in `@AfterEach`, as
`InvariantObservationMetricsTest` does):
- `gauge_reportsStateValue`: register `entries` for `CacheName.of("test-cache")` over an `AtomicInteger(3)`;
  `meters.find(CACHE_ENTRIES).tag(CACHE, "test-cache").tag(CACHE_TYPE, KEYED).gauge().value()` is `3.0`.
- `gauge_sameName_reportsNewestInstance`: register over `AtomicInteger(1)`, then over `AtomicInteger(2)` with the same
  owner; exactly one gauge found, value `2.0`.
- `gauge_doesNotPinState`: register over a fresh object, drop the reference, `System.gc()` until a `WeakReference` to
  it clears (bounded loop, ≤ 50 tries); assert it cleared.
- `gauge_sameNameOtherOwner_countedAtWarn`: two registrations with different owner classes; the invariant counter
  `naturalist.invariant.check` with `name` ending `nameUnique` and `outcome=violated` is `1.0`.
- `build_countsOutcome`: `build(name, false)` twice → `builds{cache, outcome=failed}` count `2.0`.

- [ ] **Step 2: Run them to see them fail**

Run: `mvn -pl kernels/framework test -Dtest='CacheNameTest,CacheMetersTest'`
Expected: compilation failure (types missing).

- [ ] **Step 3: Implement `CacheName`, the `MeterNames` constants and `CacheMeters`** as specified above.

- [ ] **Step 4: Run them to see them pass**

Run: `mvn -pl kernels/framework test -Dtest='CacheNameTest,CacheMetersTest'`
Expected: PASS.

- [ ] **Step 5: Commit point** — `kernel: CacheName and cache meters` (with the design doc and this plan).

---

### Task 2: `SnapshotCache<T>`

**Files:**
- Create: `kernels/framework/src/main/java/com/naturalist/cache/SnapshotCache.java`
- Test: `kernels/framework/src/test/java/com/naturalist/cache/SnapshotCacheTest.java`

**Interfaces:**
- Consumes: `CacheName`, `CacheMeters` (Task 1), `DomainEvents` (`subscribe(Class<E>, Consumer<? super E>)`).
- Produces: `public final class SnapshotCache<T>`:
  - `public static <T> SnapshotCache<T> start(CacheName name, Class<?> owner, T empty, Supplier<T> build,
    ToIntFunction<T> entries, DomainEvents events, List<Class<? extends ValueObject>> refreshOn)` — retry delay
    `RETRY_DELAY = Duration.ofMinutes(1)`.
  - package-private overload taking a `Duration retryDelay` (for this class's own tests).
  - `public T get()`
  - `public void retryFirstBuild()`, `public boolean retryPending()` — the test hooks moved from
    `TreeOfLifeQueryImpl`, same semantics (run at most once; a later call finds nothing pending).

Body: move `TreeOfLifeQueryImpl`'s `snapshot` / `dirty` / `building` / `built` / `retry` fields, `refresh()`,
`rebuild()` (catching `RuntimeException`, `noticeError("build", e, Handling.SWALLOWED)`), `retryFirstBuild`,
`retryPending`, `cancelRetry` and the constructor's order (build first, then subscribe each `refreshOn` type, then
schedule the retry if not built) verbatim, then add: `CacheMeters.build(name, ok)` after each build; gauges
`entries` (`type=snapshot`, value `entries.applyAsInt(get())`) and `age` (seconds since the last successful build, NaN
before) registered in `start`. Move the snapshot paragraph of `TreeOfLifeQueryImpl`'s Javadoc here, generalised.

- [ ] **Step 1: Write the failing tests** (use `DomainEvents.immediate()` and a test event record implementing
  `ValueObject`; a `SimpleMeterRegistry` as in Task 1):
- `start_buildsOnce_andGetAnswersIt`
- `event_rebuilds`: publish the event → `get()` returns the second build's value.
- `read_duringRebuild_answersOldValue`: build blocks on a latch on its second call, run the publish on another thread;
  `get()` from the test thread returns the old value before the latch is released.
- `eventDuringBuild_causesExactlyOneMoreBuild`: inside the second build, publish twice more; total builds is 3.
- `failedBuild_keepsOldValue_andCountsFailure`: second build throws → `get()` still first value;
  `builds{outcome=failed}` is `1.0`; a third, good build replaces it.
- `alwaysFailingAfterGood_keepsValue_noRetryScheduled` (Review Focus 2): after a good first build, three failing
  rebuilds → value unchanged, `failed` = `3.0`, `retryPending()` false.
- `firstBuildFails_emptyAnswers_oneRetryScheduled`; `retryFirstBuild_buildsAndClearsPending`;
  `retryFirstBuild_secondCall_doesNothing`; `successfulEventBuild_cancelsRetry`.
- `eventPublishedDuringFirstBuild_notDelivered` (Review Focus 3): the first build publishes the event on the same
  `immediate()` bus; total builds after `start` returns is 1.
- `meters_carryName`: `entries{cache=test-snapshot,type=snapshot}` equals the build's entry count; `age` is a finite
  number ≥ 0 after a good build and NaN when the first build failed.

- [ ] **Step 2: Run to see them fail** — `mvn -pl kernels/framework test -Dtest=SnapshotCacheTest` → compilation
  failure.
- [ ] **Step 3: Implement `SnapshotCache`** as above.
- [ ] **Step 4: Run to see them pass** — same command → PASS.
- [ ] **Step 5: Commit point** — `kernel: SnapshotCache, built at start and rebuilt on events`.

---

### Task 3: `KeyedCache` port, `KeyedCaches` factory, in-memory adapter

**Files:**
- Create: `kernels/framework/src/main/java/com/naturalist/cache/KeyedCache.java`
- Create: `kernels/framework/src/main/java/com/naturalist/cache/KeyedCaches.java`
- Create: `kernels/framework/src/main/java/com/naturalist/cache/InMemoryKeyedCaches.java` (holds a private nested
  `InMemoryKeyedCache` over a `ConcurrentHashMap<K, V>`)
- Test: `kernels/framework/src/test/java/com/naturalist/cache/InMemoryKeyedCachesTest.java`

**Interfaces:**
- Consumes: `CacheName`, `CacheMeters` (Task 1).
- Produces:
  - `public interface KeyedCache<K, V>`: `CacheName name()`;
    `Optional<V> get(K key, Function<? super K, Optional<V>> load)` — present value returned without calling `load`;
    otherwise calls `load`, stores a present result, stores nothing for empty; a throwing `load` propagates and stores
    nothing; `void remove(K key)`; `void clear()`; `int size()`.
  - `public interface KeyedCaches`: `<K, V> KeyedCache<K, V> create(CacheName name, Class<?> owner,
    Function<? super K, String> keyForm, Class<V> valueType)`. `keyForm` and `valueType` are unused in memory and are
    what a Redis adapter needs; Javadoc says values must round-trip through Jackson.
  - `public final class InMemoryKeyedCaches implements KeyedCaches` (public no-arg constructor). `create` registers
    `entries` (`type=keyed`) over the new cache via `CacheMeters.gauge`.
  - Arguments of `create` and `get` checked with `observer.arguments(...)`, `throwWhenInvalid()`.

- [ ] **Step 1: Write the failing tests:** `get_absent_loadsAndStores` (second `get` does not call `load`; count
  calls), `get_emptyLoad_storesNothing_nextCallLoadsAgain`, `get_throwingLoad_propagates_storesNothing` (Review Focus
  4), `remove_and_clear`, `size_andEntriesGauge` (`entries{cache=test-keyed,type=keyed}` = `size()`),
  `get_nullKey_throws`.
- [ ] **Step 2: Run to see them fail** — `mvn -pl kernels/framework test -Dtest=InMemoryKeyedCachesTest`.
- [ ] **Step 3: Implement the three types.** `get` must not hold the map's bin lock while loading (a loader may be
  slow): check `map.get`, load outside, `putIfAbsent`, return the stored value.
- [ ] **Step 4: Run to see them pass.**
- [ ] **Step 5: Install the kernel** — `mvn -pl kernels/framework install -DskipTests` (kernel signature change; later
  modules resolve it from `~/.m2`). In a worktree add `-Dmaven.repo.local=<worktree>/temp/m2`.
- [ ] **Step 6: Commit point** — `kernel: KeyedCache port and in-memory adapter`.

---

### Task 4: `TreeOfLifeQueryImpl` on `SnapshotCache`

**Files:**
- Modify: `domains/clades/clades-core/src/main/java/com/naturalist/library/TreeOfLifeQueryImpl.java`
- Test (unchanged, must pass): `domains/clades/clades-core/src/test/java/com/naturalist/library/TreeOfLifeQueryImplTest.java`

**Interfaces:**
- Consumes: `SnapshotCache.start(...)`, `get()`, `retryFirstBuild()`, `retryPending()` (Task 2).

- [ ] **Step 1: Replace the hand-written snapshot.** Field `private final SnapshotCache<CladeForest> tree;` set in the
  constructor by `SnapshotCache.start(CacheName.of("tree-of-life"), TreeOfLifeQueryImpl.class, CladeForest.empty(),
  () -> build(observer.forMethod("rebuild")), forest -> <the forest's clade count>, events,
  List.of(CladesChanged.class, EolHierarchyChanged.class))`. Every `snapshot.get()` becomes `tree.get()`. Delete the
  five fields, `refresh`, `rebuild`, `cancelRetry`, `RETRY_DELAY` and the constructor's retry block. Keep
  package-private `retryFirstBuild()` and `retryPending()` as one-line pass-throughs. Trim the class Javadoc to what is
  specific to the tree (what the forest holds, what is read per view) and point at `SnapshotCache` for the rest. If
  `CladeForest` has no clade count, add `int size()` to it.
- [ ] **Step 2: Run the clades tests** — `mvn -pl domains/clades/clades-core -am verify` → PASS, with
  `TreeOfLifeQueryImplTest` untouched.
- [ ] **Step 3: Commit point** — `Clades: the tree of life on the kernel SnapshotCache`.

---

### Task 5: `DepictionRenderer` on `KeyedCache`

**Files:**
- Modify: `domains/chemistry/chemistry-console/src/main/java/com/naturalist/chemistry/DepictionRenderer.java`
- Create: `apps/management-console/src/main/java/com/naturalist/console/cache/CacheConfiguration.java`
- Modify: `domains/chemistry/chemistry-console/src/test/java/com/naturalist/chemistry/ChemistryControllerTestConfig.java:58`
- Test: `domains/chemistry/chemistry-console/src/test/java/com/naturalist/chemistry/DepictionRendererTest.java` (create)

**Interfaces:**
- Consumes: `KeyedCaches`, `KeyedCache`, `InMemoryKeyedCaches` (Task 3).
- Produces: bean `KeyedCaches keyedCaches()` returning `new InMemoryKeyedCaches()` in `CacheConfiguration`
  (`@Configuration`, beside `DomainEventsConfiguration`; the one place Redis would swap in).

- [ ] **Step 1: Write the failing test** `DepictionRendererTest`: with `new DepictionRenderer(new InMemoryKeyedCaches())`,
  `renderSvg(valid)` twice returns the same SVG and the `compound-depiction-svg` entries gauge is `1.0`;
  `renderSvg(unparseableSmiles)` returns null, is not cached (gauge unchanged), and a second call tries again (the
  invariant counter for `smilesRender` caught failures reaches `2.0`). Use a real `CompoundDepiction` from the chemistry
  test data or `CompoundDepiction.of(...)`.
- [ ] **Step 2: Run to see it fail** — `mvn -pl domains/chemistry/chemistry-console test -Dtest=DepictionRendererTest`.
- [ ] **Step 3: Change `DepictionRenderer`:** constructor `DepictionRenderer(KeyedCaches caches)`
  (`Objects.requireNonNull`), field `KeyedCache<DepictionId, String> svgs = caches.create(CacheName.of(
  "compound-depiction-svg"), DepictionRenderer.class, DepictionId::toString, String.class)`. `renderSvg` calls
  `svgs.get(depiction.id(), id -> render(...))`, the loader returning `Optional.empty()` after `noticeError` on failure;
  the method still returns `@Nullable String` (`.orElse(null)`). Add `CacheConfiguration`. Change
  `ChemistryControllerTestConfig` to `new DepictionRenderer(new InMemoryKeyedCaches())`. Check `DepictionId.toString()`
  returns the UUID text; if not, use its `value()` accessor's string.
- [ ] **Step 4: Run** — `mvn -pl domains/chemistry/chemistry-console,apps/management-console -am verify` → PASS.
- [ ] **Step 5: Commit point** — `Chemistry: depiction SVGs in a kernel KeyedCache`.

---

### Task 6: `MetricsSource.caches(Window)` and the Prometheus reading

**Files:**
- Create: `kernels/framework/src/main/java/com/naturalist/observability/metrics/CacheReading.java`
- Modify: `kernels/framework/src/main/java/com/naturalist/observability/metrics/MetricsSource.java`
- Create: `adapters/metrics-prometheus/src/main/java/com/naturalist/metrics/prometheus/CacheReadings.java`
- Modify: `adapters/metrics-prometheus/src/main/java/com/naturalist/metrics/prometheus/PrometheusMetricsSource.java`
- Modify: `apps/management-console/src/test/java/com/naturalist/console/metrics/FakeMetricsSource.java`
- Test: `adapters/metrics-prometheus/src/test/java/com/naturalist/metrics/prometheus/CacheReadingsTest.java`

**Interfaces:**
- Consumes: the meter names (Task 1).
- Produces:
  - `public record CacheReading(String cache, String type, Double entries, @Nullable Double ageSeconds,
    @Nullable Double failedBuilds) implements ValueObject` — age and failed builds null for a keyed cache;
    `invariants()` require non-blank `cache`, `type` in {`snapshot`, `keyed`}, `entries` ≥ 0.
  - `MetricsSource`: `MetricsAnswer<CacheReading> caches(Window window);` (Javadoc: unanswered when the store is
    unreachable, never throws; an empty list when no cache reports).
  - `CacheReadings.read(Function<String, MetricsAnswer<MetricSample>> instant, Window window)`, mirroring
    `HealthReadings.read`: three instant queries — `naturalist_cache_entries`, `naturalist_cache_age`,
    `sum by (cache) (increase(naturalist_cache_builds_total{outcome="failed"}[<window.length() as PromQL duration>]))`
    — joined by the `cache` label, sorted by name. Any of the three unanswered → unanswered. Check the exported names
    against a live scrape (`curl -s localhost:<app port>/actuator/prometheus | grep naturalist_cache`) and use what
    Micrometer emits (the age gauge may carry a unit suffix).
  - `FakeMetricsSource.caches(List<CacheReading>)` setter and `caches(Window)` answering it (unanswered by default,
    like its `health`).

- [ ] **Step 1: Write the failing tests** `CacheReadingsTest` with a stub `instant` function: two caches across the
  three queries → two readings sorted by name with the right numbers; a keyed cache has null age and failed builds; all
  three answered but empty → `MetricsAnswer.of(List.of())` (Review Focus 5); one query unanswered → unanswered.
- [ ] **Step 2: Run to see them fail** — `mvn -pl adapters/metrics-prometheus -am test -Dtest=CacheReadingsTest
  -Dsurefire.failIfNoSpecifiedTests=false`.
- [ ] **Step 3: Implement** `CacheReading`, the port method, `CacheReadings`, `PrometheusMetricsSource.caches`
  (`return CacheReadings.read(this::instant, window);`) and the fake.
- [ ] **Step 4: Run to see them pass.**
- [ ] **Step 5: Commit point** — `Metrics: cache readings from Prometheus`.

---

### Task 7: Caches table on `/metrics`

**Files:**
- Modify: `apps/management-console/src/main/java/com/naturalist/console/metrics/MetricsController.java` (`metrics`,
  `page`, record `MetricsPage`)
- Modify: `apps/management-console/src/main/jte/metrics/page.jte`
- Test: `apps/management-console/src/test/java/com/naturalist/console/metrics/MetricsControllerWebMvcTest.java`

**Interfaces:**
- Consumes: `MetricsSource.caches(Window)`, `CacheReading`, `FakeMetricsSource.caches(List)` (Task 6).
- Produces: `MetricsPage` gains `boolean cachesAnswered` and `List<CacheReading> caches`.

- [ ] **Step 1: Write the failing tests** in `MetricsControllerWebMvcTest`:
  - `metrics_showsCachesTable`: fake answers `tree-of-life` (snapshot, 32 entries, age 120 s, 0 failed) and
    `compound-depiction-svg` (keyed, 5); the page has a table with heading "Caches" and both names, `32`, `5`.
  - `metrics_cacheWithFailedBuilds_marked`: a snapshot with 2 failed builds → its row carries
    `class="metrics-cache-failing"`.
  - `metrics_noCaches_saysNoneReported` (Review Focus 5): empty answer → "No caches reported".
  - `metrics_cachesUnanswered_saysNotAnswered`: unanswered → the same "not answered" wording the health section uses.
- [ ] **Step 2: Run to see them fail** — `mvn -pl apps/management-console test -Dtest=MetricsControllerWebMvcTest`.
- [ ] **Step 3: Implement.** `metrics(...)` passes `metrics.caches(view.query().window())` into `page(...)`; `page`
  runs it through the same `section(methodObserver, given, "caches")` degradation as `health`, and leaves out a reading
  that fails `valueObject` (as gauges are). `page.jte` gets a **Caches** section after health: columns Cache, Type,
  Entries, Age, Failed builds (age shown as whole seconds; `—` when null); rows in the order given.
- [ ] **Step 4: Run to see them pass**, then `mvn -pl apps/management-console verify` (includes `PackagedJarIT`).
- [ ] **Step 5: Commit point** — `Console: caches on the metrics page`.

---

### Task 8: Gates

- [ ] **Step 1:** Full verify (kernel change): `mvn verify` from the root → BUILD SUCCESS.
- [ ] **Step 2:** `mvn install -DskipTests && mvn rewrite:run` (no `-q`, nothing after it). Review `git diff`; keep its
  fixes, fix every `/*~~>*/` marker by hand, and rerun `rewrite:run` only if you edited by hand; clean when it changes
  nothing.
- [ ] **Step 3:** Credential grep from root `CLAUDE.md` returns nothing; version grep returns nothing outside the root
  pom.
- [ ] **Step 4:** After every build has finished, dispatch `observability-reviewer` with `checkout:
  /Users/pat/dev/naturalist` (or the worktree), `base: b8fd7bac`, and `pin:` the output of
  `git -C <checkout> diff b8fd7bac -- '*/src/main/java/*' | git hash-object --stdin`. Fix every main-section finding
  and re-dispatch until `No findings`; report to Pat only unsettled findings and every "Existing code" row.
- [ ] **Step 5:** Smoke: run the app (`mvn install` first), open `/metrics` as admin, see `tree-of-life` and
  `compound-depiction-svg` rows after visiting a chemistry compound page.
