# Vertebrates domain: birds and reptiles first

**Status:** written 2026-12-29. Pat agreed the domain, facts, slices and animals in conversation, then asked for the work
to go ahead, one pull request per module, before reading this document. Choices marked *Claude's call* were not discussed
with Pat and are open to correction in review.

## Why

A naturalist can record insects, plants and arachnids in the journal, but not the robin or the lizard they just
watched. The first audience is a child exploring, using an adult's account. Pat, 2026-12-29: "we need to add modules for
birds and what about reptiles such as snakes and lizards."

## Goals

1. Birds and reptiles have catalogue pages a child can browse, with a few facts worth learning.
2. They can be chosen as participants in the ecology journal, and an approved photo reaches their page.
3. A photo of a bird or reptile is identified, and new species join the catalogue as people meet them.
4. The pages tell the truth about the tree of life: birds are on the reptile branch, and people usually name them apart.
5. Adding fish, mammals or amphibians later changes no shared rank record.

## Non-goals

- Fish, mammals (humans included) and amphibians. Their sub-domains are planned below and not scaffolded.
- Size, range and lifespan (the EOL pages show them), and birdsong (it needs recordings).
- An invertebrates or arthropods domain; insects and arachnids stay as they are (Pat, 2026-12-29).
- A shared kernel for the rank, storage and photo code the organism domains repeat. A separate effort, after this one.
- The stakeout types and screens, and `apps/naturalist-app`.

## Anti-goals

- A field on a shared rank record that only one group can fill.
- `if bird ... else if reptile ...` spreading through queries, storage and pages.
- A page that lets a child conclude a snake is safe because we recorded nothing.
- Invented sightings, photos or facts in the seed data.

## Constraints

- Root `CLAUDE.md`, `domains/CLAUDE.md`, the [organism blueprint](organism-domain-blueprint.md) and
  [`observability-standards.md`](../observability-standards.md). Arachnids is the closest template, insects the reference.
- The mock and Postgres repositories pass the same contracts. Each slice that changes the schema or deployed data has a
  script in `deploy/migrations/`. Pat runs it; Claude runs none without asking.
- Every seeded taxon is real, and every description and fact is written from a published source and cited.
- The zone stakeout is being built in another session. In ecology, change only what a new participant domain needs.

## Approaches

**How many domains**

| | Approach | Trade-off |
|---|---|---|
| **Picked** | One `vertebrates` domain with sub-domains | One copy of the rank, storage and photo code; needs rules that keep groups from branching the model |
| | Separate `birds` and `reptiles` domains | Counter-intuitive, since birds are reptiles on the tree of life; a second near-copy of an organism domain (85% of arachnids' non-test lines match plants or insects once the domain names are swapped) |
| | One `reptiles` domain with birds in it | True on the tree, surprising to most people, and no room for frogs or mammals |

**How to ship it**

| | Approach | Trade-off |
|---|---|---|
| **Picked** | Three slices: catalogue, journal and sharing, identification | Pages can be corrected before anything depends on them; more than one migration |
| | Stop after the journal | Less work; every new animal must be added by hand |
| | One change | One review and deployment, too large to check well |

## What EOL 3.2 says (checked 2026-12-29)

- Aves (page 695, class) sits under Reptilia (1703, no rank), through Dinosauria (3014672).
- Snakes are Serpentes (46559499), a suborder of order Squamata (1704). Lizards have no node: they are the squamates
  that are not snakes. Turtles are order Testudines (52570439), crocodilians order Crocodylia (1738).
- No order of the birds seeded here has an EOL page id. Their `eolPage` is null, and their pages cite another source.
- Vertebrata is page 2774383, Tetrapoda 46557930. Every order that is under Vertebrata and not under Tetrapoda is a
  fish (93 orders).

## The model

### Three rules, to be written into the domain's `CLAUDE.md`

1. **Shared rank records hold only what every vertebrate has.** The lesson is in arachnids: `huntingStrategy` is required
   on every family though only spiders have one, so a new harvestman family is cut back to its order.
2. **A fact is its own record, attached to any rank.** As `InsectFunctionalRole` is. A page shows a section when the record
   exists; it never asks which group it is on.
3. **The group is decided once and stored on the order.** Every rank below reads it from its order.

Nothing in the repositories, the shared queries or the rank templates branches on the group to decide which facts exist.
It is resolved once per page, with the rank's order, and used at the edges: the birds and reptiles lists, the breadcrumb,
the reptile safety lines, and the class a rank is placed under when it is identified or described (slice 3).

### Ranks (package `com.naturalist.vertebrates`)

`VertebrateOrder`, `VertebrateFamily`, `VertebrateGenus`, `VertebrateSpecies`: `NamedEntity` records shaped like the
arachnid ones (typed upward key, `Description`, common names, `@Nullable EolPageId eolPage`), without `huntingStrategy` and
`sightingNotes`. Names live flat in `domains/identifiers`, with the sealed `VertebrateRankName`.

- `VertebrateOrder` has a required `VertebrateGroup group`: `BIRD` or `REPTILE`. A constant is added when its group opens.
  An order is always wholly inside one group:

  | Order sits under | Group |
  |---|---|
  | Aves | bird |
  | Reptilia, but not Aves | reptile |
  | Mammalia, Lissamphibia, or no part of Tetrapoda | mammal, amphibian, fish: not opened yet |

- `VertebrateOrder` and `VertebrateFamily` have `@Nullable CladeName placedIn`. Bird orders are placed in `aves`, reptile
  orders in `reptilia`, and snake families in `serpentes`. That placement is how the reptiles list separates snakes from
  lizards; it is not a rank and not a group. A squamate family with no placement, or a rank known only to Squamata, is
  listed as "Snakes and lizards, not sorted yet", never as a lizard. *Claude's call.*

### Facts

Each is an `Entity` with a UUIDv7 id and a `VertebrateRankName` subject, at most one of each kind per subject.

| Record | Package | Holds |
|---|---|---|
| `VertebrateDiet` | `vertebrates` | a non-empty set of foods (seeds, nuts, fruit, nectar, insects, worms and other small invertebrates, fish, amphibians, reptiles, birds, eggs, mammals, carrion, plants) |
| `VertebrateActivity` | `vertebrates` | a non-empty set of times: day, dawn and dusk, night |
| `BirdNesting` | `vertebrates.bird` | nest type (cup, cavity, platform, ground scrape, another bird's nest, no nest built) and how chicks hatch (helpless, or soon up and running); at least one |
| `ReptileVenom` | `vertebrates.reptile` | `DANGEROUS`, `MILD` or `NOT_VENOMOUS`, and safety advice, required when dangerous |
| `ReptileBirth` | `vertebrates.reptile` | lays eggs, or bears live young |

- A bird fact may name only a bird rank, and a reptile fact only a reptile rank. A test over the seed data holds every
  fact to it, through the subject's order.
- **Facts are recorded in the seed data, and by a migration for a database already built.** There is no form and no write
  command for them yet, so a species added by a photo has no facts until someone writes them from a source. An admin
  form is a likely next effort, for Pat to decide. *Claude's call.*
- **Inheritance.** A rank without its own record shows the nearest one above it, saying where it came from ("true of all
  pit vipers"). The ancestry is walked once and the facts are read in one batch, as
  insects resolves features.
- **What the venom words mean.** `DANGEROUS`: a published source calls the bite medically significant to people. `MILD`: a
  published source reports venom or toxic saliva and does not call it dangerous to people; the page says so and still
  says not to touch. `NOT_VENOMOUS`: a published source says it has none. When sources disagree, the more cautious one
  is recorded. *Claude's call.*
- **Venom is stricter.** Only `DANGEROUS` is inherited. `MILD` and `NOT_VENOMOUS` count only for the rank they were
  recorded on, since either could play down a dangerous relative. A reptile page with nothing to show says "We don't know yet if this is venomous. Don't touch it."
  Every reptile page, `NOT_VENOMOUS` ones included, tells the reader to watch and not touch.

### Tree of life

Five new clades, each with a four-level description: `vertebrata`, `reptilia`, `dinosauria`, `aves`, `serpentes`, bookmarked on
the EOL pages above. `CladeRegion` gains `VERTEBRATE` (Vertebrata and below), and every console that routes a clade by
region sends it to `/vertebrates/clades/{slug}`. Reptilia's page links to both lists. Aves's page answers "Is a bird a
reptile?": on the tree of life, yes; people usually give birds a group of their own, so the menu does too.

## The pages

| Address | Page |
|---|---|
| `/birds`, `/reptiles` | the two menu entries; reptiles are listed as lizards, snakes, turtles, and any other order |
| `/vertebrates` | both groups, and where they meet on the tree |
| `/vertebrates/orders`, `/families`, `/genera` and `/{name}` under each | rank lists and pages |
| `/vertebrates/{species}`, `/vertebrates/clades/{slug}` | species and clade pages |

```
Birds › Passeriformes › Corvidae › Aphelocoma › californica
Tree of life: … Vertebrata › Reptilia › Dinosauria › Aves
California scrub-jay — Aphelocoma californica
Eats: insects, fruit, nuts          Active: by day
Nest: cup                           Chicks: helpless when they hatch
[description, four levels]          [sources]
```

```
Western rattlesnake — Crotalus oreganus
⚠ VENOMOUS. Stand still, back away slowly, and tell an adult.
Active: ...    Birth: live young    Eats: ...
```

The danger notice comes first on the page and does not rely on colour. Search finds every rank by scientific and common
name and links to its page.

## Starter animals

Chosen from GBIF records since 2015 for a box around the Sacramento Valley and its foothills, and Pat's own additions.
All are in EOL with an order, family and genus. Counts say what people report, not how many animals there are.

**Birds (16):** California scrub-jay (*Aphelocoma californica*), house finch (*Haemorhous mexicanus*), mourning dove
(*Zenaida macroura*), Anna's hummingbird (*Calypte anna*), northern mockingbird (*Mimus polyglottos*), American robin (*Turdus
migratorius*), black phoebe (*Sayornis nigricans*), Nuttall's woodpecker (*Dryobates nuttallii*), acorn woodpecker
(*Melanerpes formicivorus*, Pat), Clark's nutcracker (*Nucifraga columbiana*, Pat; a bird of the surrounding mountains),
great horned owl (*Bubo virginianus*), red-tailed hawk (*Buteo jamaicensis*), turkey vulture (*Cathartes aura*), killdeer
(*Charadrius vociferus*), wild turkey (*Meleagris gallopavo*), mallard (*Anas platyrhynchos*).

**Reptiles (10):** western fence lizard (*Sceloporus occidentalis*), southern alligator lizard (*Elgaria multicarinata*),
western skink (*Plestiodon skiltonianus*), gopher snake (*Pituophis catenifer*), western rattlesnake (*Crotalus oreganus*),
sharp-tailed snake (*Contia tenuis*), California kingsnake (*Lampropeltis californiae*), common garter snake (*Thamnophis
sirtalis*), pond slider (*Trachemys scripta*, introduced here), western pond turtle (*Actinemys marmorata*).

Each comes with its order, family and genus. Every species has a diet and an activity record, every bird a nesting
record, and every reptile a venom and a birth record. A fact with no published source is left out and reported to Pat,
never guessed; for a reptile's venom that means the "we don't know yet" notice. Sources are cited through library's
`CitationAssociation` on the rank (library's in-memory sources resolve only insect and plant subjects today, so they learn
vertebrates too), its note naming the facts it supports. Introduced species are described as such in
their text; there is no field for it. *Claude's call.*

## The slices

### 1. Catalogue

The model, facts, seed data and citations, both repositories, pages, menu, clades, search, seeding and migration. The
skeleton modules under `domains/vertebrates` are filled, and `-repository-rdbms` and `-console` added. The domain gets a
`CLAUDE.md`; the root `CLAUDE.md`, the blueprint table and the READMEs are brought up to date. No photos yet.

### 2. Journal and sharing

These ship together: a journal photo offers "Share on the page" for any organism it shows, and approval fails for a
domain with no `SharedPhotoReceiver`.

- `vertebrates` joins the domains in `EcologyConfiguration` and the mock codec, with fixtures and the journal wording
  and network side that name each domain.
- Vertebrate observations and images on the shared `kernels/observation` types, their storage and galleries, and the
  share and withdraw commands, as arachnids has them. They start empty: no sighting or photo is invented, and tests
  insert clearly test-only ones.
- "Your journal (only you see this)" on every rank page.

### 3. Identification

- `VertebrateIdentificationReceiver` with the anchor **Reptilia**, aliases `Aves`, `Reptilia` and `Sauropsida`. EOL puts birds
  under Reptilia, so one anchor covers exactly the two open groups, and routing needs no change. A photo of a mammal,
  a person included, a frog or a fish finds no receiver, which is the existing "not kept" outcome: nothing is
  catalogued and the staged photo is deleted. When another group opens, the anchor becomes Vertebrata and the receiver
  refuses the groups still closed. *Claude's call.*
- The group of a new order is read from EOL's lineage, or from the model's class when EOL could not place it. Neither
  naming one is a refusal.
- A new squamate family is placed in `serpentes` when EOL's lineage holds it.
- New ranks get the placeholder description and the background description worker, as arachnids has. **No fact is ever
  written from a model's answer**, so a newly met snake carries the "we don't know yet" notice until someone records its
  venom from a source.
- `RankPhotoKeeper`, the admin's Redescribe button and the EOL page backfill, as every domain with a receiver has.
- The "not an insect, arachnid or plant" messages name birds and reptiles too.

**Limit to know about.** A photo of a person is declined only after the model has looked at it, because the model is what
says what the photo shows. It is never catalogued or shared on a public page by this path. Declining sooner is a
question for `/identify` as a whole.

## Later sub-domains

| Sub-domain | Own facts | Notes |
|---|---|---|
| `fish` | fresh, brackish or salt water | every vertebrate order outside Tetrapoda; about 1,400 ray-finned species have no order in EOL and cannot be filed |
| `mammal` | to be decided | *Homo sapiens* gets a species page; photos of people are always declined |
| `amphibian` | life stages, as insects has them | |

A sub-domain is created when it has a fact of its own. A group leaves the domain only if it needs a different process, not
just different facts. Fungi are a separate domain, tracked in the work tracker.

## Checks that matter most

1. A snake with no venom record, or with `MILD` or `NOT_VENOMOUS` only on a rank above it, shows the "we don't know yet" notice.
2. A rattlesnake species with no record of its own shows the danger notice from its genus or family.
3. A bird page shows no reptile section or notice, and a reptile page no nesting section.
4. A bird fact on a reptile rank in the seed data fails the build, and the reverse.
5. A bird order without an EOL page renders with its other source and no broken link.
6. Every rank name that search returns opens a page.
7. In slice 2, a shared bird photo can be approved, and appears on that bird's page.
8. In slice 3, a robin and a lizard reach vertebrates; a dog, a frog and a person do not.

## Left to the builder

Class names below the ones given, table layout, test layout, how the lists are drawn, exact advice wording (within the
venom rules) and the order of tasks inside a slice.
