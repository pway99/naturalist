# Garden Domain

**Garden is the domain of cultivation intent.** It answers: what is being grown, where,
when, and what does it require. Every type here should be justifiable as an answer to one
of those four questions.

The distinguishing feature is *intent*. A plant growing in the meadow is an observation.
The same species planted deliberately in a bed is a crop. The plant is identical; the
intent is not, and the intent is what garden models.

Design source: [`docs/garden-domain-bootstrap.md`](../../docs/garden-domain-bootstrap.md).

## Domain Vocabulary

**CropTypeName** — an identifier with no entity behind it. The agronomic category (`tomato`,
`lettuce`) that soil's `LabAnalysisInfo.cropType` records an analysis as interpreted for.

*There is deliberately no `CropType` entity.* Soil references the name and could never
reference the entity — peers cannot import each other — and nothing inside garden refers to
a crop type at all, since a planting names a plant. A catalog returns when `CropProfile`
needs something to key `(source, cropType, revision)` against, shaped by what it actually
requires. Dropped 2026-08-15 after it sat with a full port stack and no reader.

*The inclusion test, for when it returns:* would a laboratory or extension service publish a
requirement table for it? Tomato yes; Amish Paste no; *Solanum lycopersicum* not usually.
FGL's reports are headed "TOMATO SOIL ANALYSIS" with one panel covering every variety in the
bed, which is exactly the granularity the name points at.

**Planting** — `Entity<PlantingId>`. What went into the ground, where, and for how long —
the finest grain garden records. Carries two optional soft references into plants, on two
independent axes: `plantName` is a `PlantRankName`, the Linnaean identification at whatever
rank the gardener can support — family, genus or species — so a tray of unlabelled salvia
starts is a genus-rank planting rather than a missing one; `cultivarName` is the orthogonal
horticultural selection (breeding status, fruit type, seed-saving policy). At least one must
be present — a planting naming neither records only that something was put somewhere.
`removedDate` null means still growing. The spatial nullability mirrors `SoilProfileInfo`.

*Why two components and not one union.* A cultivar is not a rank; it is a selection within
a species, the same way a clade placement classifies alongside rank rather than extending
it. Keeping the axes apart also lets a planting state both at once, which a union could not.
`plantName` was typed `PlantName` (now `PlantSpeciesName`) until 2026-08-15, which restricted every planting to
species-level identification. See section D of
[`docs/plans/organism-domain-blueprint.md`](../../docs/plans/organism-domain-blueprint.md).

*JSON.* Because `PlantRankName` is a sealed interface, `planting.json` carries a
`plantRank` discriminator (`FAMILY` / `GENUS` / `SPECIES`) beside `plantName`. The
`@JsonTypeInfo` declaring it sits on the component, never on the interface, so leaf names
still serialize as plain slugs everywhere else.

**PlantedZone** — `ReadModel`. A bed and what is growing in it, at either grain: a whole
zone, or one sub-zone. Composed on read by `PlantedZoneFactory`; never stored. Keyed by
place because that is how a gardener holds it — the back yard is one bed with tomatoes and
an eggplant in it, not a tomato record plus an eggplant record — and because beds are what
get amended, irrigated and sampled. The sub-zone grain exists because the front garden is
five boxes in a single zone, where reading the zone whole would lump all five.

*Named for what it records, not what it intends.* It was `GardenPlan` until 2026-08-15;
"plan" reads as future tense, and every planting in it has a date on which it actually went
into the ground. A future-tense name would have invited intent to be modelled here. The
console is free to label it whatever reads best.

**Crop** — *not modelled.* "The 2026 backyard tomato crop" is a season's growing, derivable
from the plantings in that bed over that period. It would be a grouping with nothing to
carry until harvest and yield exist. Decided 2026-08-14.

**Cultivar** — *owned by plants, not garden.* `plants.cultivar.Cultivar` already carries the
Garden varieties with their breeding status, fruit type and seed-saving policy. Garden
references `CultivarName` on a planting and models no cultivar of its own.

**CropProfile** — *not built.* Requirements keyed by `(source, crop, revision)`, because
different sources publish different tables and labs revise them silently. Second slice; it
needs decisions the fall 2026 soil data will inform.

## What garden is not

- **Not zone.** `zone-api` owns *where*. Garden references `ZoneId` / `SubZoneName` as
  soft references and owns no geometry, containment, or spatial hierarchy.
- **Not plants.** `plants-api` owns what *Solanum lycopersicum* is. Garden owns `tomato`, a
  cultivated category. Many-to-many, and the link is an optional soft name — a crop is not
  a taxon and this module does not use the `taxonomy` kernel.
- **Not soil.** No measurements, no lab values, no CEC. Garden supplies the requirement
  side and never stores an observed value.
- **Not the owner of soil-management events.** `AmendmentEvent`, `IrrigationEvent`,
  `TillageEvent` change soil state and stay in `soil.event`. Garden owns the crop
  lifecycle.
- **Not where assessment happens.** Applying a crop's requirements over a soil profile's
  measurements produces a status. Garden and soil are peers and neither may depend on the
  other, so that computation belongs to a module above both.

## Planting ↔ soil analysis: correlation, not a foreign key

A `Planting` carries **no `SoilProfileName`**. The link between a planting and a
crop-scoped `LabAnalysisInfo` is inferred from `zone` plus the date window — a bed
holds many plantings over time against one soil profile, and a second spatial key could
disagree with `zone`. Decided 2026-08-14; revisit only if a consumer needs the join to
be exact rather than inferred.

## Cross-domain references — typed identifiers only

`garden-api` imports no other domain's api. Every edge is a soft reference through
`domains/identifiers`.

| Reference | Direction | Type |
|---|---|---|
| `ZoneId` | garden → zone | `EntityId` (ADR-022, Amendment 1) |
| `SubZoneName` | garden → zone | `EntityName` |
| `PlantRankName` | garden → plants | sealed over `PlantFamilyName` / `PlantGenusName` / `PlantSpeciesName` |
| `CultivarName` | garden → plants | `EntityName` |
| `CropTypeName` | soil → garden (reverse) | `EntityName` |

`CropTypeName` and `PlantingId` live in `com.naturalist.garden` under `domains/identifiers`.
`CropTypeName` moved there from `com.naturalist.soil.CropName` on 2026-08-14 — soil was
simply built first, and the rename records that a soil analysis is interpreted for a crop
*type*, never for a variety or for one season's crop.

## Conventions

Inherited from soil unless stated otherwise: the `*Info` / bare-noun split, ADR-020's N=1
collapse (top-level package-private repository, top-level public query, no namespace
wrappers), `for*` on queries and `getBy*` on repositories, and a package-private concrete
aggregate factory in `garden-core` that is never declared in the api module.

Identity types are named for the concept, not the record — `CropType` is keyed by
`CropTypeName`, not `CropTypeInfoName`.

Read-only, like soil: no command surface.

## Why a planting names a plant and not a crop type

A crop type is a submission decision; a plant is what is in the soil. Recording the type on
a planting would have meant one of two wrong things: either kale and broccoli in adjacent
beds are indistinguishable records, or the planting asserts an intent that only exists at
the moment you fill in a lab form.

Naming the plant instead makes every detail the plants catalog holds reachable from a
planting — taxonomy, roles, life form, native bioregions, description — and naming the
cultivar alongside it reaches the variety's own peculiarities. Between them a planting can
say exactly what is growing. Decided 2026-08-15.

## Crop type vs plant type

Plants already classifies plants on two axes — `PlantRole` (`FOOD_CROP`, `COVER_CROP`,
`NITROGEN_FIXER`, `ORNAMENTAL`, …) and `PlantLifeForm` (`ANNUAL`, `PERENNIAL`, `VINE`, …).
Those are botanical and ecological facts, true wherever the plant grows. A crop type is
agronomic: the unit requirements are published for.

Neither collapses into the other. *Brassica oleracea* is one species and five crop types —
kale, cabbage, broccoli, kohlrabi, brussels sprouts — with different spacing, different
nitrogen demand and different lab panels. "Squash" is one crop type across three *Cucurbita*
species. One `PlantSpeciesName` ↔ many `CropTypeName`s, in both directions.

## Fixture data — the real 2026 beds

Nine plantings, cross-checked against the cultivars the plants catalog carries and the zones
soil samples (garden's only catalog — there is no crop-type catalog): four tomato varieties (Amish Paste, Nick's Italian Pear, San Marzano F2,
Sungold), two basils, parsley, an eggplant and a radish sowing. The tomatoes came out on
2026-08-10; the herbs and eggplant are still in.

Three properties the fixtures exist to exercise:

- **A sub-zone holds more than one species.** The back yard south row carries Amish Paste
  tomatoes *and* the Black Beauty eggplant. A row is where plantings are; it claims nothing
  about what is in it.
- **A planting can name a plant with no variety.** The radish was sown broadcast from a
  mixed packet — the species is known and the cultivar never was, which is the common case
  the nullability exists for.
- **`lettuce` is a crop type with no planting.** The garden soil-tests for it before it goes
  in — the August 2026 FGL panel is a lettuce panel for a crop still to be planted. Which is
  why an analysis *records* the crop type it was interpreted for rather than deriving it
  from what is growing.
