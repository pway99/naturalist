# Clades as bookmarks on EOL's tree: design

**Status:** Pat gave the go-ahead on 2026-12-08. Part 2a (the domain modules) is built on branch `feature/clades-domain`, awaiting review; Part 1 and Part 2b are not started.
**Supersedes:** `docs/plans/clades-kernel.md` (the sealed-records kernel) once Part 2 lands.
**Depends on:** the parallel effort "Model and import EOL's taxonomy (Dynamic Hierarchy 3.2)"
under `external-authorities/eol` (Part 2 only).

## Why

The naturalist is a learning tool for students of natural history and science. Today the tree of
life is `kernels/clades`: a `sealed interface Clade` with 32 hand-written records, each holding a
four-level Durrell `Description` and its parent as `new X()`. Clades are too many and change too
often to be Java classes, and the tree they spell out is a hand-made copy of a tree that already
exists: EOL's Dynamic Hierarchy (about 2.4M accepted taxa, each with parent, rank and page id).

Pat's ruling (2026-12-08): **EOL is the foundation and the source of truth for the tree's shape. We
do not replicate it.** What we add is what is useful to a student: our clades are *bookmarks* on
EOL's tree, each carrying what a student learns there (descriptions, traits, the organisms the
student has met). The model is a structural, dimensional overlay that lets a student navigate the
world they have discovered, as it relates to EOL. EOL lands first.

## What we found

A name match of our clades against EOL DH 3.2 (`temp/eol-dh/3.2/taxon.tsv`):

| Our clade | In EOL |
|---|---|
| Anthophila, Apoidea, Insecta, Arthropoda, Hemiptera, Blattodea, Lepidoptera, Papilionidae, Papilionoidea, Eukaryota, Angiosperms, Eudicots, Magnoliids, Monocots, Superrosids, Rosids, Superasterids, Asterids, Arachnida | same name |
| Holometabola | **Endopterygota** (3016961) |
| Animalia | **Metazoa** (1); EOL holds "Animalia" only as a synonym |
| Plantae | **Archaeplastida** (42430800); "Plantae" only as a synonym |
| Fabids, Malvids, Lamiids, Campanulids, Commelinids | **absent**: EOL runs Rosids → Fabales and Asterids → Lamiales directly |
| Drosophilinae, Sophophora | **absent**: EOL runs Drosophilidae → *Drosophila* → species |
| Troidini | **absent**: Papilionidae → *Battus* |
| Termitoidae | **absent**: Blattodea → Blattoidea → Rhinotermitidae |

The absent ones are real, published groups (APG IV for the plant clades; a subfamily, subgenus,
tribe and epifamily for the insects), not inventions. EOL's tree is coarser there. Pat's ruling: a
clade that sits between two rungs of EOL's ladder is **a learning opportunity to flag**, and it
**must carry a reference**.

The descriptions themselves (specific claims such as "Sann et al. 2018", "~100 Ma") have never been
checked against sources. That is a separate fact-checking follow-up, not this effort.

Two hand-written structures hide beside the sealed records and go away with them:

- `InsectCladeAnchors.OVERRIDE` (insects-console): catalog slug → clade slug (`apis → anthophila`,
  `battus → troidini`, `drosophila-melanogaster → sophophora`, …) plus slug-equality (`papilionidae`
  the family is also `papilionidae` the clade). This is `placedIn` data held in a controller.
- `CladeRanks` (library-core): clade slug → `LinealRank`. In Part 2 the rank comes from EOL.

## Goals

- A clade is data, not a class: adding one is a data change, never a kernel change.
- EOL owns the tree's shape. Our clades are bookmarks on EOL nodes, or between-rungs clades placed by
  their EOL boundaries; neither copies EOL's parent links.
- Every clade is accountable to a source: an EOL page id, or a reference.
- The student sees between-rungs clades flagged, with the reference, on the trail and the clade page.
- No domain api depends on the clades model (DAG rule 1 stays honest).

## Non-goals

- Modelling or importing EOL data (the EOL effort owns it).
- Identification creating clades. Pat's ruling: identification links a species to EOL; a clade is
  created on purpose, because it has something to teach. (By us now, by users later; user-created
  clades are not designed here.)
- A properly designed Tree of Life page (how much of EOL's path to show, collapsing the 20-odd plain
  rungs). Follow-up once real data flows; this effort keeps today's pages working with a simple flag.
- Fact-checking the 32 descriptions.
- Persisting traits. Three metaboly declarations do not justify a table (see Part 1).

## Anti-goals

- A second copy of EOL's tree in our model (own parent links on clades that EOL already places).
- A clade with neither an EOL page id nor a reference.
- A between-rungs clade shown as if EOL agreed with it.

## Approaches

| | Approach | Trade-off |
|---|---|---|
| A | Move the 32 clades into a clades domain now with their own parent links, rework onto EOL later | Ships soonest, but builds the copy of EOL's tree Pat ruled out, then throws it away |
| B | Wait for EOL, build the final model once | Cleanest end state; blocked until EOL lands, then one ~40-file change |
| **C** | **B, split: Part 1 now cuts every domain loose from the `Clade` type; Part 2 after EOL builds the domain** | **Picked** (Claude's call; Pat handed over the how on 2026-12-08). Keeps EOL first, does useful work now, and shrinks Part 2 to library + the new domain |

## Part 1: cut the domains loose from `Clade` (no EOL needed)

After Part 1 only library (`library-core`, and `library-console` until it too reads through
`CladeQuery`, step 7) reads `kernels/clades`. Nothing is deleted yet.

**What `placedIn` means** (*Claude's call*, decided while folding the anchor map, step 3): the
**deepest** clade the taxon belongs to, not the clade a trait hangs on. Traits inherit up the
ancestry, so a deeper placement never loses one; and in Part 2 `placedIn` is where the student's
organism sits among the bookmarks. Today the two meanings are mixed (see step 3).

1. **`CladeName` moves to `domains/identifiers`**, keeping its package `com.naturalist.clades`
   (identifiers holds per-domain packages, e.g. `com.naturalist.plants.PlantRankName`; this is also
   Part 2's clades-api package, so no import changes twice). The package is split across
   `kernels/clades` and identifiers for Part 1's lifetime; there is no JPMS, so that is harmless. Several domains refer to it, which is the identifiers rule; the earlier
   "kernel entity names live in their kernel" choice (`2026-11-29-clade-name-design.md`) no longer
   holds because the kernel is going away. `kernels/clades` depends on identifiers for Part 1's
   lifetime. `CladeName` inherits `@JsonValue` from `EntityName`; it gains a `@JsonCreator` on `of`.
2. **Every `placedIn` becomes `@Nullable CladeName`**: `InsectOrderInfo`, `InsectFamilyInfo`,
   `InsectGenusInfo`, `InsectSpeciesInfo`, `PlantOrder`, `ArachnidOrder`. JSON is unchanged (a slug
   string). The rdbms `*Dbo`s stop calling `Clade.find`; `placed_in` stays a plain `VARCHAR(64)`
   with no FK. The Dbo `isCladeSlug` check becomes a `CladeName` validity check only.
   **Unknown names lose their load-time count** (today `Clade.of` turns an unknown slug into null at
   WARN). Whether a clade by that name exists becomes a read-side question: library's
   `CladeViewFactory` already observes an unknown anchor at WARN, and the placement data test
   (step 8) gains an assertion that every `placedIn` in the JSON names a clade `CladeQuery` knows, so
   a stale name fails the build instead of a page. *Claude's call.* Record arity does not change, but
   the component type does: grep every `new InsectOrderInfo(` etc. (memory: record changes ripple).
3. **`InsectCladeAnchors.OVERRIDE` becomes `placedIn` data.** Each override entry and each
   slug-equal case becomes a `placedIn` on the genus/species/family record in the insects JSON
   (`apis`, `xylocopa`, `andrena`, `halictus` → `anthophila`; `battus` → `troidini`; `vanessa`,
   `colias` → `papilionoidea`; `philanthus` → `apoidea`; `drosophila` → `drosophilinae`;
   `drosophila-melanogaster` → `sophophora`; `drosophila-funebris` → `drosophila-sensu-stricto`;
   `reticulitermes` → `termitoidae`; family `papilionidae` → `papilionidae`; and any other slug-equal
   pair the current resolver finds; enumerate them by running it over every lineage before deleting
   it), in the rdbms seed for the standing test database, and in a `deploy/migrations/` SQL file
   for the hosted database (like `2026-12-06-move-spiders-to-arachnids.sql`).
   **Conflicts with today's data**, resolved by the deepest-clade meaning above: `battus` is
   `papilionidae` today (→ `troidini`); `andrena`, `halictus` are `holometabola` (→ `anthophila`);
   `vanessa`, `colias` are `lepidoptera` (→ `papilionoidea`). These taxa move to the deeper clade's
   page (`InsectsController.*PlacedAt` list by `placedIn` equality), which is the point.
   `CladePlacementResolutionTest`'s `andrena`/`halictus` tests assert `placedIn == Holometabola`
   as a precondition for their real claim (the stages resolve to the holometabolous sequence); the
   precondition changes to `anthophila` and the stage assertion stays exactly as it is. That is a
   data correction, not a weakened test; say so in the commit.
   The anchor rule becomes: **the deepest non-null `placedIn` across the whole lineage
   (current entity first), else the `insecta` floor**, gap label unchanged. `InsectCladeAnchors`
   shrinks to that rule. `InsectLifeStages`' four-argument `stagesOf(species, genus, family, order)`
   uses the same walk without the floor (no placement → no stages, as today); its single-rank
   overloads keep their own-placement-only meaning. Both keep their current semantics.
4. **Insect traits become a map keyed by name.** `InsectClades.traitsFor(Clade)` (a type switch)
   becomes `Map<CladeName, Metaboly>` in insects-core: `holometabola → Holometabolous`,
   `hemiptera → Hemimetabolous`, `blattodea → Hemimetabolous`. *Claude's call:* a code constant, not a
   persisted table: three facts, reviewed with the code, and a table is the RDBMS-shaped design Pat
   pushes back on. Persist it when a user can declare a trait.
5. **Life-stage resolution moves to insects-core.** `InsectLifeStages` (insects-api) needs the
   ancestry, which only library can answer, and an api may not depend on library-api. Its only
   production caller is `InsectFactory` (insects-core), so it moves to insects-core and takes the
   ancestry from `CladeQuery`. *Claude's call:* **`Trait` and `CladeTraversal` are deleted, not moved
   to `kernels/taxonomy`.** "Nearest ancestor with a trait" over a root-last ancestry list is
   `ancestry.stream().map(METABOLY::get).filter(Objects::nonNull).findFirst()`; a kernel abstraction
   for one caller is not worth its keep. `MetabolyTrait` goes with them; `Metaboly` stays.
6. **`CladeQuery` (library-api) becomes the only door to the tree.** It switches from `String slug`
   to `CladeName` and gains what the consoles and insects-core now do with the kernel:
   - `Optional<CladeView> getByName(CladeName)` (replaces `getBySlug`).
   - `List<CladeStep> ancestry(CladeName)`: root-first, the subject last; empty when unknown. One
     read, never a walk of selects (N+1 gate).
   - `boolean exists(CladeName)` is *not* added; `getByName(...).isPresent()` serves.
   - `CladeView` gains the subject's `Description`, and each child `CladeStep` in
     `CladeView.children` carries its `Description` too: `insects/clades/detail.jte` shows each
     child's preschool level, and `library-console`'s `CladesController` reads
     `Clade.find(...).description()` today. *Claude's call:* `CladeStep` gets a nullable
     `Description` filled for the subject and children only (ancestry steps leave it null), rather
     than a second port.
   - `CladeStep` gains `CladeRegion region` (`ANIMAL`, `ARACHNID`, `PLANT`, `ROOT`). *Claude's
     call:* the consoles' routing rule (`CladeNav.pageUrl`, `PlantCladeTree.pageUrl`,
     `ArachnidCladeTree.pageUrl`) needs exactly that per step, and nothing else about the lineage.
     `CladeView.children` already exists and replaces `CladeCatalog.childrenOf`.
   `CladeStep` and `CladeTreeNode` carry `CladeName name` instead of `String slug`.
7. **The consoles stop touching the kernel.** `InsectsController`, `PlantsController`,
   `ArachnidsController`, library-console's `CladesController`, `CladeNav`, `PlantCladeTree`, `ArachnidCladeTree` and the nine JTE templates
   listed below read `CladeView`/`CladeStep` only. `instanceof Plantae`/`Arachnida`/`Animalia` become
   `step.region()`. `CladeCatalog.childrenOf` becomes `CladeView.children()`. The hard-coded
   `new Insecta()` breadcrumb prefix becomes `cladeQuery.ancestry(CladeName.of("insecta"))`.
   Templates: `{insects,plants,arachnids}/cladeTrail.jte`, `{insects,plants,arachnids}/clades/detail.jte`,
   `plants/nav.jte`, `arachnids/nav.jte` (re-grep `com.naturalist.clades` in `*.jte` at build time).
   Mind the shared `layout/page.jte` classpath trap (memory) and the 10-template `cladeTrail` param
   trap (memory).
8. **Tests.** `CladePlacementResolutionTest` and `ParaphylyPlacementMonotonicityTest`
   (insects-repository-test) check placement data against the tree. repository-test may depend only
   on its own api, so they move to insects-core (or library-core, whichever owns the check after the
   move) and read the tree through `CladeQuery`. Do not weaken either: they guard the data the
   anchors fold into. `InsectsControllerUnknownCladeTest` keeps its meaning (an unknown name is a 404).
9. **DAG.** After Part 1: `insects-api`, `plants-api`, `arachnids-api`, `library-api`,
   `library-console`, `plants-console`, `arachnids-console` and `insects-console` drop `clades` from
   their poms (check each with `jvm_find_type` first);
   the root `CLAUDE.md` rule-1 sentence "`clades` in arachnids, insects, library and plants" becomes
   "`clades` in library". The `clades → framework, field-notes` line gains `identifiers`.

Part 1 is one domain at a time where the type change allows it (identifiers move → library query
widening → insects → plants → arachnids), each a green, reviewable commit. Suggested PR split in the
plan, not here.

## Part 2: the clades domain (after EOL lands)

Part 2 splits in two, because only its second half needs EOL's tree in the database:

- **Part 2a, built first (needs no EOL data):** the `domains/clades` modules (api, core, repository-test,
  repository-rdbms), the 32 clades migrated into `clades.json`, and the four citations in library. No seeder: the
  seeder composes the organism domains, which carry the kernel's `com.naturalist.clades.Clade`, so it cannot also
  hold the domain's. The rdbms IT seeds a scratch schema of its own instead (`domains/clades/CLAUDE.md`).
  Nothing consumes the domain yet, and `kernels/clades` stays as it is. `CladeName` moves to `domains/identifiers`
  in the same package, so the kernel and the domain share it. The kernel's artifactId is `clades-kernel`,
  leaving `clades` to the domain aggregator.
- **Part 2b, after EOL lands:** the library overlay (`TreeOfLifeQuery`), the organism domains' `placedIn` moved onto
  the domain, clades in the test-db seeder and the deployment schema, the `deploy/migrations` SQL for the hosted
  database, and the kernel deleted. The domain is not in the
  app or in `db-init` until then, so a hosted database needs no change for Part 2a.

### Model

`domains/clades/clades-api` (package `com.naturalist.clades`):

Three types, after Pat's review (2026-12-08): a clade that carries citations is an object holding references to
other objects, so it is an aggregate over two entities, not one entity.

```java
record CladeInfo(                    // the clade itself: what we persist as one row
        CladeName name,              // our slug; the key every placedIn uses
        String displayName,          // ours ("Holometabola"); EOL's name is shown beside it when it differs
        Description description,     // required: a clade exists because it has something to teach
        Placement placement
) implements NamedEntity<CladeName>

record CladeReference(               // one citation that recognises a clade
        CladeReferenceId id,         // UUIDv7, in domains/identifiers beside CladeName
        CladeName clade,             // FK to CladeInfo
        CitationName citation        // a library citation slug; no FK across domains
) implements Entity<CladeReferenceId>

record Clade(                        // the consistency boundary: a clade with everything that recognises it
        CladeInfo info,
        Set<CladeReference> references
) implements Aggregate

sealed interface Placement {         // nested in CladeInfo: reachable only through it
    record OnEol(EolPageId node) implements Placement {}
    record BetweenRungs(EolPageId upper, Set<EolPageId> lower) implements Placement {}
}
```

Invariants (observed, thrown at construction). `CladeInfo`: a valid `name`; non-blank `displayName`; a valid
`description`; a valid `placement`; for `BetweenRungs`, `lower` non-empty and `upper` not in `lower`.
`CladeReference`: a valid id, clade and citation. `Clade`: a valid info and valid references; every reference
belongs to this clade (`referencesBelongToClade`); no citation twice (`distinctCitations`); a `BetweenRungs` clade
has at least one reference (`betweenRungsHasReference`). **Every clade has an EOL page id or a reference** follows
from these.

- **The EOL nodes stay on `CladeInfo`.** They point at nodes in EOL's tree, not at objects this app stores, so they
  are part of the placement value, not references. *Claude's call.*
- **The references are the clades domain's own entity**, not library's `CitationAssociation` (Pat, 2026-12-08). The
  aggregate owns them, so one transaction writes a clade and its references together and the between-rungs rule
  never has a gap.

- **`OnEol`** — a bookmark. EOL supplies its position, parent and rank. No parent or rank of our own.
- **`BetweenRungs`** — a clade EOL lacks. Pat's ruling: it is placed by its two boundaries. `upper`
  is the one EOL node it sits under; `lower` is the set of EOL nodes it gathers. Examples: Fabids
  (upper Rosids, lower Fabales, Rosales, Fagales, …); Troidini (Papilionidae; *Battus*, …);
  Drosophilinae (Drosophilidae; *Drosophila*, …); Sophophora (*Drosophila*; *D. melanogaster*, …).
- **`lower` lists only what we have met, and grows** (Pat's ruling). It is never required to be
  complete: Sophophora's complete set would be hundreds of species. An EOL node under `upper` that no
  `lower` names shows directly under `upper`; see the identification sketch for how it gets asked.
- **Nesting.** Between-rungs X sits inside between-rungs Y when X's `upper` is in Y's `lower` or
  below one of them (Sophophora inside Drosophilinae), or when both share `upper` and
  X.`lower` ⊆ Y.`lower`. Two between-rungs clades with the same `upper` and overlapping but
  non-nested `lower` sets are a data error, refused by the command.
- **Rank** for `OnEol` is EOL's `taxonRank`, which can be blank (Endopterygota's is). For `BetweenRungs` it is absent: `LinealRank` has no
  tribe, subfamily or subgenus, and inventing them is out of scope. *Claude's call.*
- **A reference's `citation`** is a `CitationName` from `kernels/authority` (on the rule-1 allow-list); the
  citation records themselves stay in library's `citations.json`, as today. APG IV is one citation
  shared by the five plant clades.

`EolPageId` lives in `external-authorities/eol/eol-api`. *Claude's call:* clades-api depends on
eol-api, and the root `CLAUDE.md` rule 1 gains "`eol-api` in clades". If the EOL effort moves
`EolPageId` (e.g. to `identifiers`), follow it. Coordination point, recorded in the hand-over note.

### Modules and storage

Following insects: `clades-api`, `clades-core`, `clades-repository-test`,
`clades-repository-rdbms`. Two entities in one package, so the namespaces of ADR-020: `CladeRepository`
(package-private class) with `InfoRepository` and `ReferenceRepository`; `CladeEntityCollections` with
`InfoCollection` and `ReferenceCollection`; `CladeCollection` for aggregates. Storage: `TestEntitySource` JSON
(`clades/clades.json`, the migrated 32, and `clades/clade-references.json`) and Postgres (`clade` table, `placement`
as a `placement_kind` column + `eol_node`, with a partial unique index holding one bookmark per `eol_node`, a
`clade_lower_boundary(clade_id, eol_node)` table, and
`clade_reference(id UUID, clade_id, citation_name)` unique on `(clade_id, citation_name)`). FK parity between mock
and rdbms (memory).

Ports in clades-api:
- `CladeQuery`, a namespace: `infos()` and `references()` read each entity alone; `getByName(CladeName)` and
  `touchingEolNodes(Set<EolPageId>)` (bookmarks and between-rungs clades touching any of these nodes: what a lineage
  overlay needs) return `Clade` aggregates, assembled in core by a package-private `CladeFactory` with one batched
  reference read.
- `CladeCommand.save(Clade)` — the one way a clade comes into being or changes (seed loader today; users later). It
  writes the whole aggregate through a `Transaction<Clade>`: the info, then its references (dropped ones deleted, new
  ones inserted). There are no public entity-level commands: writing a `CladeInfo` alone could leave a
  between-rungs clade without a reference. *Claude's call.* It enforces the invariants above plus the cross-clade
  and cross-domain ones (no duplicate `OnEol` for one node; no non-nested overlap or identical placement; every
  citation known to library). Observed per `docs/observability-standards.md`.

### What Part 2 needs from the EOL effort

Recorded as a hand-over note for that session; not designed here:
- `lineage(EolPageId)` → root-first list of `(EolPageId, canonical name, rank)`, **one read**.
- `children(EolPageId, PageRequest)` for the tree page.
- Name lookup that follows synonyms (`"Animalia"` → Metazoa 1), for the migration and for users
  creating clades by name.
- `EolPageId`'s home module (see above).

### The tree read: port in library-api, implementation in clades-core

**Ruling (Pat, 2026-12-08, option C).** The tree read model's port (`TreeOfLifeQuery`, with `CladeView`,
`CladeStep` and `CladeRegion`) stays in library-api, and its implementation lives in clades-core. Placing the
implementation in library-core would close a Maven cycle: clades-core already reads library's `CitationQuery`
(the `referencesKnown` rule), so library-core cannot depend on clades. library-core therefore has no clade
dependency at all, and library-api drops the clades kernel. The implementation (`TreeOfLifeQueryImpl` and its
package-private `CladeForest`) sits in package `com.naturalist.library` inside clades-core, the port's package,
because the dynamic test contexts find a port's implementation only in the package of the context that owns it.
Consumers' tests reach it through `clades-test-context`.

clades-core's `TreeOfLifeQueryImpl` builds the trail as: **EOL lineage of the anchor's node**, with
`byEolNodes(lineage)` overlaid. EOL nodes with no clade are plain steps; `OnEol` clades are
bookmark steps; a `BetweenRungs` clade is inserted after its `upper` when the next lineage node is in
its `lower`, nested by the rule above, and marked `betweenRungs = true` with its references.
`CladeStep` gains `kind` (`EOL_NODE`, `BOOKMARK`, `BETWEEN_RUNGS`), `references`, and a
nullable `EolPageId node`; its `CladeName name` becomes nullable (null exactly for `EOL_NODE`).
A plain EOL step links out to EOL (`Eol.deepLink`), not to a clade page. insects-core's
`Map<CladeName, Metaboly>` reads the steps that have a name and skips the rest. The Part 1 templates
change once more here; that rework is accepted (small, and Part 1 cannot know EOL's shape).

**Two queries, two jobs.** clades-api's `CladeQuery` reads clade entities. The tree read
model (trail, tree, clade pages: EOL lineage plus clades) is library's port, renamed `TreeOfLifeQuery` in Part 2
to end the name clash, and clades-core implements it (ruling C above); Part 1's widening of it is permanent, not
temporary. The anchor's
node is the `OnEol` node, or for a `BetweenRungs` anchor, its `upper` (then the clade itself and its
nested chain are appended). `CladeRanks` is deleted. `CladeRegion` comes from whether the lineage
passes Metazoa (1), Archaeplastida (42430800) or Arachnida (165).

What the student sees (simple flag; the full page design is a follow-up):

```
Eukaryota › Metazoa › … › Insecta › Endopterygota★ › Hymenoptera › Apoidea★ › Anthophila★ › Apidae › Apis
Eukaryota › Archaeplastida › … › Rosids★ › [Fabids]★ ⓘ › Fabales › Fabaceae › Pisum
```

★ links to our clade page. ⓘ opens "Not in EOL's tree: botanists recognise this group between
Rosids and Fabales" with the reference. The clade page shows EOL's name beside ours when they differ
("Holometabola — EOL: Endopterygota"), a link to the EOL page (`Eol.deepLink`), and the flag.

### Migrating the 32

A one-shot script (not product code) writes `clades.json` from the records: name, display name,
description verbatim, placement from the name-match table above (with the three renamed ones pinned
by page id), references. **Every `BetweenRungs` clade needs a reference before it is written**:
APG IV for Fabids, Malvids, Lamiids, Campanulids, Commelinids; a published source each for
Drosophilinae, Sophophora, Troidini, Termitoidae, and for `drosophila-sensu-stricto` (not in the
table above; check it). A clade no source can be found for is listed for Pat, not written. Each
clade's `lower` set starts as the EOL nodes of the taxa whose `placedIn` names it.

Then `kernels/clades` is deleted; the `clades` kernel lines leave the root `CLAUDE.md` DAG and module
layout, replaced by `clades-api → framework, identifiers, field-notes, authority, eol-api` and
`clades-core → clades-api, eol-api`. Edit only clade lines; the EOL effort edits the same section.

## Sketch only: identification meets the tree (after both efforts)

Not designed here. Identification links a new species to its EOL page id. If the lineage passes an
`upper` of some `BetweenRungs` clade and the species' node under that `upper` is in no `lower`, the
app asks (the curator now, the student later): "Rosids has Fabids beneath it in our tree. Does
Cucurbitales belong in Fabids?" Answering adds the node to `lower`. That question is a teaching
moment, not a data chore. The student's own organisms then appear under the bookmarks on their
trail. Identification creates no clades.

## Left to the builder

- PR split and order inside each part (one concern per PR; `domains/CLAUDE.md`).
- Exact JSON shape of `placement` and the rdbms migration for the standing test DB (rerun
  `apps/test-db-seeder`; usage tables stay empty).
- Whether `CladeRegion` is computed per request or cached (settled: clades-core reads the whole forest at most once
  every five minutes, so a page's several tree reads select once).
- Which module owns the two placement data tests after the move.
- Every gate in the root `CLAUDE.md`: `mvn verify` scoped, `mvn install -DskipTests && mvn
  rewrite:run`, the credential grep, the observability review.
