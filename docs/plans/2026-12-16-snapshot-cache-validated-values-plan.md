# A snapshot cache answers only valid values — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** `SnapshotCache` refuses any value that breaks its own rules. Readers of a cached value
trust it, so `TreeOfLifeQueryImpl` stops walking the whole `CladeForest` on every read.

**Architecture:** The cached type is bounded to `Observable`. The cache checks `empty` once at
`start` and each build candidate in `rebuild()`, where it already refuses a null candidate. The
tree-of-life reader drops its per-read `readModel(forest)` observation. The standards gain Pat's
ruling (2026-12-16) as an exception to P2/J4, so the observability reviewer does not flag the
removed check.

**Tech Stack:** Java 25, JUnit 5, AssertJ, Micrometer `SimpleMeterRegistry`.

**Spec:** [`docs/plans/2026-12-16-snapshot-cache-validated-values-design.md`](2026-12-16-snapshot-cache-validated-values-design.md)

## Global Constraints

- No `var`, no star imports, IntelliJ format (`mvn rewrite:run`).
- Argument checks go through the Observer (`observer.arguments(...)`), not `requireNonNull`.
- Never weaken a test or gate to pass. Every existing `SnapshotCacheTest` case still asserts what
  it asserts today.
- Do not commit. Stage only; Pat commits.
- This is a kernel change: the gate is a full `mvn verify` from the root.

## Review Focus

1. **A null build result** must still be refused and counted as a failed build, under the name
   `<Owner>.rebuild.candidate`. `ObservableConstraint` fails on null, so the name is unchanged. Only
   the `constraint` tag changes, from the not-null constraint's class to `ObservableConstraint`.
   The existing `nullBuild_keepsOldValue_andCountsFailure` test pins the behavior.
2. **An invalid first build** must leave the valid `empty` value answering and schedule the one
   retry, exactly like a build that throws. Test: `invalidFirstBuild_keepsEmpty_andSchedulesRetry`
   (Task 1).
3. **An invalid `empty`** is a wiring defect. `start` must throw before it builds or registers
   meters. Test: `invalidEmpty_refusedAtStart` (Task 1).
4. **An invalid candidate after a good build** keeps the good snapshot. Its broken rules are
   counted at WARN, kind=state, under `<Owner>.rebuild.candidate…`. Test:
   `invalidBuild_keepsOldValue_countsFailure_andWarns` (Task 1).
5. **`CladeForest.empty()`** must satisfy its own invariants, or the tree-of-life cache refuses to
   start. The existing `TreeOfLifeQueryImplTest` startup cases cover it (Task 2).

---

### Task 1: `SnapshotCache` refuses invalid values

**Files:**
- Modify: `kernels/framework/src/main/java/com/naturalist/cache/SnapshotCache.java`
- Test: `kernels/framework/src/test/java/com/naturalist/cache/SnapshotCacheTest.java`

**Interfaces:**
- Produces: `public final class SnapshotCache<T extends Observable>`. `start(...)` keeps both
  overloads with unchanged parameters; only the type bound changes. `get()` is unchanged, and its
  javadoc says the answer has passed its own invariants.

- [ ] **Step 1: Move the test to an `Observable` value.** In `SnapshotCacheTest`, add
  `record Count(int value) implements ValueObject` with invariants
  `c -> c.isTrue(value >= EMPTY, "notBelowEmpty")`. The `start(Supplier<Integer>)` helper keeps its
  signature and wraps each result: a null stays null, and `n` becomes `new Count(n)`. `EMPTY`
  becomes `new Count(-1)`, and `entries` becomes `Count::value`. Existing assertions on
  `cache.get()` compare against `new Count(n)`; change nothing else in them.

- [ ] **Step 2: Write the failing tests**

```java
@Test
void invalidBuild_keepsOldValue_countsFailure_andWarns() {
    SnapshotCache<Count> cache = start(() -> builds.incrementAndGet() == 2 ? -2 : builds.get());

    events.publish(new Changed(1));

    assertThat(cache.get()).isEqualTo(new Count(1));
    assertThat(failed()).isEqualTo(1.0);
    double warned = meters.find(MeterNames.CHECK).tag(MeterNames.KIND, "state")
            .tag(MeterNames.LEVEL, "warn").tag(MeterNames.OUTCOME, MeterNames.VIOLATED)
            .counters().stream()
            .filter(c -> c.getId().getTag(MeterNames.NAME).startsWith("SnapshotCacheTest.rebuild.candidate"))
            .mapToDouble(c -> c.count()).sum();
    assertThat(warned).isGreaterThanOrEqualTo(1.0);
}

@Test
void invalidFirstBuild_keepsEmpty_andSchedulesRetry() {
    SnapshotCache<Count> cache = start(() -> -2);

    assertThat(cache.get()).isEqualTo(EMPTY);
    assertThat(cache.retryPending()).isTrue();
    assertThat(failed()).isEqualTo(1.0);
}

@Test
void invalidEmpty_refusedAtStart() {
    assertThatThrownBy(() -> SnapshotCache.start(CacheName.of("test-snapshot"), SnapshotCacheTest.class,
            new Count(-5), () -> new Count(1), Count::value, events, List.of(Changed.class), LONG_DELAY))
            .isInstanceOf(InvariantViolationException.class);
}
```

  (`MeterNames.LEVEL`/`OUTCOME`/`VIOLATED` and `Level.WARN.tagValue()`: use whatever constants the
  test's existing imports offer; `"warn"` is the tag value.)

- [ ] **Step 3: Run them and see them fail**

Run: `mvn -pl kernels/framework test -Dtest=SnapshotCacheTest`
Expected: the three new tests FAIL (the invalid candidate is swapped in, and the invalid empty is
accepted). Every other case PASSES.

- [ ] **Step 4: Implement in `SnapshotCache`**
  - Bound the class and both `start` overloads to `T extends Observable`.
  - In `start`'s `observer.arguments("start", …)`, replace `.notNull(empty, "empty")` with
    `.observable(empty, "empty")`.
  - In `rebuild()`, replace `s.notNull(next, "candidate")` with `s.observable(next, "candidate")`.
    Keep the WARN, the failed-build count, and keeping the current snapshot.
  - Update the class javadoc and the javadoc of `get()`/`rebuild()`. Each answer has passed its
    own invariants, and the cached type must be immutable. A reader does not observe it again
    (standards P2 exception, Pat 2026-12-16).

- [ ] **Step 5: Run the tests and see them pass**

Run: `mvn -pl kernels/framework test -Dtest=SnapshotCacheTest`
Expected: PASS, all cases.

- [ ] **Step 6: Stage**

```bash
git add kernels/framework/src/main/java/com/naturalist/cache/SnapshotCache.java kernels/framework/src/test/java/com/naturalist/cache/SnapshotCacheTest.java
```

### Task 2: Readers trust the cache — tree of life and the standards

**Files:**
- Modify: `domains/clades/clades-core/src/main/java/com/naturalist/library/TreeOfLifeQueryImpl.java` (`snapshot`, its callers, the class javadoc)
- Modify: `docs/observability-standards.md` (P2 and J4)
- Modify: `.claude/agents/observability-reviewer.md`
- Stage with: both design docs `docs/plans/2026-12-16-snapshot-cache-validated-values-{design,plan}.md`

**Interfaces:**
- Consumes: `SnapshotCache<CladeForest>` from Task 1 (`CladeForest` is a `ReadModel`, hence `Observable`).

- [ ] **Step 1: Remove the per-read observation.** Delete `snapshot(MethodObserver)` and read
  `tree.get()` at each of its five call sites (`getByName`, `outline`, `outlineOf`, `ancestry`,
  `tree`). Every method keeps its own `methodObserver` for its argument checks; `tree()` keeps its
  `singleRoot` check. In the class javadoc, replace "Each port call reads the snapshot once" with
  wording that says each call reads the snapshot once and trusts it, because the cache refuses an
  invalid forest. Drop the `Level`/`MethodObserver` imports only if nothing else uses them.

- [ ] **Step 2: Write the ruling into the standards.** In `docs/observability-standards.md`:
  - Under **P2**, add one exception sentence: a value read back from a `SnapshotCache` is not
    observed again by its reader. The cache checks each value's invariants when it is built and
    refuses an invalid one, and a cached type is immutable (Pat, 2026-12-16). The example is
    `TreeOfLifeQueryImpl` reading `tree.get()`.
  - Under **J4**, in the "No, or it is someone else's call" bullet, add the same case as one line
    pointing back to P2.

- [ ] **Step 3: Tell the reviewer.** In `.claude/agents/observability-reviewer.md`, next to the
  P2 item in its checklist (line ~82), add: "Do not report a missing observation of a value read
  from `SnapshotCache.get()`: the cache guarantees it (standards P2 exception)."

- [ ] **Step 4: Run the clades tests**

Run: `mvn -pl domains/clades/clades-core -am test -Dtest='TreeOfLifeQueryImplTest,CladeForestTest' -Dsurefire.failIfNoSpecifiedTests=false`
Expected: PASS.

- [ ] **Step 5: Stage**

```bash
git add domains/clades/clades-core/src/main/java/com/naturalist/library/TreeOfLifeQueryImpl.java docs/observability-standards.md .claude/agents/observability-reviewer.md docs/plans/2026-12-16-snapshot-cache-validated-values-design.md docs/plans/2026-12-16-snapshot-cache-validated-values-plan.md
```

### Task 3: Gates

- [ ] **Step 1:** `mvn verify` from the root (kernel change: full reactor). Expected: BUILD SUCCESS.
- [ ] **Step 2:** `mvn install -DskipTests && mvn rewrite:run` (no `-q`, no trailing command).
  Review `git diff`, keep its fixes, and fix any `/*~~>*/` marker by hand.
- [ ] **Step 3:** Run the credential grep from CLAUDE.md. Expected: no output.
- [ ] **Step 4:** After every build has finished, dispatch `observability-reviewer` with
  `checkout: /Users/pat/dev/naturalist`, `base: main`, and `pin:` from
  `git diff main -- '*/src/main/java/*' | git hash-object --stdin`. Fix every finding in the
  main section, then re-dispatch until it reports `No findings`. Report the "Existing code" rows
  to Pat; do not fix them.
