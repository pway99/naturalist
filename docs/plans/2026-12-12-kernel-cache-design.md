# Kernel cache: named in-memory caches you can find and watch

Design for piece 1 of 2. Piece 2 (a navigation snapshot that holds the lineages of every catalogued taxon, refreshed
when a domain adds one) gets its own design afterwards and builds on this one.

## Intent

Today the only cache that matters, the tree of life in `TreeOfLifeQueryImpl` (clades-core), carries about sixty lines of
hand-written snapshot logic: build at startup, rebuild on events, one builder at a time, keep the old snapshot when a
build fails, retry a failed first build once. The next cache would copy those lines. A second cache, the SVG map in
`DepictionRenderer` (chemistry-console), is a bare `ConcurrentHashMap` that nothing can see.

Pat wants a cache abstraction in `kernels/framework` so that:

1. the caching logic is written once, and
2. every object held in memory by a cache can be found. Pat keeps an eye on caches in two ways:
   - **a Micrometer gauge per cache**, and
   - **static code analysis**: finding every place the code uses the cache framework's types (`jvm_find_type`).

Navigation is a very hot path and will be served from an in-memory snapshot (piece 2). The keyed cache will eventually be
replaced by Redis.

## Goals

- Two cache types in `kernels/framework`, package `com.naturalist.cache`:
  - **`SnapshotCache<T>`**: one value, built at startup, rebuilt when named events arrive. Always in memory.
  - **`KeyedCache<K, V>`**: entries computed on first read. A port with an in-memory adapter now; a Redis adapter later
    behind the same interface.
- Every cache has a **`CacheName`** (kebab-case, e.g. `tree-of-life`, `compound-depiction-svg`), which is the `cache` tag
  on its meters.
- Every cache registers its own gauges when it is created; no caller writes metrics code.
- `TreeOfLifeQueryImpl` and `DepictionRenderer` move onto the new types **with no change in behaviour**.
- The caches show on the console's `/metrics` page (Pat, 2026-12-13), not only in a Prometheus scrape.
- After the move, `jvm_find_type com.naturalist.cache.SnapshotCache` and `... KeyedCache` list every cache in the app.

## Non-goals

- The Redis adapter. The port is shaped so it can be added; it is not built here.
- Eviction, size bounds or expiry for the in-memory keyed cache. Today's one keyed cache never empties and stays that
  way; Redis brings eviction when it comes.
- A gate (ArchUnit or rewrite recipe) flagging bare `ConcurrentHashMap` fields as hidden caches. Most such maps are not
  caches; it would raise mostly false alarms.
- The reflection caches in `Enums` and `NamedValues` (`ClassValue` keyed by class). They are per-class metadata, not
  domain objects, and stay as they are.
- Widening the tree-of-life snapshot, new domain events, or anything about EOL beyond today's anchor lineages
  (all piece 2).
- More than one app instance for `SnapshotCache`. It rebuilds on in-process `DomainEvents`; a second instance needs
  another transport behind that port (see the 2026-12-09 tree-of-life design).

## Anti-goals

- A read that waits on a build. The snapshot must keep answering from the current value while a new one is built.
- A failed build that empties the cache or throws to a reader.
- A cache whose name or gauge must be added by hand somewhere else, so it can be forgotten.
- A keyed cache whose values only work in memory, so that switching to Redis becomes a rewrite.

## Approaches

1. **Two kernel types, no new library (chosen).** `SnapshotCache<T>` and a `KeyedCache<K, V>` port with an in-memory
   adapter, gauges per cache, built on what the kernel already has (`DomainEvents`, `Metric`, `Observer`).
2. **A `Cache` port with a Caffeine adapter in `adapters/`**, as `Resilience` has resilience4j. Gives eviction, expiry
   and Caffeine's Micrometer stats, at the cost of a new dependency and a port with one adapter. Caffeine is a keyed
   cache, so the snapshot-plus-events logic would still be ours beside it.
3. **Snapshot only.** Extract the `TreeOfLifeQueryImpl` logic and leave `DepictionRenderer` alone. Smallest, but the
   keyed cache stays invisible to both of Pat's ways of watching caches.

Pat chose 1 (2026-12-12), with one change once he said the keyed cache will be replaced by Redis: `KeyedCache` is a port
(interface) with the in-memory adapter in the kernel, and its keys and values must survive a trip through Redis.

## Design

### `CacheName`

A kebab-case kernel value naming one cache. Lives in `com.naturalist.cache` beside the caches (kernel names live in
their kernel, not in `domains/identifiers`). Builder's call whether it extends `NamedValue` or `EntityName`; it needs
the same validation and `@JsonValue` as those (see the kernel value-type Jackson rule).

### `SnapshotCache<T>`

A `final class`. What it does is exactly what `TreeOfLifeQueryImpl` does today, moved:

- **Construction** takes the `CacheName`, the empty value (what a reader gets before the first successful build), the
  build function (`Supplier<T>`), the `DomainEvents` bus and the event types that trigger a rebuild, and a way to count
  the value's entries for the gauge (`ToIntFunction<T>`). A builder or a constructor is the builder's call.
- **Start**: build once on the constructing thread, *then* subscribe to the event types (subscribing first would let
  `this` escape to the delivery thread mid-constructor, as `TreeOfLifeQueryImpl` notes today).
- **Read**: `get()` returns the current value with one volatile read. It never waits and never throws.
- **Always a full rebuild** *(my call, not Pat's)*: the build function sees neither the old value nor the events, and
  events are merged. Piece 2's snapshot holds only the catalogued part (thousands of taxa, read in batched queries), so
  a full rebuild per add is expected to be cheap enough; if piece 2 measures otherwise, it adds an incremental variant
  then rather than this design guessing at one now.
- **Rebuild**: an event marks the cache dirty; one thread builds at a time, and any other thread only marks it dirty;
  the builder loops until clean, so events during a build cost at most one more build. Same `dirty` / `building` flags
  and loop as today.
- **Failure**: a build that throws is noticed (`noticeError(..., Handling.SWALLOWED)`) and the current value stays.
- **First build fails** (database unreachable at startup): the empty value answers and one retry is scheduled after a
  delay (today one minute, `RETRY_DELAY`); a successful build before it cancels it. Once, never a loop (Pat, PL-31).
  The test hooks that exist today (`retryFirstBuild()`, `retryPending()`) move with it so the clades tests keep
  driving the retry without waiting.
- What the build *does* (which clades are invalid, which lineages are left out, each counted at WARN) stays in the
  consumer's build function. The cache only knows that a build succeeded or threw.

### `KeyedCache<K, V>` (port) and its in-memory adapter

- **Operations**, shaped for both a map and Redis:
  - look up a key, computing and storing the value when absent; a computation that yields *nothing* is **not stored**,
    so a later read tries again (this is today's `DepictionRenderer` rule: a SMILES that fails to render is not cached);
  - remove one key; remove all;
  - the entry count, for the gauge.
  Exact signatures are the builder's call; an `Optional<V>`-returning loader is the obvious fit for "nothing".
- **Keys** must have a stable string form that can become a Redis key. The kernel's typed identifiers (`EntityId`,
  `EntityName`, `NamedValue`) all do. Builder's call whether the port constrains `K` to those types or takes a key
  function.
- **Values** must round-trip through the project's Jackson mapper. The in-memory adapter stores objects as they are (no
  serialization cost today), so nothing enforces this at runtime; each consumer's test asserts its value type
  round-trips. Builder's call whether the port takes `Class<V>` now so the Redis adapter has it later.
- **Creation goes through a factory port** in the kernel (name the builder's call, e.g. `KeyedCaches`;
  not a `*Service`), with an in-memory implementation in the kernel. The app wires the in-memory factory in one
  configuration class, the way `DomainEventsConfiguration` wires `InMemoryDomainEvents`, so Redis later is one bean
  swap. Consumers get the factory injected and create their cache from it.
- **No eviction** in the in-memory adapter (non-goal above).

### Meters

Every cache registers its meters itself, at creation, through the kernel's `Metric` builder. Meter and tag names are
spelled once, in `MeterNames` or a sibling, so a reader cannot drift from a writer.

| Meter | Kind | Tags | Both types? |
|---|---|---|---|
| `naturalist.cache.entries` | gauge | `cache`, `type` (`snapshot` / `keyed`) | both |
| `naturalist.cache.age` (seconds since the last successful build; absent or NaN before the first) | gauge | `cache` | snapshot |
| `naturalist.cache.builds` | counter | `cache`, `outcome` (`succeeded` / `failed`) | snapshot |

A failed build is also noticed through the `Observer` as above (every exception noticed). The counter carries the
cache's name, which the Observer's class/method tags cannot, since every snapshot fails inside the same kernel method.

**One gauge per name, the live instance.** Micrometer keeps the first gauge registered under a name and tags and ignores
later ones, and `Metric.registerGauge` holds a strong reference. Test graphs construct `TreeOfLifeQueryImpl` many times
per JVM, so a later cache under an existing name must replace the earlier gauge (remove, then register) rather than be
ignored, and the earlier instance must not be kept alive by its gauge. Mechanism is the builder's call.

**A name reused by another consumer** *(Pat's ruling, 2026-12-13)*: the same owner class registering a name again
replaces its earlier gauge, so test graphs and Spring's cached test contexts work. A name an earlier registration claimed
from a different owner class is refused at startup: the `nameUnique` state check throws (`throwWhenInvalid()`) before
anything is removed or registered, and the first owner's gauge stays. Over a shared store such as a future Redis adapter,
two classes sharing a name share one key space, which ends in deserialization errors or silently wrong values.

### Caches on the `/metrics` page

Pat wants the cache meters on the console's `/metrics` page as well as in Prometheus (2026-12-13).

Today's reader cannot show them: `observability.metrics.Source` lists only `OBSERVATIONS` and `REQUESTS`, counters
and timers, and `Source.other()` assumes exactly two sources, so a cache source in the explorer would reshape the
explorer. *(My call, not Pat's:)* caches get **their own panel**, the way the health panel has its own port method
(`MetricsSource.health()` → `Gauge` readings → `GaugeBar`), rather than a third explorer `Source`:

- `MetricsSource` gains one method (name the builder's call, e.g. `caches()`), returning a `MetricsAnswer` of one
  reading per cache: name, type, entries now, and for a snapshot its age and its failed builds over the page's window.
  The reading is a kernel `ValueObject` in `observability.metrics`. Like every `MetricsSource` method it comes back
  unanswered when the store is unreachable and never throws.
- `metrics-prometheus` answers it with PromQL over the three cache meters, grouped by `cache`.
- `/metrics` in management-console shows a **Caches** table, one row per cache, sorted by name: name, type, entries,
  age, failed builds. A cache with failed builds in the window is marked. Admin-only, like the rest of the page.
- `FakeMetricsSource` (management-console tests) answers it too.

This is a separate slice from the kernel types and lands after them (PR size, ADR-019).

### Moving the two consumers

- **`TreeOfLifeQueryImpl`**: holds a `SnapshotCache<CladeForest>` named `tree-of-life`, built from today's `build`
  method, rebuilt on `CladesChanged` and `EolHierarchyChanged`, empty value `CladeForest.empty()`, entry count the
  forest's clade count. Its own `snapshot` / `dirty` / `building` / `built` / `retry` fields and `refresh` / `rebuild` /
  retry methods go. The Javadoc's description of the snapshot moves to `SnapshotCache`; the class keeps what is
  specific to it (what goes in the forest, what is read per view).
- **`DepictionRenderer`**: its `svgCache` map becomes a `KeyedCache<DepictionId, String>` named
  `compound-depiction-svg`, created from the injected factory. A failed render is still noticed and still not cached.
- Existing tests for both keep passing. *(My calls:)* `TreeOfLifeQueryImpl` keeps package-private `retryFirstBuild()`
  and `retryPending()` as one-line pass-throughs to its cache, so the clades tests do not change;
  `ChemistryControllerTestConfig`, which builds `new DepictionRenderer()`, is changed to pass the in-memory factory
  (DepictionRenderer gets no default constructor).

### Tests

- `SnapshotCache` gets its own tests in `kernels/framework`: reads never block during a build, an event during a build
  causes exactly one more build, a failed build keeps the old value, a failed first build retries once and a success
  cancels the retry, meters carry the name. (These are tests of kernel production code, not of test infrastructure.)
- The in-memory `KeyedCache` gets a contract test written so a Redis adapter can later run the same contract.

## Constraints

- `kernels/framework` may depend only on Jackson, Commons, Micrometer and JSpecify: no Spring, no Caffeine.
- Project rules apply in full: no `var`, explicit imports, IntelliJ format, Observer for argument checks (bean
  constructors keep `requireNonNull`), every throw observed, observability review before done.

## Left to the builder

- The cache panel's method and reading names, its exact layout, and how age is shown (seconds, or a humanised span).
- `CacheName`'s supertype; constructor vs builder for `SnapshotCache`; exact `KeyedCache` signatures and key
  constraint; whether the port takes `Class<V>`; the factory's name; how a replaced gauge is removed; whether `age`
  is absent or NaN before the first build.
