# Clades finish: Part 1 and Part 2b — implementation plan

> **For agentic workers:** one step = one green, reviewable commit on `claude/clades-finish-d283cc`. Steps run in
> order; each builds on the one before. Design: [`2026-12-08-clades-domain-design.md`](2026-12-08-clades-domain-design.md)
> (approved by Pat 2026-12-08; Part 2a is on main).

**Goal:** no organism domain depends on the sealed `kernels/clades` `Clade`; every `placedIn` is a
`@Nullable CladeName`; insect traits are data keyed by name; library reads clades through `clades-api` and overlays
them on EOL's lineage (`TreeOfLifeQuery`); clades are in the seeder, the deployment schema and a written (not
applied) `deploy/migrations` file; `kernels/clades` is deleted with every reference to it.

**Out of scope:** the J2 sweep of existing code (tracker row 19); identification creating clades (design's "Sketch
only"); fact-checking the 32 descriptions; a redesigned Tree of Life page.

## Decisions taken while planning (builder's latitude in the design)

1. **`TreeOfLifeQuery` from step 1, in its final shape.** The design widens library's `CladeQuery` in Part 1 and
   renames it in Part 2b. Renaming in step 1 instead ends the clash with `clades-api`'s `CladeQuery` before both are
   on one classpath, and lets every console change once. Part 1 implements it over the kernel; Part 2b replaces the
   implementation, not the port. Its shape:

   ```java
   public interface TreeOfLifeQuery {
       Optional<CladeView> getByName(CladeName name);   // a clade's page: subject, trail, child clades
       List<CladeStep> ancestry(CladeName name);        // root first, the subject last; empty when unknown
       CladeTreeNode tree();                            // the clade tree (library-console's browser)
   }
   record CladeStep(Kind kind, @Nullable CladeName name, String displayName, @Nullable EolPageId node,
                    Optional<LinealRank> rank, CladeRegion region, @Nullable Description description,
                    List<CitationName> references)
   enum Kind { EOL_NODE, BOOKMARK, BETWEEN_RUNGS }     // nested in CladeStep
   enum CladeRegion { ANIMAL, ARACHNID, PLANT, ROOT }  // library-api
   ```

   `name` is null exactly for `EOL_NODE`; `description` is filled for the subject and child steps only. In Part 1
   every step is `BOOKMARK` with `node` null and no references (the kernel knows neither). `CladeTreeNode` carries
   `CladeName name`. library-api gains `eol-api` and `authority` (both on the rule-1 allow-list).
2. **Part 2b builds a clade forest** (read at most once every five minutes, see step 5): all clade infos (one read), the lineages of their EOL nodes (one
   batched read), then nesting by the design's rule. Every `TreeOfLifeQuery` call derives from that and, for a trail,
   the anchor's lineage. A batched `TaxonQuery.lineages(Set<EolPageId>)` is asked of the EOL effort (the N+1 gate
   forbids one lineage read per clade); so is widening the seed slice to the 25 clade page ids it lacks. Both asks:
   `side-session-notes/.../clades-finish-needs-seed-slice.md`. If either has not landed when Part 2b starts, the
   builder stops and asks the coordinator rather than working around the gate.
3. **The placement data tests move to insects-core** (`CladePlacementResolutionTest`,
   `ParaphylyPlacementMonotonicityTest`), reading the tree through `TreeOfLifeQuery` (from `clades-test-context` since
   step 5).
   Insects-core already depends on library-api and its tests already use library-test-context.
4. **Rank in Part 2b** is EOL's rank mapped onto `LinealRank` where one matches (kingdom…species); `CladeRanks` is
   deleted. Metazoa and Archaeplastida carry no EOL rank of kingdom in DH 3.2; `region` keeps the routing honest, and
   the insects console's rank-label prefix reads ranks from the steps that have one.

## Gates after every step

Run from the worktree, every Maven run with `-Dmaven.repo.local=$PWD/temp/m2`:

1. `mvn verify -pl <changed modules> -amd` (full reactor `mvn verify` for steps 5 and 6).
2. `mvn install -DskipTests` then `mvn rewrite:run` (no `-q`, no trailing command); keep its fixes, fix any marker by
   hand, rerun only if markers were fixed.
3. The credential grep from root `CLAUDE.md`.
4. `observability-reviewer` with `checkout`, `base` (the step's parent commit) and `pin`; fix every main-section
   finding; list "Existing code" rows for Pat without fixing them.
5. Commit (message ends `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`), message the coordinator the hash.

## Part 1 — cut the organism domains loose from the kernel `Clade`

### Step 1: library widening (`TreeOfLifeQuery`), consoles onto it

`CladeName` is already in `domains/identifiers` (Part 2a). Files: `library-api` (`CladeQuery` → `TreeOfLifeQuery`,
`CladeStep`, `CladeView`, new `CladeRegion`, pom + eol-api, authority), `library-core` (`CladeQueryImpl` →
`TreeOfLifeQueryImpl`, `CladeViewFactory` over the kernel: region from `CladeTraversal.ancestry` passing
`Plantae`/`Arachnida`/`Animalia`, descriptions for subject and children, `ancestry(name)`), `library-test-context`,
`library-core` tests, and every console reading the old port: `InsectsController`, `PlantsController`,
`ArachnidsController`, library-console `CladesController` and their test doubles. Tests first: `CladeViewFactoryTest`
covers `getByName` (known, unknown), `ancestry` (root first, subject last, empty when unknown), region per lineage,
descriptions on subject and children only.

The consoles still read the kernel where they do today for `Clade.find`/`CladeCatalog`; step 2–4 remove that.

### Step 2: insects

- `InsectOrderInfo`, `InsectFamilyInfo`, `InsectGenusInfo`, `InsectSpeciesInfo`: `@Nullable CladeName placedIn`
  (`entityNameOrNull` in `invariants()`); every `new Insect*Info(` site and every `.placedIn()` reader updated
  (memory: record changes ripple; grep the whole repo, JTE templates included).
- Rdbms Dbos: no `Clade.find`; `placed_in` maps through `CladeName.of` (permissive read, J4).
- `InsectCladeAnchors.OVERRIDE` folded into `placedIn` data: enumerate every override and slug-equal pair first by
  running the current resolver over every insect lineage in the JSON (a throwaway test), then write those
  placements into `insects/**.json`, the rdbms seed path (the seeder reads the same JSON) and
  `deploy/migrations/2026-12-08-insect-clade-placements.sql` (a `DO` block of `UPDATE`s, idempotent, with a header
  like the spiders file). The anchor rule becomes "deepest non-null `placedIn` across the lineage, current entity
  first, else `insecta`", gap label unchanged.
- `InsectClades` + `MetabolyTrait` deleted; `Map<CladeName, Metaboly> METABOLY` in insects-core
  (`holometabola`, `hemiptera`, `blattodea`). `InsectLifeStages` moves to insects-core as an instance taking
  `TreeOfLifeQuery`; same four overloads and semantics; `InsectFactory` uses it.
- `CladeNav` routes by `CladeStep.region()`; `InsectsController` clade page reads `TreeOfLifeQuery.getByName`
  (children from `CladeView.children()`, description from the subject step, redirects by region), the breadcrumb
  prefix from `ancestry(CladeName.of("insecta"))`, the `*PlacedAt` filters by `CladeName` equality.
- Templates `insects/cladeTrail.jte`, `insects/clades/detail.jte` read `CladeStep`/`CladeView` only.
- The two placement data tests move to insects-core (decision 3), plus the new assertion that every `placedIn` in
  the JSON names a clade `TreeOfLifeQuery` knows. `andrena`/`halictus` preconditions change to `anthophila` (data
  correction; their stage assertion unchanged; say so in the commit).
- insects-api and insects-console poms drop `clades-kernel`.

### Step 3: plants

`PlantOrder.placedIn` → `@Nullable CladeName`; `PlantOrderDbo`; `PlantCladeTree.pageUrl` by region;
`PlantsController` and `plants/{cladeTrail,clades/detail,nav}.jte` onto `TreeOfLifeQuery`; plants-api and
plants-console poms drop the kernel; tests updated.

### Step 4: arachnids

Same as plants for `ArachnidOrder`, `ArachnidOrderDbo`, `ArachnidCladeTree`, `ArachnidsController`,
`arachnids/{cladeTrail,clades/detail,nav}.jte`.

After step 4 only `library-core` (and `library-api` until it drops the pom entry) reads the kernel. library-console
drops the kernel at the end of step 4 if `CladesController` no longer needs it. Root `CLAUDE.md` rule-1 list
updates to "`clades` in library".

## Part 2b — library on clades-api and EOL, then the kernel goes

### Step 5: `TreeOfLifeQuery` over clades-api + EOL; clades in the seeder, the deployment schema and the hosted-DB migration

Steps 5 and 6 of the first draft are one step: the app cannot compose a `TreeOfLifeQuery` that reads clades until
clades is in the deployment schema, so neither half is green alone.

**Ruling (Pat, 2026-12-08, option C).** The first draft put the implementation in library-core, which closes a Maven
cycle (clades-core reads library's `CitationQuery` for `referencesKnown`). The port (`TreeOfLifeQuery`, `CladeView`,
`CladeStep`, `CladeRegion`) stays in library-api; the implementation lives in clades-core.

- library-api drops `clades-kernel`; library-core drops every clade dependency (`TreeOfLifeQueryImpl`,
  `CladeViewFactory`, `CladeRanks` and their tests are deleted there). clades-core gains `eol-api`, and its pom
  exclusions of `clades-kernel` go.
- `TreeOfLifeQueryImpl` (`@DomainService`) + `CladeForest` (package-private) in clades-core, in package
  `com.naturalist.library` (the port's package, where the dynamic test contexts look for its implementation): forest
  from every clade info and one batched `lineages(nodes)`; trail = anchor lineage (the `OnEol` node, or a
  `BetweenRungs` anchor's `upper`) with bookmarks overlaid and between-rungs clades inserted after their `upper` when
  the next lineage node is in their `lower`, nested per the design; region from Arachnida (165), else
  Archaeplastida (42430800), else Metazoa (1), else root. References for the named steps. The forest is read at most
  once every five minutes, so a page's several tree reads select once (the N+1 gate counts per call).
- `CladeStep` gains `@Nullable String eolName` (EOL's canonical name for a step on EOL's tree).
- New `domains/clades/clades-test-context` facade (clades-core + test-jar, clades-repository-test, eol-core +
  test-jar, eol-repository-test, library-test-context); insects-, plants-, arachnids-core and the consoles' tests read
  `TreeOfLifeQuery` through it.
- Templates: an `EOL_NODE` step links to `Eol.deepLink`, a `BETWEEN_RUNGS` step is flagged "not in EOL's tree" with
  its references; the clade page shows EOL's name beside ours when they differ, and a bookmark links to its EOL page.
- J4: an anchor whose lineage cannot be read is counted at WARN and the clade stands alone; corrupt lineage
  structure is EOL's `lineageWithinLimit` throw.
- `apps/test-db-seeder` seeds `clade`, `clade_lower_boundary`, `clade_reference` from `clades.json` /
  `clade-references.json` (`CladesSeeding`, after library); `schema/clades.sql` joins the deployment schema;
  management-console composes clades-core, clades-repository-rdbms, eol-core and eol-repository-rdbms (their
  `-repository-test` mocks under `mock-data`).
- `CladesScratchSchema` and the ITs' `search_path` scaffolding are deleted; the ITs run against the standing test DB.
- `deploy/migrations/2026-12-08-add-clades.sql`: creates the three tables and inserts the 32 clades, their lower
  boundaries and references, refusing if any table already exists. Written, not applied. Tested by
  `AddCladesMigrationIT`.
- Standing test DB: rerun the seeder for `clades`; checksum every other `public` table before and after; only the
  clades tables differ.

### Step 6: delete `kernels/clades`

Delete the module, its root-pom `dependencyManagement` entry, `kernels/pom.xml` module line, root `CLAUDE.md` module
layout and DAG `clades` lines and rule-1 mention, `kernels/CLAUDE.md` clades section, `docs/plans/clades-kernel.md` marked superseded. Full reactor `mvn verify`.
