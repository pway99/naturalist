# Discovery Graph Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Let the home-page relationship graph centre on not-catalogued organisms (step 1), then draw TraitBank
interaction partners, catalogued or not, so a naturalist can keep exploring (step 2).

**Architecture:** Step 1 adds an optional `named(slug)` read to the catalog kernel's `EntityRelations` port, so the
graph can resolve an uncatalogued entry that some link touches. The console marks those nodes focusable, and the
sighting form takes a "looking for" hint. Step 2 stores each catalogued rank's EOL page and adds an `eol` graph domain.
An app-level `EntityRelations` provider reads TraitBank's page-valued association facts and maps partner pages back to
catalogue ranks.

**Tech Stack:** Java 25 records, Spring Boot 4 / Spring MVC, JTE, MyBatis annotation mappers, Postgres, cytoscape.js.

**Spec:** [`docs/plans/2026-12-17-discovery-graph-design.md`](2026-12-17-discovery-graph-design.md)

## Global Constraints

- CLAUDE.md non-negotiables: typed identifiers, no `var`, no star imports, IntelliJ format, never weaken a gate.
- Every new check goes through the Observer (`observer.arguments` / `state`), per `docs/observability-standards.md`.
  An outside caller's bad input is INFO, our own broken data is WARN.
- Read fan-out is batched. The N+1 gate (`RepeatedSelectException`) must stay green.
- Worktree builds use `-Dmaven.repo.local=<worktree>/temp/m2`.
- Completion: `mvn install -DskipTests && mvn rewrite:run` (no `-q`), scoped `mvn verify -pl <changed> -amd`, then the
  observability reviewer.
- Step 2 view size: every catalogued partner, plus at most **12** uncatalogued partners per focus, plus a per-predicate
  count of the rest.

## Review Focus

1. A URL slug that names nothing (`/?focus=plants/no-such-plant`) must still fall back to the swallowtail, not draw a
   lone empty node. Pinned in Task 1 and Task 2.
2. An uncatalogued focus has no description: the server-rendered panel must not throw on `description() == null`, and
   must show the "not catalogued yet" invitation. Pinned in Task 2.
3. A "looking for" hint is outside input on the sighting form: overlong or blank text is dropped (INFO), never stored,
   and always HTML-escaped. Pinned in Task 3.
4. A TraitBank-only page that the hierarchy does not hold (page id absent from `eol_hierarchy.taxon`) resolves to
   nothing (404 on `/graph`). Pinned in Task 6.
5. A focus with hundreds of TraitBank partners (the woodland skipper: 345 `eat`, 390 `visit flowers of`) draws at most
   the cap and reports the rest as counts. Pinned in Task 6.

---

## Step 1: every not-catalogued node re-centres

### Task 1: Kernel: resolve an uncatalogued entry that a link touches

**Files:**
- Modify: `kernels/catalog/src/main/java/com/naturalist/catalog/EntityRelations.java`
- Modify: `kernels/catalog/src/main/java/com/naturalist/catalog/RelationshipGraph.java` (`resolve`, :38)
- Modify: `domains/plants/plants-core/src/main/java/com/naturalist/plants/catalog/PlantsRelations.java`
- Modify: `domains/chemistry/chemistry-core/src/main/java/com/naturalist/chemistry/catalog/ChemistryRelations.java`
- Modify: `domains/insects/insects-core/src/main/java/com/naturalist/insects/catalog/InsectsRelations.java`
- Test: `kernels/catalog/src/test/java/com/naturalist/catalog/RelationshipGraphTest.java`,
  `PlantsRelationsTest`, `ChemistryRelationsTest`, `InsectsRelationsTest`

**Interfaces:**
- Produces: `default Optional<EntityRef> named(String slug)` on `EntityRelations`: the ref the domain would use for
  that slug whether or not it is catalogued; the default is `Optional.empty()`. Plants: `PlantSpeciesName`. Chemistry:
  `CompoundName`. Insects: `InsectSpeciesName`. A non-kebab slug is empty (counted at WARN, as `resolve` does).
- Produces: `RelationshipGraph.resolve(domain, slug)`. When the provider's `resolve` is empty, it falls back to
  `named(slug)` and returns that ref only when some provider has a relation touching it that is not inherited from
  elsewhere.

- [ ] Step 1: tests in `RelationshipGraphTest`. Give `Fake` a `named` that returns `ref(domain, slug)` for any slug.
  - `resolve_uncataloguedSlugALinkTouches_isTheNamedRef`: a plants fake owns `link(insect, "larva eats", plant("vine"))`,
    and `resolve("plants", "vine")` equals `Optional.of(ref(PLANTS, "vine"))`.
  - `resolve_uncataloguedSlugNoLinkTouches_isEmpty`: `resolve("plants", "nowhere")` is empty.
  - `resolve_onlyAnInheritedLinkTouches_isEmpty`: the only touching relation has `inheritedFrom != null` and a
    different `from`, so the result is empty.
- [ ] Step 2: provider tests:
  - `PlantsRelationsTest.named_uncataloguedSpecies_isPlantSpeciesRef`: `named("aesculus-californica")` equals
    `new EntityRef(PLANTS, PlantSpeciesName.of("aesculus-californica"))`, and `named("Not Kebab")` is empty.
  - Chemistry and insects tests: the same shape.
- [ ] Step 3: run `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl kernels/catalog,domains/plants/plants-core,domains/chemistry/chemistry-core,domains/insects/insects-core -am test -Dtest='RelationshipGraphTest,*RelationsTest' -Dsurefire.failIfNoSpecifiedTests=false`. Expected: the new tests fail.
- [ ] Step 4: implement as in Interfaces. The fallback reads `relationsFrom(Set.of(named))`: one call per provider,
  only on a miss.
- [ ] Step 5: re-run. Expected: pass.

### Task 2: Console: uncatalogued nodes are focusable and invite a sighting

**Files:**
- Modify: `apps/management-console/src/main/java/com/naturalist/console/graph/GraphView.java` (`nodeOf`, :153)
- Modify: `apps/management-console/src/main/resources/static/js/relationship-graph.js` (tap :345, `end` :170,
  panel :141)
- Modify: `apps/management-console/src/main/jte/home.jte` (focus panel)
- Test: `GraphViewTest`, `GraphControllerWebMvcTest`, `HomeGraphWebMvcTest`

**Interfaces:**
- Consumes: Task 1's `RelationshipGraph.resolve` fallback.
- Produces: `GraphView.Node.focusable` is `true` for a summary-less node whose domain has a natural kind (plants,
  insects, chemistry). The sighting href for a not-catalogued node is
  `/journal/sightings/new?lookingFor=<url-encoded node label>`.

- [ ] Step 1: tests.
  - `GraphViewTest.nodeOf_noSummaryPlant_isFocusableUnknown`: `known=false`, `focusable=true`, `url=null`. A
    summary-less node of an unknown domain stays `focusable=false`.
  - `GraphControllerWebMvcTest.graph_uncataloguedNectarPlantFocus_is200WithUnknownFocus`:
    `/graph?focus=plants/aesculus-californica` gives 200, `$.focus` is `plants/aesculus-californica`, `$.nodes[0].known`
    is false, and there is a link from `insects/battus-philenor` with label `adult drinks nectar`.
  - `graph_uncataloguedSlugNoLinkTouches_is404`: `/graph?focus=plants/no-such-plant` gives 404.
  - `HomeGraphWebMvcTest`: `/?focus=plants/aesculus-californica` renders "Not catalogued yet" and an
    `href="/journal/sightings/new?lookingFor=Aesculus+californica"` (the node label). `/?focus=plants/no-such-plant`
    still renders the swallowtail with the "names nothing" note.
- [ ] Step 2: run them and see them fail.
- [ ] Step 3: implement.
  - `GraphView.nodeOf`: `focusable = naturalKind(ref) != null` when the summary is null.
  - JS: tap re-centres when `n.focusable` (genus and family nodes stay false). `end()` links when `n.focusable`. The
    panel for `!n.known` reads "Not catalogued yet. Can you find it?" and links "Record a sighting" with the label as
    `lookingFor`.
  - `home.jte`: the same panel text and link for an unknown focus node.
- [ ] Step 4: re-run. Expected: pass.

### Task 3: Sighting form shows what the naturalist set out to find

**Files:**
- Modify: `domains/ecology/ecology-console/src/main/java/com/naturalist/ecology/console/JournalController.java`
  (`newSighting`, :565)
- Modify: `domains/ecology/ecology-console/src/main/jte/ecology/sightingForm.jte` (below the `<h1>`, :8)
- Test: `JournalControllerIdentifyTest` (or a sibling `JournalControllerLookingForTest`)

**Interfaces:**
- Produces: `GET /journal/sightings/new?lookingFor=<text>` adds a model attribute `lookingFor` (String or null). The
  template takes `@param String lookingFor = null` and renders `<p class="sighting-looking-for">You set out to find
  <em>${lookingFor}</em>. Add a photo and identify it to catalogue it.</p>`. The participant rows stay empty: the hint
  is never a participant and never pre-fills an identification.

- [ ] Step 1: tests.
  - `newSighting_lookingFor_showsHintEscaped`: `lookingFor=<b>Aesculus</b>` renders `&lt;b&gt;Aesculus&lt;/b&gt;`.
  - `newSighting_lookingForTooLong_dropped`: 121 characters gives no hint paragraph.
  - Blank text gives no hint.
- [ ] Step 2: run them and see them fail.
- [ ] Step 3: implement. `observer.arguments("newSighting", i -> i.maxLength(lookingFor, 120, "lookingFor"))` with
  `observe(Level.INFO)`; invalid or blank → null.
- [ ] Step 4: re-run. Expected: pass.
- [ ] Step 5: gate. `mvn -Dmaven.repo.local=$PWD/temp/m2 install -DskipTests`, then `mvn -Dmaven.repo.local=$PWD/temp/m2
  rewrite:run`, then scoped verify `-pl kernels/catalog,domains/plants/plants-core,domains/chemistry/chemistry-core,domains/insects/insects-core,domains/ecology/ecology-console,apps/management-console -amd`.
  Then run the observability reviewer, commit, merge to local main, and `docker compose up -d --build app` from clean
  main.

---

## Step 2: TraitBank links

### Task 4: EOL page on every catalogued rank (insects, plants, arachnids)

**Files:**
- Modify the 12 rank records:
  - `InsectSpeciesInfo`, `InsectGenusInfo`, `InsectFamilyInfo`, `InsectOrderInfo`
  - `PlantSpecies`, `PlantGenus`, `PlantFamily`, `PlantOrder`
  - `ArachnidSpecies`, `ArachnidGenus`, `ArachnidFamily`, `ArachnidOrder`
- Modify their DBOs and mappers, the DDL (`insects.sql` :37-90, `plants.sql` :32-84, `arachnids.sql` :21-75), the
  JSON fixtures, the `*RepositoryTest` contracts and every constructor site (see the recon count: about 90 main and
  140 test sites; grep the whole repo).
- Move `EolPageId` and `EolPageIdTest` from `external-authorities/eol/eol-api` to
  `domains/identifiers`, same package `com.naturalist.authority.eol`, so no import changes. `eol-api`'s pom gains
  `identifiers`. Amend its javadoc: it is now shared by the organism domains, so drop "never crosses the authority
  port". The organism api poms gain nothing (Pat, 2026-12-17: the organism apis never depend on `eol-api`).

**Interfaces:**
- Produces: a last component `@Nullable EolPageId eolPage` on each rank record, with a `withEolPage(EolPageId)` copy.
  Each table gets a nullable `eol_page_id VARCHAR(18)` column.
- Produces: in each domain's query namespace, a batched read
  `Map<EolPageId, <Domain>RankName> ranksOnPages(Set<EolPageId> pages)` (input-bounded, so no `PageRequest`). The
  repository has a sibling `getByEolPages` on each rank repository and a null-rejection contract test.

- [ ] Step 1: tests.
  - After the move, `mvn install -pl domains/identifiers,external-authorities/eol/eol-api -am` and a verify of
    `eol-api`'s dependents are green before any rank change (a module move, nothing else).
  - Contract tests, one per rank repository:
    - `getByEolPages_known`: fixture pages for two ranks are returned.
    - `getByEolPages_notFound`: an empty map.
    - `getByEolPages_null`: `InvariantViolationException`.
- [ ] Step 2: add the component, column, DBO field, mapper column and fixture value. Seed fixture pages from the real
  EOL ids (e.g. `battus-philenor`, looked up in `eol_hierarchy.taxon` by canonical name).
- [ ] Step 3: run `mvn verify -pl domains/insects,domains/plants,domains/arachnids -amd`. Expected: green.

### Task 5: Write the page where it is already known, and backfill

**Files:**
- Modify the identification receivers:
  - `InsectIdentificationReceiver.buildIdentifiedEntity` (:910): the identified rank gets `placement.placed().pageId()`.
  - Insects parent ranks: carry lineage-step pages into `InsectCatalogIdentificationTransaction.resolveOrder/Family/Genus`
    (:226-272) through `CatalogIdentification`.
  - `PlantIdentificationReceiver` (:456-469) and `ArachnidIdentificationReceiver` (:476-488) from `rungs.get(i).step().pageId()`.
- Modify the describers: `InsectRankDescriber`, `PlantRankDescriber` and `ArachnidRankDescriber` return the page in
  `DescribedRank` (new component `@Nullable EolPageId page`). The `*DescriptionCommandImpl` transactions write it.
- Backfill: an admin action `POST /admin/eol/pages/backfill`. It places every catalogued rank lineage per domain, in
  batches, and writes the pages. A rank EOL does not place stays null (counted at INFO).

- [ ] Step 1: tests.
  - Receiver tests: an identification writes `eolPage` on the identified rank and on new parents.
  - Describer tests: `DescribedRank.page()` equals the placed step's page.
  - Backfill test: a mock catalogue with two ranks gives both pages, and an unplaceable rank stays null.
- [ ] Step 2: implement, and run the scoped verify.

### Task 6: The `eol` graph domain and TraitBank provider

**Files:**
- Create in `eol-api`:
  - `com/naturalist/authority/eol/EolDomain.java` (`DomainId`, value `"eol"`, `@DomainService`)
  - `com/naturalist/authority/eol/EolPageName.java` (an `EntityName` holding the page id digits; `of(EolPageId)`;
    `pageId()`)
- Modify the traits read port: in `EolTraitQuery.PageTraitsQuery`, add
  `List<EolPageLink> linksOf(Set<EolPageId> pages)` (input-bounded). It returns own page-valued facts, `value_kind = 'P'`
  with predicate kind `ASSOCIATION`, in both directions. `EolPageLink(EolPageId subject, EolTerm predicate,
  EolPageId object, EolTraitName trait)` is a new record. The repository port and the mapper
  (`EolTraitMapper`) get `selectLinksBySubjectPages` and `selectLinksByObjectPages`.
- Leave `eol-traits.sql` alone: the index this task needed, `trait_object_page`, exists since 2026-12-30 as
  `(object_page_id, predicate_id) WHERE object_page_id IS NOT NULL`, and `EolTraitQuery.traits().partners` reads it. Do not
  create it again.
- Modify `kernels/catalog/.../NodeSummary.java`: add `boolean catalogued`. Every provider passes `true`, and the `eol`
  provider passes `false`. `GraphNode.known()` becomes `summary != null && summary.catalogued()`. `GraphView.nodeOf`
  uses the summary's label and kind even when not catalogued, and sets `url` from the linker.
- Create `external-authorities/eol/eol-console/.../EolLinker.java`: an `EntityRefLinker` mapping `EolPageName` to
  `/eol/pages/{id}`.
- Create `apps/management-console/src/main/java/com/naturalist/console/catalog/EolRelations.java`: a package-private
  `@Component implements EntityRelations`, constructed from `EolTraitQuery`, `EolHierarchyQuery`, the three domains'
  `ranksOnPages` reads and their rank→page reads.
  - `resolve(slug)`: `EolPageId.of(slug)` is valid and `byPageId` is present.
  - `relationsTouching(refs)`: catalogue refs map to their pages and `eol` refs to theirs. One `linksOf` call. Partner
    pages map back through `ranksOnPages` (one call per domain). Each fact becomes `Relation(from, predicate.label(),
    to, why, null)`, where `why` is the attribution text as a `Description` at all four depths.
  - The cap: keep every link whose far end is catalogued, then the first **12** uncatalogued far ends by (predicate
    label, canonical name), and count the rest per predicate. The counts travel as `Neighbourhood.more`, a new
    `Map<String, Integer>`, rendered by `GraphView` and the JS as "eat: 333 more not shown". On the neighbour hop
    (`relationsTouching` called with several refs), answer only links whose two ends are both in the asked set.
  - `describe(refs)`: for `eol` refs, one `byPageIds` call; the label is the canonical name, the kind `naturalKind`
    of the taxon's place (insect, plant or other), `catalogued=false`, `focusable=true`.
- Modify `GraphView.naturalKind`: add `"eol"` → `null` (summary kind wins) and `"arachnids"` → `"arachnid"`.

- [ ] Step 1: tests.
  - `EolRelationsTest` (in the app module, with fakes for the queries):
    - `mantis_preysOnSkipper_drawnAsUncatalogued`: `insects/stagmomantis-californica` links `prey on` to
      `eol/183698`.
    - `partnerCatalogued_drawnAsCatalogueRef`
    - `skipper_cap12_restCountedPerPredicate`: 345 eat + 390 flowers gives 12 drawn and the counts.
    - `resolve_pageNotInHierarchy_empty`
  - Mapper IT for `linksOf` in both directions.
  - `GraphControllerWebMvcTest.graph_eolFocus_is200`.
- [ ] Step 2: implement, run the scoped verify, and run the gate.
- [ ] Step 3: live check. `/?focus=insects/stagmomantis-californica` shows the woodland skipper and *Baccharis*.
  Clicking the skipper re-centres on `eol/183698` with 12 partners and "more" counts.
