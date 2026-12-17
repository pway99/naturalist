# A snapshot cache answers only valid values — design

## Why

`TreeOfLifeQueryImpl.snapshot` observes the cached `CladeForest` on every `tree()`, `ancestry()`,
`outline`, `getByName` and `outlineOf` call. That walks every clade, every lineage and the
`uniqueName` / `uniqueBookmark` streams on each read, and the cost grows linearly with the forest. A
value is cached because it is read on a hot path. The read should not redo work that only changes
when the value is rebuilt.

## Ruling (Pat, 2026-12-16)

A cached value was checked when it was built, and it is cached because hot paths read it. A
consumer of a value returned from the cache may assume that value is valid, and it does not
observe the value again. This is an exception to P2 and J4 ("observe wherever a value is
consumed").

The exception holds only while two conditions hold. The cache keeps both:

1. **Nothing invalid enters the cache.** The cache checks a new value's rules once, when it is
   built, and refuses a value that breaks them.
2. **A cached value cannot change after its check.** The cached type is deeply immutable.
   `CladeForest.of` copies its collections (`List.copyOf` / `Map.copyOf`), and its parts are records.

## Goals / non-goals

- Goal: a read of a sound snapshot does no invariant walk.
- Goal: the guarantee belongs to `SnapshotCache`, so it covers every cache, not only the tree of life.
- Non-goal: counting a reader of a broken snapshot. A broken snapshot can no longer be served.
- Anti-goal: a cache that serves a value nobody checked.

## Design

- `SnapshotCache<T extends Observable>`: the type bound says the cached value has rules the cache
  can check.
- `start` checks `empty` as an argument (`observable(empty, "empty")`) next to its other argument
  checks. An invalid empty value is refused at startup.
- `rebuild()` already refuses a null build result and keeps the current snapshot. It now also
  refuses a candidate that breaks its rules. The `notNull(next, "candidate")` state check becomes
  `observable(next, "candidate")` at WARN, which fails for null as well. Either way the build
  counts as failed in `CacheMeters` and the current snapshot stays. The walk runs once per
  rebuild.
- `TreeOfLifeQueryImpl.snapshot(methodObserver)` becomes `tree.get()` with no observation. The
  `methodObserver` parameter goes where it is no longer used, and its javadoc says the cache
  guarantees validity.
- `SnapshotCacheTest` caches a small `Observable` test value in place of `Integer`. It adds one
  case: a build that answers an invalid value is refused, counted, and the previous snapshot keeps
  answering.
- Standards: add the ruling to `docs/observability-standards.md`, as an exception under P2 and
  in J4, with `SnapshotCache.get()` as the example. Add one line to
  `.claude/agents/observability-reviewer.md` so the reviewer does not flag the removed read check.

## Metric names

- `TreeOfLifeQueryImpl.<method>.forest.*` (kind=state, level=warn) is no longer emitted. It has
  never fired, because `CladeForest.of` refuses a broken forest first, so no existing alert or
  console view reads it.
- `TreeOfLifeQueryImpl.rebuild.candidate`: a null candidate keeps this name. An invalid candidate
  also emits its nested rule names under it, for example `…rebuild.candidate.uniqueName`.

## Approaches

1. **Re-emit stored violations under each reader's scope** (the original brief). It keeps the
   per-reader count, but it needs a new kernel affordance (rescoping an `InvariantObservation`)
   used only by this class, and it still counts readers of a value that should never be served.
   Rejected.
2. **Cache a verdict and re-observe only when the forest is broken.** It keeps names exactly,
   with no framework change. But the guarantee would rest on `CladeForest.of` throwing, and a
   broken value could still be served. Superseded by the ruling.
3. **The cache refuses invalid values, and readers trust it** (chosen, Pat 2026-12-16). Nothing
   invalid is ever served, so there is nothing per reader to count. The rule lives in one generic
   place.

Also rejected:

- Dropping the per-read check *without* a build-time guarantee. Validity would then rest on one
  factory method staying correct.
- Sampling the check (every Nth read). The counts become unreliable.

## Left to the builder

- The exact wording of the standards exception and its placement (P2 note vs J4 bullet).
- The name and shape of the test `Observable` in `SnapshotCacheTest`.
