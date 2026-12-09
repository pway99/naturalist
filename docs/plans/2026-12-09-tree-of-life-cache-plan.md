# Tree of life: a snapshot refreshed by events — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace the five-minute forest cache in `TreeOfLifeQueryImpl` with a snapshot built at startup and rebuilt on events, with references read per view.

**Architecture:** A `DomainEvents` port in `kernels/framework` (package `com.naturalist.events`) carries "something changed" signals; the app wires an in-memory implementation that delivers on one background thread, and test graphs a synchronous one. `TreeOfLifeQueryImpl` holds an immutable `CladeForest` (structure only) in an `AtomicReference`, builds it in its constructor, and rebuilds it on `CladesChanged` / `EolHierarchyChanged`, coalescing bursts. References are read once per view through `CladeQuery.references().forCladeNames(...)`.

**Tech Stack:** Java 25, Maven, JUnit 5, AssertJ, Spring Boot 4 (app wiring only), JTE (admin page).

**Spec:** [`docs/plans/2026-12-09-tree-of-life-cache-design.md`](2026-12-09-tree-of-life-cache-design.md)

## Global Constraints

- `kernels/framework` stays Spring-free and adds no dependency (Jackson / Commons / Micrometer / JSpecify only).
- Every domain record implements one of the six markers: the event records implement `ValueObject`.
- No `var`, no star imports; IntelliJ format via `mvn rewrite:run` (root `CLAUDE.md`).
- Argument checks go through the Observer (`observer.arguments(...).throwWhenInvalid()`), not `requireNonNull`, except bean constructors.
- Never weaken the N+1 gate, ArchUnit rules or rewrite recipes to make a test pass.
- Worktree builds use a private m2: `-Dmaven.repo.local=<worktree>/temp/m2`.
- Gate per task: `mvn install -pl <changed> -amd`, then `mvn rewrite:run -pl <changed>` (no `-q`, no trailing `tail`); observability reviewer on any `src/main/java` change before the final commit.

## Review Focus

1. **A read during a rebuild** must answer from the old snapshot without waiting — pinned in Task 3 (`read_duringRebuild_answersFromOldSnapshot`).
2. **A rebuild that throws** (a query fails mid-build) must leave the old snapshot serving, and be noticed — Task 3 (`rebuild_failing_keepsOldSnapshot`).
3. **A burst of events** (twenty saves in a row) must cost at most two builds — Task 3 (`burst_ofEvents_coalescesToAtMostTwoBuilds`).
4. **An empty database** must give an empty tree from every port method, never a throw — Task 3 (`emptyDatabase_answersEmptyTree`).
5. **A handler that throws** must not reach the publisher or stop later deliveries — Task 1 (`publish_handlerThrows_laterHandlersStillRun`).

---

### Task 1: The `DomainEvents` port and its two implementations

**Files:**
- Create: `kernels/framework/src/main/java/com/naturalist/events/DomainEvents.java`
- Create: `kernels/framework/src/main/java/com/naturalist/events/InMemoryDomainEvents.java`
- Test: `kernels/framework/src/test/java/com/naturalist/events/DomainEventsTest.java`
- Modify: `kernels/CLAUDE.md` (one paragraph under framework: what the port is for, that it is in-process, that a second instance needs another transport)

**Interfaces:**
- Produces:
  - `public interface DomainEvents { <E extends ValueObject> void publish(E event); <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler); static DomainEvents immediate(); }`
  - `immediate()` returns a synchronous implementation (delivers on the publishing thread, in subscription order); for test graphs.
  - `public final class InMemoryDomainEvents implements DomainEvents, AutoCloseable` — one daemon thread named `domain-events`, subscribers in a `CopyOnWriteArrayList`, `close()` shuts the executor down.
  - Both: a handler's exception is caught and counted with `observer.noticeError(...)`, and later handlers still run. Delivery matches on `type.isInstance(event)`.

- [ ] **Step 1: Write the failing tests** in `DomainEventsTest`:
  - `immediate_deliversToMatchingSubscribersOnly` — subscribe `A` and `B` (two test records implementing `ValueObject`), publish an `A`; the `A` handler received it, the `B` handler did not.
  - `immediate_publish_rejectsNull` — `assertThatThrownBy(() -> events.publish(null)).isInstanceOf(InvariantViolationException.class)`.
  - `publish_handlerThrows_laterHandlersStillRun` — first handler throws `IllegalStateException`, second records; publish returns normally and the second received the event (for both `immediate()` and `InMemoryDomainEvents`).
  - `inMemory_deliversOffThePublishingThread` — handler records `Thread.currentThread().getName()`; await with a `CountDownLatch` (1 s); name is `domain-events` and differs from the test thread.
  - `inMemory_deliversInPublishOrder` — publish 100 numbered events; the handler's list equals 0..99.
- [ ] **Step 2: Run** `mvn test -pl kernels/framework -Dtest=DomainEventsTest` — expected FAIL (types missing).
- [ ] **Step 3: Implement** the port, the private synchronous implementation behind `immediate()`, and `InMemoryDomainEvents` (single-thread executor with a daemon `ThreadFactory`).
- [ ] **Step 4: Run** the tests — expected PASS. Then the gate on `kernels/framework` (full reactor `-amd`: this is a kernel change).
- [ ] **Step 5: Commit** — `Kernel: DomainEvents, an in-process event port`.

---

### Task 2: The events and their publishers

**Files:**
- Create: `domains/clades/clades-api/src/main/java/com/naturalist/clades/CladesChanged.java`
- Create: `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/hierarchy/EolHierarchyChanged.java`
- Modify: `domains/clades/clades-core/src/main/java/com/naturalist/clades/CladeCommandImpl.java`
- Modify: `domains/clades/clades-core/src/test/java/com/naturalist/clades/CladesTestContextInternal.java` (provide `DomainEvents` as `DomainEvents.immediate()`)
- Test: `domains/clades/clades-core/src/test/java/com/naturalist/clades/CladeCommandImplTest.java`

**Interfaces:**
- Consumes: Task 1's `DomainEvents`.
- Produces:
  - `public record CladesChanged(CladeName clade) implements ValueObject` — the saved clade; invariant `entityName(clade, "clade")`; `static CladesChanged of(CladeName clade)`.
  - `public record EolHierarchyChanged() implements ValueObject` — no components; `static EolHierarchyChanged of()`.
  - `CladeCommandImpl(CladeSaveTransaction saveTransaction, DomainEvents events)`; `save` publishes `CladesChanged.of(clade.info().name())` after `saveTransaction.execute(clade)` returns, and not when it throws.

- [ ] **Step 1: Write the failing tests** in `CladeCommandImplTest`:
  - `save_publishesCladesChangedForTheSavedClade` — subscribe a recorder on the graph's `DomainEvents`; save a valid clade; recorder holds exactly `CladesChanged.of(<its name>)`.
  - `save_refused_publishesNothing` — save a clade that breaks `uniqueBookmark`; `InvariantViolationException` thrown and the recorder is empty.
- [ ] **Step 2: Run** `mvn test -pl domains/clades/clades-core -Dtest=CladeCommandImplTest` — expected FAIL.
- [ ] **Step 3: Implement** the two records and the publish in `CladeCommandImpl.save`; provide `DomainEvents.immediate()` in `CladesTestContextInternal.provisions`.
- [ ] **Step 4: Run** the tests — expected PASS; then the gate on `clades-api,clades-core,eol-api` with `-amd`.
- [ ] **Step 5: Commit** — `Clades: CladesChanged on save; EolHierarchyChanged event`.

---

### Task 3: The tree as a snapshot, rebuilt on events

**Files:**
- Modify: `domains/clades/clades-core/src/main/java/com/naturalist/library/CladeForest.java` (drop references; compute every trail in `of(...)` so nothing mutates after construction)
- Modify: `domains/clades/clades-core/src/main/java/com/naturalist/library/TreeOfLifeQueryImpl.java` (remove `FRESH_FOR`, `forest`, `forestReadAt`)
- Test: `domains/clades/clades-core/src/test/java/com/naturalist/library/TreeOfLifeQueryImplTest.java`, `CladeForestTest.java`

**Interfaces:**
- Consumes: Task 1's `DomainEvents`; Task 2's `CladesChanged`, `EolHierarchyChanged`; `CladeQuery.references().forCladeNames(Set<CladeName>)` (exists).
- Produces:
  - `CladeForest.of(List<CladeInfo> clades, Map<EolPageId, EolLineage> lineages)`; `CladeForest.empty()`; `CladeStep dressed(CladeStep step, Description description, List<CitationName> cited)`.
  - `TreeOfLifeQueryImpl(CladeQuery cladeQuery, EolHierarchyQuery eolHierarchyQuery, DomainEvents events)` — constructor builds the first snapshot synchronously (a failure is noticed and leaves `CladeForest.empty()`), then subscribes to both events. Port methods are unchanged.
  - Rebuild rule: a handler sets a `dirty` flag; if no build is running (`AtomicBoolean building`, compare-and-set), it loops `while (dirty.getAndSet(false)) build-and-swap`. A build that throws is noticed (`noticeError`) and the old snapshot stays.
  - Each port call reads the `AtomicReference<CladeForest>` once, then works only on that snapshot. `getByName` and the class intros gather the names of the steps they dress and make one `forCladeNames` call.

- [ ] **Step 1: Write the failing tests** in `TreeOfLifeQueryImplTest` (keep its existing 26):
  - `emptyDatabase_answersEmptyTree` — graph with empty clade sources: `tree()` has no children, `getByName(any)` is empty, `ancestry(any)` is empty; nothing throws.
  - `save_thenRead_showsTheNewClade` — save a new bookmark through `CladeCommand`; `getByName` finds it (immediate delivery rebuilt the snapshot).
  - `read_duringRebuild_answersFromOldSnapshot` — a stubbed `EolHierarchyQuery` whose `lineages` blocks on a latch during the second build: publish `EolHierarchyChanged` from another thread, then `getByName` on the test thread returns (with the old snapshot) within 200 ms; release the latch.
  - `rebuild_failing_keepsOldSnapshot` — stub `lineages` to throw on the second build; publish; `getByName` still returns the clade read in the first build.
  - `burst_ofEvents_coalescesToAtMostTwoBuilds` — count `lineages` calls with a build blocked on a latch; publish 20 events; release; at most 2 builds after the first.
  - `getByName_readsReferencesOnce` — the view's dressed steps carry their citations, and `forCladeNames` was called once (the N+1 gate also enforces this).
- [ ] **Step 2: Run** `mvn test -pl domains/clades/clades-core -Dtest='TreeOfLifeQueryImplTest,CladeForestTest'` — expected FAIL.
- [ ] **Step 3: Implement** the snapshot, the coalescing rebuild, and the per-view reference read. `CladeForestTest` loses its reference assertions and gains one that every trail is present right after `of(...)`.
- [ ] **Step 4: Run** the tests — expected PASS; then the gate on `domains/clades/clades-core -amd` (reaches the organism consoles and the management console).
- [ ] **Step 5: Commit** — `Clades: the tree of life as a snapshot rebuilt on events`.

---

### Task 4: App wiring, the refresh action, and the docs

**Files:**
- Create: `apps/management-console/src/main/java/com/naturalist/console/events/DomainEventsConfiguration.java` (`@Bean(destroyMethod = "close") DomainEvents domainEvents()` returning `new InMemoryDomainEvents()`)
- Modify: `apps/management-console/src/main/java/com/naturalist/console/admin/AdminCatalogController.java` (`@PostMapping("/admin/tree-of-life/refresh")` publishes `EolHierarchyChanged.of()` and redirects to `/admin/catalog?refreshed`)
- Modify: `apps/management-console/src/main/jte/admin/catalog.jte` (a "Refresh tree of life" form with the CSRF token, as `accountAction.jte` does; a confirmation line when `refreshed` is present)
- Test: `apps/management-console/src/test/java/com/naturalist/console/admin/AdminCatalogControllerTest.java` (create if absent, as a `@WebMvcTest` slice)
- Modify: `docs/runbooks/local-stack.md` ("Adding the EOL hierarchy" section: after `eol-importer promote` or `rollback`, press Refresh tree of life on `/admin/catalog`, or restart the app), `domains/clades/CLAUDE.md` (replace "read at most once every five minutes" with the snapshot and its events), `apps/CLAUDE.md` (the `eol-importer` entry gets the same one line)

**Interfaces:**
- Consumes: Task 1's `DomainEvents`, `InMemoryDomainEvents`; Task 2's `EolHierarchyChanged`.

- [ ] **Step 1: Write the failing tests** in `AdminCatalogControllerTest`:
  - `refresh_publishesEolHierarchyChangedAndRedirects` — POST with CSRF as an admin; status 302 to `/admin/catalog?refreshed`; a recording `DomainEvents` bean received `EolHierarchyChanged.of()`.
  - `refresh_withoutCsrf_isRefused` — POST without the token: 403, nothing published.
- [ ] **Step 2: Run** `mvn test -pl apps/management-console -Dtest=AdminCatalogControllerTest` — expected FAIL.
- [ ] **Step 3: Implement** the configuration, the action, the template form and the three doc edits.
- [ ] **Step 4: Run** the tests — expected PASS; then `mvn install -pl apps/management-console` (includes `PackagedJarIT`) and the rewrite gate; then the observability reviewer over the whole branch.
- [ ] **Step 5: Commit** — `Console: wire DomainEvents; Refresh tree of life action`.
