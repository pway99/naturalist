# Arachnids domain — move the spiders out of insects

**Status:** design, written 2026-12-06 while Pat was away; Pat approved the shape in
conversation (option A, the UI shape below) and reviews the whole thing as one PR.

## Why

Spiders are not insects. Arthropoda splits into class Insecta (six legs, three body
sections, antennae, usually wings) and class Arachnida (eight legs, two body sections, no
antennae, never wings); order Araneae sits under Arachnida. Today the insects domain holds
a spider lineage, so `/insects/orders/araneae` presents a spider as an insect.

It got there on 2026-07-14 (`e2145f85 adding green crab spider`): vision identification
exists only in insects (`InsectIdentificationCommand`), so a photo of a spider had nowhere
else to land. The arachnids module was planned for exactly these organisms but is a sketch:
one flat `ArachnidSpecies` record, a `HuntingStrategy` enum, and three family-level seed
entries in `arachnids.json` that nothing reads.

## Goals

1. Nothing spider-shaped remains in insects: data, schema rows, photo.
2. Arachnids is a real organism domain on the blueprint
   ([`organism-domain-blueprint.md`](organism-domain-blueprint.md)): one record per rank,
   typed upward FKs, a sealed rank name, observations and photos on the shared
   `kernels/observation` kernels, in-memory and Postgres repositories.
3. **The crab spider stays visible.** Its pages, photo and observation are reachable in the
   hosted app at `/arachnids/...`, so the app never loses a page it shows today.
4. **The UI shows that a spider is not an insect** (Pat, 2026-12-06):
   - its own "Arachnids" entry in the top nav beside Plants and Insects;
   - the clade trail runs Eukaryota → Animalia → Arthropoda → **Arachnida** → Araneae, not
     through Insecta, and the Arachnida intro panel states the body-plan contrast (eight
     legs, two body sections, no antennae, no wings);
   - **hunting strategy** (ambush, active pursuit, web builder, burrow ambush) where insects
     show a functional guild;
   - **no life-stages plate**: spiders do not metamorphose (spiderlings molt into adults),
     so the egg/larva/pupa/adult plate has no counterpart;
   - everything else as insects: four-level description, photo gallery, child cards.

## Non-goals

- **Vision identification for arachnids.** Pat sequenced it after this refactor. Until then
  `InsectIdentificationCommand` can still file a new spider photo under insects; the
  vision phase owns routing ("insect or spider?"). Noted, not fixed here.
- Photo upload, re-identify, collections ("collected" marks), citations, features and the
  feature search for arachnids. The crab spider carries none of these today (checked:
  no citation, feature assignment, functional role or collection entry references it).
- Order Odonata's missing `placedIn` — a real insect, a separate gap.
- Generalising insects/plants/arachnids into shared rank kernels (blueprint: align first,
  abstract second).

## Anti-goals

- Bending insects to accommodate spiders (e.g. an "arthropods" insects domain).
- Deleting the crab spider's photo or observation to make the move simpler.
- A schema change the deployed database cannot reach: db-init refuses to start on drift,
  so the PR must carry the exact manual change for the hosted database.

## Approaches considered

| | Approach | Trade-off |
|---|---|---|
| **A (picked)** | Full arachnids domain on the plants/insects structure, built in slices, pages included | Largest; the hosted app never loses the crab spider |
| B | Move the data into arachnids in memory only; pages and Postgres later with vision | Smaller; the crab spider vanishes from the hosted app until vision ships |
| C | Widen insects into an arthropod domain | Fast; contradicts the planned arachnids module and the blueprint |

Pat picked A.

## Design

### Data that moves

| From insects | To arachnids | Notes |
|---|---|---|
| order `araneae` (placeholder description, `placedIn` null) | `ArachnidOrder araneae`, `placedIn: arachnida` | description authored properly (four levels) — the placeholder was vision filler |
| family `thomisidae` (placeholder) | `ArachnidFamily thomisidae`, `AMBUSH` | takes the sketch's `crab-spider` description, sighting notes and common name "crab spiders" |
| genus `misumessus` (placeholder) | `ArachnidGenus misumessus` | description authored |
| species `misumessus-oblongus` | `ArachnidSpecies misumessus-oblongus` | description as is |
| observation `019f5f92-64d7-797a-832f-bf56b8556939` | arachnid observation, same id, same identification | |
| image `019f5f92-64d7-797a-8330-562960aafb5c` + `019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg` | arachnid image, same ids, photo file moves to `arachnids/images/` | |

The sketch's other two family-level entries become families: `lycosidae` (wolf spiders,
`ACTIVE_PURSUIT`) and `araneidae` (orb weavers, `WEB_BUILDER`), with their existing
descriptions and sighting notes. `arachnids.json` and the flat `ArachnidSpecies` /
`ArachnidName` sketch are replaced. Ids are kept, so the move is traceable.

The two test comments that mention the 2026-12-03 araneae incident
(`InsectViewFactoryTest`, `MetricsControllerWebMvcTest`) are history, not data; they stay.

### Model (`arachnids-api`, names in `domains/identifiers/.../arachnids/`, flat)

- `ArachnidOrderName`, `ArachnidFamilyName`, `ArachnidGenusName`, `ArachnidSpeciesName`,
  sealed `ArachnidRankName` over them (blueprint A3/A4); `ArachnidObservationId`,
  `ArachnidImageId` (UUIDv7).
- `ArachnidOrder`, `ArachnidFamily`, `ArachnidGenus`, `ArachnidSpecies` — `NamedEntity`
  records with typed upward FKs (A1/A2), `Description`, common names and `placedIn` where
  insects has them.
- **Hunting strategy lives on `ArachnidFamily`** (required), with an optional override on
  `ArachnidSpecies`. In spiders it is a family-level trait (crab spiders ambush, wolf spiders
  pursue, orb weavers build webs), and every sketch entry already records it at family
  level. A species or genus page shows the nearest one. *Claude's call.*
- `sightingNotes` (nullable) on family and species — the sketch's notes are family-level
  field notes with month-level dates, too coarse to become observations without inventing
  a day. *Claude's call.*
- Observations and photos: `OrganismObservation<ArachnidObservationId, ArachnidRankName>` and
  `OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>`, the same way
  plants uses them.
- `ArachnidsDomain` (`DomainId`), query/repository namespaces following plants.

### Clades

New `Arachnida` clade in `kernels/clades` (parent `Arthropoda`, four-level description
carrying the body-plan contrast), registered with `LinealRank.CLASS` in library's
`CladeRanks`. Araneae is placed in Arachnida. No `Araneae` clade: the order is the
taxon, as with Coleoptera.

### Persistence

- `arachnids-repository-test`: JSON + `TestEntitySource`s with every intra-domain FK
  declared (memory: mock/rdbms FK parity), mocks, behaviour contracts.
- `arachnids-repository-rdbms`: `schema/arachnids.sql` (tables `arachnid_order`,
  `arachnid_family`, `arachnid_genus`, `arachnid_species` with common-name side tables,
  `arachnid_observation`, `arachnid_observation_candidate`, `arachnid_image`), MyBatis
  mappers and DBOs, `*IT`s against the standing Postgres.
- Seeding: `ArachnidsSeeding` in `apps/test-db-seeder`, wired into `TestDbSeeder` and
  `DeploymentDbInitializer` (`SCHEMAS` gains `arachnids`).

### Console (`arachnids-console`)

Routes, mirroring plants' and insects' rank pages:
`/arachnids` (list), `/arachnids/orders[/{name}]`, `/arachnids/families[/{name}]`,
`/arachnids/genera[/{name}]`, `/arachnids/{species}`, `/arachnids/images/{file}` and
`/images/tile/{file}`. Breadcrumb + clade trail + ancestor intro panels, description,
hunting strategy, sighting notes, photo gallery, child cards. Wired into
`management-console` (dependency, packaged-jar `gather-templates` line, mock-data profile)
and the layout nav.

```
Arachnids › Araneae › Thomisidae › Misumessus › oblongus
Green crab spider — Misumessus oblongus
Hunting strategy: Ambush — waits on flowers for visiting pollinators
[photo gallery]   [description]
```

### Catalog search

The crab spider is findable today: `insect_catalog_token` (insects.sql) yields every rank's
slug, scientific name and common names to the fan-in view in
`apps/test-db-seeder/.../schema/catalog.sql`. Arachnids contributes the same token view
(`arachnid_catalog_token`), joins the fan-in, and supplies the in-memory catalog
contribution and console linker (`domain-catalog` skill), so search keeps finding it and
now links to `/arachnids/...`.

### Hosted database

The project has no migration tool and db-init refuses on drift. The PR carries a manual
script, run once against the hosted database before the new app starts, in one
transaction: create the arachnids tables (the DDL from `arachnids.sql`), copy the moved
rows across, delete them from the insect tables (children first), rebuild the catalog
fan-in view, then move the photo files in the images volume. Documented in
`docs/runbooks/local-stack.md`. Pat runs it; Claude does not touch the deployment.

**The hosted database may hold more spiders than the seed** (vision identifications have
been accepted since July, and each can create ranks, observations, photos, candidates,
feature assignments and citations). So the script does not use a fixed list of ids. It
selects the whole `araneae` subtree by query (the order, every family under it, every
genus and species below those, every observation and image whose subject is any of them),
moves all of it, and prints what it moved. It **aborts the transaction** if anything it
cannot move references the subtree: feature assignments, functional roles, citations,
life stages or collection entries — arachnids does not model those yet, and deleting them
would lose data. A companion shell step lists the image `resource_name`s it moved and
moves each photo and its tile from `insects/` to `arachnids/`. *Claude's call; raised by
the builder check.*

### Old URLs

`/insects/orders/araneae`, the family, genus and species pages, and the old
`/insects/images/...` photo URLs return the insects 404 after the move; no redirects. The
site is young and these pages are not linked from outside, and a redirect would need
insects to hold a hard-coded list of names it no longer owns. *Claude's call; Pat may
overrule in review.*

## Left to the builder

Exact class names below the namespaces, DBO shapes, test layout, and slice boundaries —
follow plants where plants and insects agree, insects where they differ.
