# Observing an observable by the rules a process needs

Status: approved by Pat, 2026-12-20. Built: the framework change, the wording in the standards, and the findings of
`argument_observations.py`, where `UNDECLARED_RULE` covers the picks in state checks too. Left: `VALUE_PARTLY_CHECKED`
in `state_observations.py`, and the methods to convert.

## Why

An `Observable` has one set of rules, `invariants()`, and an argument is checked with its own kind's constraint, which
runs all of them. Some processes need only part of the object. Checking everything refuses work that could have been
done: with `namedEntity(species, "species")`, a species with a bad description gets no life-stage sequence, though
`InsectLifeStages.stagesOf` reads only `placedIn`. Checking `notNull` and one part by hand does not say which of the
object's rules the process relies on, and repeats them at each place.

Pat's rulings, 2026-12-20:

- A process that needs only a subset of an observable's constraints observes it by that subset.
- This follows from "the consumer decides" (rule 26): only the consumer knows what its process requires, and a partial
  entity may be enough for it.
- The framework supports observing an observable for a subset of its constraints.
- The subset is named with method references, not strings, so that it survives refactoring.

## Goals and limits

- The type declares its rules once, in `invariants()`, and knows nothing of its consumers.
- The consumer picks from those rules where it makes the check. It never restates one.
- A pick that matches no rule is never silently valid.
- Not a way to dodge a rule: the script reports a method that reads more than it picked.
- No change to what a full check does, nor to the name of any metric it records.

## Approaches

1. **Pass the method only the part it needs.** Needs no framework change and stays allowed. It does not serve a method
   that needs several parts or a rule that spans them, and it moves reading the object to every caller.
2. **A named rule set on the type**, as `Sighting.invariantsAwaitingIdentified()`. Rejected: the type would have to know
   what its consumers need.
3. **A narrower interface.** Rejected: an object has one `invariants()`, so it would still run every rule.
4. **The consumer picks rules by string.** Rejected by Pat: strings do not follow a refactoring.
5. **The consumer picks rules by method reference.** Chosen.

## The check

```java
// CladeForest.anchorOf
i.namedEntity(info, "info", only(CladeInfo::placement))

// CladeEntityCollections: the placement checks compare names too
i.namedEntity(info, "info", only(CladeInfo::name, CladeInfo::placement))

// InsectLifeStages.stagesOf
i.namedEntity(species, "species", only(InsectSpeciesInfo::placedIn))

// a sighting still to gain its identified participant
s.namedEntity(awaiting, "awaiting", except(Sighting::participantsNotEmpty))
```

- `only(...)` runs the rules picked. `except(...)` runs all but those picked, so a rule added to the type later is
  checked by default. Use `except` for an object that is whole but for something known.
- A null object fails under its own name, as now (`info`). The `...OrNull` forms pass null, as now.
- A rule keeps the name a full check gives it: `CladeForest.anchorOf.info.placement`. The meter needs no new tag.
- A rule that was not picked is neither checked nor counted there.
- A picked part is judged by the type's own rule for it. Where that rule allows null and the process does not, the
  method also checks that the part is there (rule 11).

## Framework change

All in `com.naturalist.observability`.

**`Rule<T>`**: a serializable functional interface, `Object of(T observable)`. A method reference passed as one can be
asked for the name of its method, through `SerializedLambda`. Tried on Java 25: it works for record accessors,
inherited and private methods and a reference passed on as a parameter. A lambda (`x -> x.placement()`) and an
anonymous class have no usable name. A reference to another type's method does not compile. Reading the name once per call
site and caching it costs about 35 ns a check.

**`Rules<T>`**: a pick, made by the static `only(first, more...)` and `except(first, more...)`. The first is a parameter
of its own, so an empty pick does not compile.

**`Constraints`**: an overload taking `Rules<T>` as the last argument for `namedEntity`, `valueObject`, `readModel`,
`aggregate`, `observable` and their `...OrNull` forms. The constraint runs the value's `invariants()` as today, then keeps
the rules picked. `validArguments` and `validState` need no change: they take the same constraints.

**Matching.** A pick matches the rules in `invariants()` whose name is the method's, or starts with it and a dot, with
everything nested below them. `placement` matches both a rule on the part and any further rule of that name (a
`maxLength` beside a `notBlank`). It does not match a rule that merely involves the part, such as
`nameIsSlugOfFamily`; a process that relies on one picks it too.

**What can be picked.** A method reference reaches only what the consumer can call. For a part that is no limit: the
observables picked from are records, so every part has a public accessor, and a method picks what it already reads. It
matters for a rule that spans parts, which is picked by the method that computes it, already the convention for a
condition's name (`kernels/CLAUDE.md`, *Predicate constraints*). Such a method may be private
(`Sighting.participantsDistinct()`) or missing (`participantsNotEmpty` is written inside `invariants()`). A type
opens one only when a consumer needs to pick or leave out its rule, and no wider than that consumer needs:
package-private by preference, `public` only for a consumer in another package (Pat, 2026-12-20). Package-private is
enough for a core whose package is its api's, as ecology's is, though they are separate modules.
Roughly 70 of 1,080 rules in the api modules are named for neither a part nor a method.

**A pick that matches nothing.** The check fails, with a constraint `UndeclaredRuleConstraint` named for the pick
(`info.position`). It does not throw by itself, so the method's own ending still decides. One case cannot be judged at
runtime: `invariants()` adds some rules only when a condition holds (`whenNotNull`, `when`), and 54 of 417 do. So
`Constraints` remembers that it skipped such a block, and an unmatched pick then passes; the script covers it. A lambda has
no usable name and always fails.

**Renaming.** When a record's part is renamed, the IDE renames the consumers' references and leaves the string in
`invariants()` behind. The pick then matches nothing, so the script and the first test that runs the check both say so.

## Standards

Rule 5 gains, after its first paragraph:

> A method that needs only some of the object's rules picks them, with the same constraint:
> `namedEntity(info, "info", only(CladeInfo::placement))`. Only the consumer knows what its process needs (rule 26), and
> an object that is wrong elsewhere may still serve it. `except(...)` is for an object that is whole but for something
> known. The rules are the type's own, named by method reference; a method does not write out a part's rules by hand.
> It picks every part it reads, and every rule that spans parts which it relies on. A part the type allows to be null,
> and the method does not, is also checked for being there.
>
> Script: `UNDECLARED_RULE`, `READS_UNPICKED_PART`, `PARTS_CHECKED_BY_HAND`.

Rule 7 gains:

> A method that filters the elements checks the object that holds them for what it needs besides them, and the
> collection itself with `notNull`: picking the collection's rule would refuse all its elements for one bad one.

Rule 9 gains:

> A value handed whole to a command or a repository is checked whole: `only(...)` and `except(...)` do not cover it.
> They do cover a part they picked, read from the value and passed on its own.
>
> Script: `VALUE_PARTLY_CHECKED`.

`kernels/CLAUDE.md`, *Observability Framework*, gets a short paragraph on `only` and `except`. The decisions file gets
Pat's rulings above.

## Script

`kaname.py` learns to read the picks of a check, from the method references in its syntax tree.

| Finding | Where | Says |
|---|---|---|
| `UNDECLARED_RULE` | `argument_observations.py`, `state_observations.py` | a pick names no rule of the type's `invariants()`, conditional ones included, or is a lambda |
| `READS_UNPICKED_PART` | `argument_observations.py` | the method reads a part of the argument its picks leave out |
| `PARTS_CHECKED_BY_HAND` | `argument_observations.py` | `notNull(x)` with checks of `x.part()` beside it, where `x` is of a framework kind |
| `VALUE_PARTLY_CHECKED` | `state_observations.py` | a value checked by a pick is passed whole to a command or a repository |

- A constraint with a pick satisfies `CONSTRAINT_TOO_WEAK`, since it is the kind's own.
- `invariant_definitions.py` already collects what a type's `invariants()` contain, helpers included; `UNDECLARED_RULE`
  uses that.
- A call of the argument's own method (`photo.keepsShareSubject(...)`) counts as reading the parts that method reads.
- Passing the whole argument to another method is no finding. That method checks its own arguments (rule 1). When it
  is private, its reads count as the caller's.
- `PARTS_CHECKED_BY_HAND` replaces the `CONSTRAINT_TOO_WEAK` finding on the same argument, so one fault is one finding.
  It passes the collections rule 7 describes.

## Methods to convert

From the committed code and the uncommitted edits on `claude/argument-observations-0c07e5`.

| Method | Pick |
|---|---|
| `CladeForest#anchorOf` | `only(CladeInfo::placement)` |
| `CladeEntityCollections.InfoCollection#checked`, for three methods | `only(CladeInfo::name, CladeInfo::placement)` |
| `CladeEntityCollections.InfoCollection#others`, its filter | the same; see below |
| `Clade#citing` | `only(CladeInfo::name)`; the clade's own `invariants()` judge the rest |
| `InsectLifeStages#stagesOf`, four overloads | `only(...::placedIn)`; the parent ranks of the fourth with `namedEntityOrNull` |
| `EcologyEntries#participantSubjects` | `only(Sighting::participants)`, taking the sighting again |
| `EcologySightingCommandImpl`, the four uses of `invariantsAwaitingIdentified()` | `except(Sighting::participantsNotEmpty)` |
| `InsectJournalSection`, `PlantJournalSection`, `ArachnidJournalSection` | `photosOf`, `href`: `only(Sighting::id)`; `day`: `only(Sighting::observedOn)`; `photoHref`, `tileHref`: `only(SightingPhoto::photo)`; `shareAction`: `only(SightingPhoto::id)`; `canShare`, `shareStatus`: `only(SightingPhoto::share)` |
| `JournalIdentifyWords#settledLine` | `only(target, answer, failure)`, beside its own `settled` condition |
| `EcologyStakeoutFactory#assemble`, its filter of finds | `only(StakeoutFind::stakeoutId)` |
| `DepictionRenderer#renderSvg`, `#renderMolfile` | `only(CompoundDepiction::id, CompoundDepiction::smiles)` |
| `ZoneOverlay#checkArguments`, `seen` | `only(ZoneSightings::participants, ZoneSightings::pairs)` |
| `GraphView#of`, `neighbourhood` | `only(Neighbourhood::focus)`, with `notNull` on its two lists |

Notes on these:

- **`Sighting`** gains a package-private `participantsNotEmpty()`, which `EcologySightingCommandImpl` can reach from the
  same package. Its rule becomes `isTrue(participantsNotEmpty(), "participantsNotEmpty")`, and
  `invariantsAwaitingIdentified()` goes, with its mention in `domains/ecology/CLAUDE.md`. Two things change in the metrics: that rule's constraint reads `IsTrueConstraint`, and the
  other rules are counted under the sighting (`recordIdentified.awaiting.interactionEndsAreParticipants`).
  `EcologyIdentifiedSightingTest` line 162 asserts the old name and is updated to the new one.
- **`InfoCollection#others`** leaves out a stored clade that fails any rule, so one with a bad description is not
  compared, and a new clade could share its EOL node. With the pick it is compared.

Not converted:

- **`InsectsController#entryRankRefused`** needs the rank to be there, and `Insect` allows it to be null. It asks for more
  than the type does, so its `readModel(insect, rank, label)` stays.
- **`ZoneOverlay#usable`, `ZoneNetwork#of`** and the controllers that filter the same lists: they need the lists and
  judge each element. That is rule 7.
- **`ZoneOverlay#checkArguments`, `view`** and **`InsectCladeAnchors#resolve`, `entry`**: `GraphView` and `LineageEntry`
  declare no `invariants()`, so there is nothing to pick from. That is rule 18.
- **`CladeFactory#assemble`, `EolTraitRecordQueryImpl#attributions`** take a collection, not an object of which they need a
  part.
- **A `Dbo.from(entity)`** reads the whole entity and checks it whole.

## Order of work

1. Framework: `Rule`, `Rules`, the overloads and `UndeclaredRuleConstraint`, with tests for a pick, an `except`, a nested
   rule, a null object, an undeclared pick, a skipped condition and a lambda.
2. Standards, decisions and `kernels/CLAUDE.md`.
3. Script: the four findings. They confirm or extend the list above, which was made by reading.
4. The conversions, a domain at a time, with a test for each behaviour that changes: a species with a bad description
   keeps its stage order, and a stored clade with a bad description still blocks a second bookmark on its node.

Step 1 changes a kernel, so it needs a clean install and a full verify. The identification redesign
(`2026-12-19-identification-process-design.md`) names `EcologySightingCommandImpl`, so that conversion is agreed with the
session that does the redesign before it starts.

## Calls made in this design, approved with it

- The names `Rule`, `Rules`, `only` and `except`, and the four finding names.
- An unmatched pick fails the check instead of throwing by itself.
- `participantSubjects` takes the sighting again rather than its participants.
- Passing a method only the part it needs stays allowed.
