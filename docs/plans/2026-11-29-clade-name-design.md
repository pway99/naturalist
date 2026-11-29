# PL-23 CladeName: design memo

**Status:** decided 2026-11-29 (see Decisions). Nothing built.
**Source:** `docs/notes/parking-lot.md` PL-23; standards B1 ("The one exception is a slug with
no name type"); follow-ups B7 (arm `TypedPathVariable`).

## Problem

B1 says a URL slug binds as its typed name (`@PathVariable CompoundName name`) and is checked
with `arguments(...)`. The three clade pages cannot do this, because the clades kernel has no name
type. They take `@PathVariable String slug`:

- `InsectsController.cladeDetail` (`/insects/clades/{slug}`). It calls `Clade.find(slug)` with
  **no argument check at all**, and only the lookup is observed (`knownSlug`, `INFO`).
- `PlantsController.cladeDetail` (`/plants/clades/{slug}`).
- `CladesController.detail` (library) checks `kebabFormat(slug, "slug")`.

`Clade` is a sealed interface of about 30 stateless records. `slug()` is its `@JsonValue`,
`Clade.of(String)` is the counted `@JsonCreator`, and `Clade.find(String)` is the uncounted
lookup, with 15 callers in main.

**CladeName is not needed to arm `TypedPathVariable`.** On main (12d642d7) the recipe
(`com.naturalist.NamedValueEdges`) marks exactly one site: `RegistrationController.submit`'s
`@RequestParam String email`, which is Pat's B1 exception (the challenge is checked first). It
marks no clade slug. Its `TYPED` marker fires only when a handler reads a `String` parameter into
a `NamedValue`, `EntityName` or `EntityId` through `of`, and `Clade.of` / `Clade.find` return the
sealed `Clade`, which is none of those. So arming the recipe (B7) is independent of this memo.
**The case for CladeName rests on B1 alone:** slugs are bound as typed names, and the clade pages
are the one exception B1 names (PL-23). What it buys is that rule without its exception, plus the
option of a stricter recipe later ("no `@PathVariable String` at all").

Two other `String` path variables would still need typing for that stricter recipe:
`InsectsController.guild` (an enum, read with `Enums.named`) and `updateNotes(@PathVariable String
name)`, which should be an `InsectRankName`.

## Constraints

- **Kernel entity names live in their kernel** (memory): `CladeName` goes in `kernels/clades`,
  not in `domains/identifiers`.
- **DAG:** `clades → framework, field-notes`. `EntityName` is in `framework`, so nothing new is
  needed.
- **`NamedValueConversion` is generic.** It converts `String` to any `EntityName` subtype through
  `NamedValues.read`, so **no registration is needed**. PL-23's "register it" step is moot.
- **C1:** `CladeName.of` never throws. It holds what it was given, and `invariants()` declares
  kebab format.
- **J7 / B1:** the handler observes `entityName(slug, "slug")` at `INFO`, then the lookup
  `isPresent(found, "knownSlug")` at `INFO` (M3: split, since a bad slug and an unknown slug give
  the same not-found answer, so they may be one chain).

## Options

### A. `CladeName` plus a `find(CladeName)` overload (recommended)

- `public record CladeName(String value) extends EntityName` in `kernels/clades`. It is about 15
  lines, on the `ConceptName` pattern.
- `static Optional<Clade> find(CladeName name)` delegates to `find(name.value())`. The `String`
  forms stay, because Jackson's `@JsonCreator` and the 15 existing callers keep working.
- An optional `default CladeName name()` on `Clade`, for callers that build links.
- The three handlers take `@PathVariable CladeName slug` and open with
  `arguments(i -> i.entityName(slug, "slug")).observe(Level.INFO)`. This also fixes the missing
  insects check.
- Remove the exception sentence from B1 and close PL-23.

Size: one new type, one overload, three handler signatures and their slice tests. One small diff.

### B. Bind `Clade` itself as the path variable

Write a `Converter<String, Clade>` over `Clade.of`. **Against:** `Clade.of` counts an unknown
slug at `WARN`, but a URL slug is caller input and belongs at `INFO` (B1). Also, a `null`
conversion of a required path variable is an uncounted Spring 400 (the `REQUIRED` problem that
`TypedPathVariable` names). This is worse on both counts.

### C. Leave it as is, and close PL-23 as "won't do"

Keep `String` plus `kebabFormat` and the B1 exception. Only add the missing `kebabFormat` to the
insects handler. **For:** no new type. **Against:** B1 keeps its one exception, and a future
"no `String` path variable" recipe needs an allow-list.

## Recommendation

**Option A**, on B1 grounds alone. It is cheap (one record and one overload), it removes B1's
clade-slug exception, and it fixes the insects handler that checks nothing. If Pat does not want
B1's rule to be exceptionless, option C is a sound answer too, since nothing in the tooling
depends on this. Arming `TypedPathVariable` (B7) can go ahead now either way: its only mark on
main is the `RegistrationController.submit` exception.

## Open questions for Pat

1. Should `Clade.slug()` become `CladeName name()` everywhere, or should the `String` slug stay
   the `@JsonValue` and the 15 callers stay unchanged, as the memo assumes?
2. Should the same diff type `guild` (enum binding) and `updateNotes`'s `name` (`InsectRankName`),
   so that a strict "no `@PathVariable String`" rule is possible? Or should that wait for the
   B7 arming?

## Decisions (Pat, 2026-11-29)

- **Option A:** `CladeName` in `kernels/clades`, `Clade.find(CladeName)`; the three clade handlers
  bind `@PathVariable CladeName slug`. `Clade.slug()` stays the `String` `@JsonValue`; its callers
  are unchanged. B1's clade exception is removed and PL-23 closes.
- **Same change types the other two `@PathVariable String`s:** `updateNotes` binds
  `InsectRankName`; `guild` binds its enum through a converter built on `Enums.named` (null for an
  unknown value, the parameter `required = false`, the handler counts it), since Spring's own enum
  converter refuses with an uncounted 400. Afterwards no `@PathVariable String` remains, and
  `TypedPathVariable` can be tightened to refuse one.
