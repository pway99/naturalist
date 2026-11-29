# Observe-and-filter: design memo

**Status:** decided 2026-11-29 (see Decisions); built 2026-11-29 on branch `claude/observe-and-filter`.
**Closes:** the M14 walk exemption ("for now, a collection ... may skip the whole-collection
check"); work-tracker small backlog; follow-ups D17.

## Problem

A consumer that can carry on without the bad elements (a list page, a catalog contribution, a
read-side assembler) checks each element, counts each failure at `WARN`, and keeps the rest. A
whole-collection kind check (`entityNameCollection`, `observableCollection`) cannot do this,
because one bad element fails the check and the consumer refuses everything. So the code spells
it out by hand. About 40 sites in 19 files use the same idiom:

```java
// ChemistryController.list
depicted.stream()
        .filter(n -> !methodObserver.state(s -> s
                .entityName(n, "depictedCompound"))
                .observe(Level.WARN)
                .isNotValid())
```

M14 tolerates this "for now". Two kernel places already do it by hand:

- **`Pages.validRows`** filters a `Page`'s rows with `namedEntity(row, kind)` at `WARN` under the
  caller's `MethodObserver`, and keeps the paging. It is limited to `Named` rows in a `Page`.
- **The `BehavioralCollection` constructor** filters *nulls only*. It counts `containsNull` once
  for the whole input and keeps invalid elements on purpose (Pat, 2026-11-27: the consumer
  decides). That is a different policy, and this memo does not change it.

## Constraints

- **M2:** the kind follows where the value came from. Elements of a parameter are `arguments`,
  and an acquired or computed collection is `state`. The helper must not blur the two.
- **M3:** a null *collection* and a bad *element* lead to different responses (empty versus
  skip), so they stay two observations.
- **M4:** a helper shared for DRY reasons counts under the caller's `MethodObserver`, never under
  a method-name string.
- **J6:** each failure is counted under the label the caller gives (`Class.method.label`), the
  same tag that today's hand-written filter produces, so the dashboards do not move.
- **B1:** a list request returns what it can, and invalid entries are observed where they were
  found. The level is usually `WARN` (our own data), but `INFO` for caller-sent lists.

## Options

### A. A predicate on `MethodObserver` (recommended)

```java
public <T> Predicate<T> validState(Level level, BiConsumer<Constraints, T> check)
public <T> Predicate<T> validArguments(Level level, BiConsumer<Constraints, T> check)
```

The call site keeps its stream:

```java
depicted.stream()
        .filter(methodObserver.validState(Level.WARN, (s, n) -> s.entityName(n, "depictedCompound")))
```

- About 10 lines in `MethodObserver`. It works on any `Stream`, `Set`, `Map` entry or `Page`, so
  it makes no decision about collection types.
- A null element fails through the kind constraint itself (`entityName` fails on null, M17), so
  it needs no separate null handling.
- `Pages.validRows` becomes a one-line use of it. It stays a helper, because it also rebuilds the
  `Page`.
- The null collection is still the caller's own `state(...)` check before the stream (M3).
- **Against:** it is a predicate with a side effect (a count per test). That is the same thing
  the hand-written filter does today, only named.

### B. A collection-returning helper

`List<T> keepValidState(Collection<T> values, Level level, BiConsumer<Constraints, T> check)`, which
folds the null collection in as an empty list counted under a given name. **For:** one call
instead of a check plus a stream. **Against:** it fixes the result type to `List` (callers want a
`Set` or keep streaming), it takes a second label for the null case, and it merges two responses
that M3 keeps apart.

### C. A `Constraints` method such as `eachValid(...)`

This does not work: `Constraints` records outcomes and returns no values, so it cannot filter.
It is listed only to rule it out.

## Migration and enforcement

- A small OpenRewrite recipe, `ObserveAndFilter`, rewrites the idiom
  `.filter(x -> !<mo>.state(s -> s.K(x, "l")).observe(L).isNotValid())` into
  `.filter(<mo>.validState(L, (s, x) -> s.K(x, "l")))`, and likewise for `arguments`. Run once
  with `mvn rewrite:run`, then the recipe joins `EnforceArchitecture` as a marker for any
  hand-written form that remains.
- M14's "for now" sentence is replaced with: *a consumer that leaves out invalid elements filters
  with `validState` / `validArguments`, and skips the whole-collection check.*
- The tag names do not change, so no alert moves.

## Recommendation

**Option A.** Two predicate factories on `MethodObserver` (plus `Observer` overloads that take the
method name, for methods that observe once, M4), one recipe that rewrites the 40 sites, and a
one-sentence M14 change. `BehavioralCollection` stays as it is, because its policy (keep invalid
elements, drop nulls) is deliberately different.

## Open questions for Pat

1. Is a **predicate with a counting side effect** acceptable, or do you prefer B's explicit
   collection return?
2. Should the recipe **auto-rewrite** the 40 sites in one diff, or only mark them, so that each
   domain converts in its own sweep?
3. Should `BehavioralCollection` also leave out *invalid* elements (not just nulls) through this
   predicate? The memo assumes no, per your 2026-11-27 ruling.

## Decisions (Pat, 2026-11-29)

- **Option A:** `MethodObserver.validState` / `validArguments` predicates (plus `Observer`
  overloads taking the method name).
- **Migration:** rewrite only where the recipe stays simple. `ObserveAndFilter` rewrites the exact
  one-constraint shape `.filter(x -> !<mo>.state(s -> s.K(x, "l")).observe(L).isNotValid())` (and
  `arguments`); any other shape (several constraints, a block lambda) is only **marked**, and
  those sites are edited by hand. If even the simple rewrite proves complex, the recipe is a
  search marker only and every site is edited by hand.
- **`BehavioralCollection` stays as is** (drops nulls, keeps invalid elements; ruling of 2026-11-27).
