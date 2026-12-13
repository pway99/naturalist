# Relationship Graph Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A clickable graph on the home page, centred on the Pipevine Swallowtail, showing how insects, plants, compounds and garden programs link across domains, with a four-depth "why" for every link.

**Architecture:** A new catalog port, `EntityRelations`, lets each domain describe the links it owns and summarise its own entries. `RelationshipGraph` in `kernels/catalog` asks every provider once per round and assembles a one-hop `Neighbourhood`. The management console serves the neighbourhood as JSON and embedded in the home page, where vendored Cytoscape.js draws it.

**Tech Stack:** Java 25, Spring Boot 4 / JTE, MyBatis + Postgres, Cytoscape.js (vendored), plain ES modules.

**Spec:** [`docs/plans/2026-12-13-relationship-graph-design.md`](2026-12-13-relationship-graph-design.md). Read it first. The spike in `temp/graph-spike/` (`cytoscape.html`, `shared.js`) is the visual and behavioural reference for Task 8.

## Global Constraints

- CLAUDE.md non-negotiables apply: no `var`, no star imports, typed identifiers, records for value types, no "Service" suffix, Observer for argument checks (`requireNonNull` only in bean constructors), every throw observed first.
- No new Maven dependency and no version literal outside the root pom. Cytoscape is a vendored static file, not a Maven artifact.
- `kernels/catalog` gains a dependency on `field-notes` (for `Description`). Update the DAG line in `CLAUDE.md` to `catalog → framework, identifiers, field-notes`.
- One-hop neighbourhoods are input-bounded: no `PageRequest` on the new set-based read methods.
- New set-based reads are batched. Never call a select per element: the runtime select gate and `NoSelectInIteration` both fail on it.
- Copy is fixed by the spec's "Home page copy" section. Use it word for word. Do not name iNaturalist.
- Depth labels, in order: Wonder, Relationships, How it works, Science (= `preschool`, `elementary`, `secondary`, `university`). Default: Relationships.
- Link labels, exactly: `larva eats`, `adult drinks nectar`, `stores as armour`, `makes`, `protected by`.
- Node kinds, exactly: `insect`, `plant`, `compound`, `garden-program`.
- Default focus: `insects/battus-philenor`.
- Worktree builds pass `-Dmaven.repo.local=<worktree>/temp/m2`.
- Stage changes, but do not commit. Pat commits on request.

## Review Focus

1. **Unknown or malformed `focus` (`/?focus=nope`, `/?focus=plants/`, an unknown domain).** The page falls back to the default focus with status 200, and `/graph` answers 404. Nothing returns 500. Tested in Task 8.
2. **A provider throws.** Its links and summaries are left out, the rest of the graph still renders, and the failure is noticed (as `ReferenceRouting.invokeQuietly` does). Tested in Task 1.
3. **A node no domain describes** (a nectar plant not in the plants catalog). It is drawn as `known: false` with no URL, never dropped. Tested in Tasks 1 and 8.
4. **A higher-rank node is clicked** (Syrphidae). The panel shows it, but the graph does not re-centre (`focusable: false`). `/graph?focus=insects/syrphidae` answers 404. Tested in Tasks 5 and 8.
5. **Description text containing `</script>` or `<`.** The embedded JSON escapes `<` as `<`, so the page cannot break out of the data block. Tested in Task 8.

---

### Task 1: Catalog kernel — `EntityRelations` and `RelationshipGraph`

**Files:**
- Create: `kernels/catalog/src/main/java/com/naturalist/catalog/EntityRelations.java`, `Relation.java`, `NodeSummary.java`, `GraphNode.java`, `Neighbourhood.java`, `RelationshipGraph.java`
- Modify: `kernels/catalog/pom.xml` (add `field-notes`), `CLAUDE.md` (DAG line)
- Test: `kernels/catalog/src/test/java/com/naturalist/catalog/RelationshipGraphTest.java`

**Interfaces — Produces:**
```java
public interface EntityRelations {
    DomainId domain();
    /** This domain's focusable entry named by slug (species, program, compound), or empty. */
    Optional<EntityRef> resolve(String slug);
    /** Links this domain owns with `from` or `to` in refs. For an owned species in refs it also returns
     *  the links its genus and family own, re-sourced to the species with inheritedFrom set. */
    Stream<Relation> relationsTouching(Set<EntityRef> refs);
    /** Summaries for the refs this domain owns. Refs it doesn't own, or doesn't have, are omitted. */
    Stream<NodeSummary> describe(Set<EntityRef> refs);
}
public record Relation(EntityRef from, String label, EntityRef to,
                       @Nullable Description why, @Nullable EntityRef inheritedFrom) implements ValueObject {}
public record NodeSummary(EntityRef ref, String kind, String label, @Nullable String scientificName,
                          @Nullable Description description, boolean focusable) implements ValueObject {}
public record GraphNode(EntityRef ref, @Nullable NodeSummary summary) implements ValueObject {
    public boolean known() { return summary != null; }
}
public record Neighbourhood(EntityRef focus, List<GraphNode> nodes, List<Relation> relations) implements ReadModel {}
public final class RelationshipGraph {
    public static final String GRAPH_FANOUT = "catalog.fanout";
    public RelationshipGraph(List<EntityRelations> providers, Resilience resilience);
    public Optional<EntityRef> resolve(String domainSlug, String slug); // empty: unknown domain, blank, or the provider says empty
    public Neighbourhood around(EntityRef focus);
}
```

`around` algorithm (the tests determine nothing about the order of rounds, so it is fixed here):
1. Round 1: every provider gets `relationsTouching({focus})`. Keep every relation with `inheritedFrom == null`, plus inherited ones whose `from` equals `focus`.
2. The node set is `focus` plus the other end of every kept relation.
3. Round 2: every provider gets `relationsTouching(nodeSet − {focus})`. Keep relations with `inheritedFrom == null` and both ends in the node set.
4. Deduplicate on `(from, label, to)`, round-1 order first.
5. Group the node set by `ref.domain().value()`. Call `describe` once on the provider of each domain. A node with no summary becomes `GraphNode(ref, null)`.
6. Each provider call runs through `resilience.circuitBreaker(GRAPH_FANOUT)` and `timeout(GRAPH_FANOUT)`. A throw is passed to `observer.noticeError(..., Handling.SWALLOWED)`, and that provider contributes nothing.
7. The focus node comes first in `nodes`.

- [ ] **Step 1: Write the failing tests.** Use in-test fake providers, as `ReferenceRoutingTest` does:
  - `around_returnsFocusThenNeighbours_withLinksAmongNeighbours`: insects fake A→P "larva eats"; plants fake P→C "makes". Around A gives nodes `[A, P]` plus C only if A links to C. Add A→C "stores as armour" and assert all three relations come back.
  - `around_dropsInheritedLinks_unlessFromFocus`
  - `around_keepsUndescribedNodes_asUnknown`: `nodes` contains `GraphNode(ref, null)` and `known()` is false.
  - `around_aThrowingProviderIsLeftOut_andTheRestAnswer`
  - `around_dedupesTheSameLinkFromBothRounds`
  - `resolve_unknownDomainOrBlankSlug_isEmpty`
- [ ] **Step 2:** `mvn -Dmaven.repo.local=temp/m2 -pl kernels/catalog test`. Expect a compilation FAIL.
- [ ] **Step 3: Implement the five records and `RelationshipGraph`** per the interfaces and algorithm above. Put invariants on every record (`valueObject`/`notBlank`; `why`, `inheritedFrom`, `scientificName`, `description` and `summary` are nullable).
- [ ] **Step 4:** Rerun. Expect PASS.
- [ ] **Step 5:** Stage.

### Task 2: Insects data — `StageChemistryRole.compounds`

**Files:**
- Modify: `domains/insects/insects-api/src/main/java/com/naturalist/insects/lifestage/StageChemistryRole.java`
- Modify: the 3 construction sites: `insects-api/src/test/.../InsectTest.java:601`, `insects-repository-test/.../InsectLifeStageEntityRepositoryTest.java:91`, `insects-repository-rdbms/.../InsectLifeStageDbo.java:178`
- Modify: `insects-repository-test/src/main/resources/insects/life-stages.json` (the 4 `battus-philenor-*` stages)
- Modify: `insects-repository-rdbms/src/main/resources/schema/insects.sql`, `lifestage/InsectLifeStageMapper.java`, `InsectLifeStageEntityRepositoryRdbms.java`, `InsectLifeStageTransaction.java`
- Create: `insects-repository-rdbms/.../lifestage/InsectLifeStageChemistryCompoundDbo.java`
- Test: `InsectLifeStageEntityRepositoryTest` (the contract), run by the mock test and `InsectLifeStageEntityRepositoryRdbmsIT`

**Interfaces — Produces:** `record StageChemistryRole(Role role, @Nullable String notes, List<CompoundName> compounds)`. `compounds` is never null and is checked with `entityNameCollection(compounds, "compounds")`. JSON property: `"compounds": ["aristolochic-acid-i", "aristolochic-acid-ii"]`.

- [ ] **Step 1: Extend the contract test's round-trip.** The stage written at `InsectLifeStageEntityRepositoryTest:91` carries `List.of(CompoundName.of("aristolochic-acid-i"))`, and the read-back equals it. Add `chemistryRole_compoundsRoundTripInOrder` with two compounds.
- [ ] **Step 2:** Run the mock contract test. Expect a compile FAIL.
- [ ] **Step 3: Add the component, then fix the 3 sites and the JSON.** Also grep for the arity change before building: `grep -rn "StageChemistryRole(" --include='*.java' --include='*.jte' .` Add the table:
  ```sql
  CREATE TABLE insect_life_stage_chemistry_compound (
      life_stage_id BIGINT      NOT NULL REFERENCES insect_life_stage(id),
      ordinal       INTEGER     NOT NULL,
      compound_name VARCHAR(96) NOT NULL,                 -- cross-domain chemistry slug, no FK
      PRIMARY KEY (life_stage_id, ordinal)
  );
  ```
  Mirror the host-plant child rows exactly: a batched select by stage names, insert per ordinal, and delete on update.
- [ ] **Step 4:** Run the mock test, then the rdbms IT against the standing Postgres. Expect PASS for both. Then rerun `apps/test-db-seeder`, because the standing DB is a fixed fixture.
- [ ] **Step 5:** Stage.

### Task 3: Insects reads — set-based life-stage lookups

**Files:**
- Modify: `insects-api/.../lifestage/InsectLifeStageQuery.java`, `LifeStageRepository.java`
- Modify: `insects-repository-test/.../InsectLifeStageEntityRepositoryMock.java`, `insects-core/.../InsectLifeStageEntityQueryImpl.java`, `insects-repository-rdbms/.../InsectLifeStageEntityRepositoryRdbms.java`, `InsectLifeStageMapper.java`
- Test: `InsectLifeStageEntityRepositoryTest` (contract), `InsectLifeStageEntityQueryImplTest`

**Interfaces — Produces** (on `LifeStageEntityQuery`, mirrored as `List<LifeStage> getBy…` on the repository):
```java
LifeStageCollection forParentNames(Set<InsectRankName> parentNames);
LifeStageCollection forPlants(Set<PlantSpeciesName> plants);      // stages naming any of them in hostPlants or nectarSources
LifeStageCollection forCompounds(Set<CompoundName> compounds);    // stages whose chemistryRole names any of them
```
An empty set gives an empty collection without a select. A null set or element is refused through the Observer (`observer().arguments(...).throwWhenInvalid()` in the mock, per the repository-mock rule).

- [ ] **Step 1: Contract tests**, each seeded from `RandomValue`:
  - `getByParentNames_returnsStagesOfEveryNamedParent`
  - `getByPlants_matchesHostPlantsAndNectarSources`
  - `getByCompounds_matchesChemistryRoleCompounds`
  - `getByEmptySet_isEmpty`
  - `getByNullSet_isRefused`
- [ ] **Step 2:** Run them. Expect a compile FAIL.
- [ ] **Step 3: Implement** in the mock (filter), the query impl (delegate plus Observer), and rdbms. Rdbms runs one SQL per method: `parent_name IN`, an `EXISTS` over the host-plant/nectar child tables, and an `EXISTS` over the compound child table. Then reuse the existing child-row assembly.
- [ ] **Step 4:** Mock test, query impl test and rdbms IT all PASS.
- [ ] **Step 5:** Stage.

### Task 4: Plants reads — set-based constituent and program lookups

**Files:**
- Modify: `plants-api/.../phytochemistry/PhytochemicalConstituentQuery.java` and its repository; `plants-api/.../management/PlantProgramQuery.java`, `PlantProgramRepository.java`
- Modify: their mocks (`plants-repository-test`), query impls (`plants-core`) and rdbms repositories/mappers (`plants-repository-rdbms`)
- Test: the constituent and program contract tests in `plants-repository-test`

**Interfaces — Produces:**
```java
// PhytochemicalConstituentQuery
PhytochemicalConstituentCollection forPlantNames(Set<PlantRankName> plantNames);
PhytochemicalConstituentCollection forCompoundNames(Set<CompoundName> compoundNames);
// PlantProgramQuery
PlantProgramCollection forPlantNames(Set<PlantRankName> plantNames);
```
These follow the same empty/null rules as Task 3. A `PlantRankName` set may mix species, genus and family names.

- [ ] **Step 1: Contract tests**, one per method plus empty and null cases. The mixed-rank case is `forPlantNames(Set.of(<species>, <genus>))`, which returns both ranks' rows.
- [ ] **Step 2:** Run them. Expect a FAIL.
- [ ] **Step 3: Implement** mock, impl and rdbms, one SQL each. The rdbms key is `(plant_rank, plant_name)` pairs: follow how `forPlantName` keys today.
- [ ] **Step 4:** PASS, mock and rdbms.
- [ ] **Step 5:** Stage.

### Task 5: `InsectsRelations` provider

**Files:**
- Create: `domains/insects/insects-core/src/main/java/com/naturalist/insects/catalog/InsectsRelations.java` (`@DomainService`, `@Resilient(name = "catalog.fanout")`)
- Test: `domains/insects/insects-core/src/test/java/com/naturalist/insects/catalog/InsectsRelationsTest.java` (wired from the insects test context over the JSON catalog)

**Interfaces:**
- Consumes: Task 1 `EntityRelations`, `Relation`, `NodeSummary`; Task 3 `forParentNames` / `forPlants` / `forCompounds`; `InsectQuery.species()/genera()/families().findByNameSet`.
- Produces: the `EntityRelations` bean for domain `insects`.

Rules:
- **Links:** `LarvaStage.hostPlants` gives `larva eats` (why = the stage's `description`). `AdultStage.nectarSources` gives `adult drinks nectar` (why = the stage's `description`). `chemistryRole.compounds` gives `stores as armour`, one relation per (parent, compound). Its why joins, for each depth, the descriptions of the stages naming that compound, in the order EGG, LARVA, PUPA, ADULT, separated by a single space.
- `from` is `new EntityRef(INSECTS, (EntityName) stage.parentName())`. The target refs use `PlantsDomain` / `ChemistryDomain`.
- **Inheritance:** for species refs, look up genus and family through two batched `findByNameSet` calls. Then call `forParentNames(species ∪ genera ∪ families)` once, and re-source genus- and family-owned relations to the species with `inheritedFrom` set.
- **describe:** species, genus and family. Label = the first English `CommonName`, else the Latin name. A higher rank is labelled `"<common> (<rank> <Latin>)"`, else `"<Rank> <Latin>"` (for example `hoverfly (family Syrphidae)`). Kind `insect`. `focusable` only for species.
- **resolve:** `InsectSpeciesName.of(slug)` through `species().getByName`.

- [ ] **Step 1: Tests, against the real catalog data:**
  - `relationsTouching_swallowtail_hasHostNectarAndArmour`: 1 `larva eats` → `aristolochia-californica`, 6 `adult drinks nectar`, 2 `stores as armour`.
  - `armourWhy_joinsStageDescriptionsInLifeOrder`: the preschool text starts with the egg's preschool text.
  - `relationsTouching_dill_returnsFamilyAndGenusOwners`: froms include `syrphidae` and `chrysoperla`, with `inheritedFrom` null.
  - `describe_familyIsLabelledAndNotFocusable`
  - `resolve_family_isEmpty`
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS, and the select gate is green.
- [ ] **Step 5:** Stage.

### Task 6: `PlantsRelations` and `ChemistryRelations` providers

**Files:**
- Create: `domains/plants/plants-core/src/main/java/com/naturalist/plants/catalog/PlantsRelations.java`, `domains/chemistry/chemistry-core/src/main/java/com/naturalist/chemistry/catalog/ChemistryRelations.java` (both `@DomainService`, `@Resilient(name = "catalog.fanout")`)
- Test: `PlantsRelationsTest`, `ChemistryRelationsTest` beside them

Rules:
- **Plants links:** a constituent gives `makes` from its plant to its compound (why = the constituent's `description`). A program gives `protected by` from its plant to the program (why = the program's `description`). Program refs use `PlantProgramName`.
- **Plants inheritance** works as in Task 5: genus and family come from batched `findByNameSet`, with one `forPlantNames` per entity type.
- **Plants describe:** species and genus/family use kind `plant` and the Task 5 label rules. Programs use kind `garden-program`, label = the slug in sentence case (`Pipevine pesticide exclusion`), and `focusable: true`. **resolve:** species, then program.
- **Chemistry:** `relationsTouching` gives `Stream.empty()`. `describe` covers compounds: label = `commonName`, `scientificName` = formula, `description` null, kind `compound`, focusable. **resolve:** compound.

- [ ] **Step 1: Tests:**
  - `pipevine_makesBothAcids_andIsProtectedByTwoPrograms`
  - `thymol_isMadeByTheGenusThymus`: no thyme species is catalogued, so touching `thymol` returns a `makes` relation whose `from` is the genus ref and whose `inheritedFrom` is null.
  - `compound_reachedFromChemistry_resolvesAndDescribes`
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS.
- [ ] **Step 5:** Stage.

### Task 7: Console wiring and `/graph` endpoint

**Files:**
- Modify: `apps/management-console/src/main/java/com/naturalist/console/catalog/CatalogConfiguration.java` (bean `RelationshipGraph relationshipGraph(List<EntityRelations> providers, Resilience resilience)`; accept an empty list)
- Create: `apps/management-console/src/main/java/com/naturalist/console/graph/GraphController.java`, `GraphView.java` (the JSON shape below, built from a `Neighbourhood` plus `EntityRefLinker`)
- Modify: `SecurityConfiguration.java`: add `"/graph"` to the permitAll list
- Test: `apps/management-console/src/test/java/com/naturalist/console/graph/GraphControllerWebMvcTest.java` (`@SpringBootTest`, the `SearchControllerWebMvcTest` pattern)

**Interfaces — Produces:** `GET /graph?focus=<domain>/<slug>` gives `200 application/json`:
```json
{ "focus": "insects/battus-philenor",
  "nodes": [{ "id": "insects/battus-philenor", "kind": "insect", "label": "Pipevine Swallowtail",
              "scientificName": "…", "description": {"preschool": "…", "elementary": "…", "secondary": "…", "university": "…"},
              "known": true, "focusable": true, "url": "/insects/battus-philenor" }],
  "links": [{ "from": "…", "to": "…", "label": "larva eats", "why": { … } , "inherited": "Syrphidae label or null" }] }
```
`id` = `domain/slug`. `url` comes from `EntityRefLinker.linkFor` and is null when the node is unknown. An unknown or non-focusable focus gives 404. `GraphView.of(Neighbourhood, EntityRefLinker)` is reused by Task 8.

- [ ] **Step 1: Tests:**
  - `graph_swallowtail_anonymous_returnsPipevineAndAcids`
  - `graph_unknownFocus_is404`
  - `graph_familyFocus_is404`
  - `graph_unknownNectarPlant_isKnownFalseWithoutUrl`
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Stage.

### Task 8: Home page — copy, graph, depth switch, link list

**Files:**
- Modify: `apps/management-console/src/main/java/com/naturalist/console/HomeController.java` (`home(@RequestParam(required = false) String focus, Model)`: resolve or fall back to the default; put `graphJson` and `graphView` in the model)
- Modify: `apps/management-console/src/main/jte/home.jte` (copy from the spec, word for word; the order is copy, depth switch, graph + panel, link list, log in / join for visitors, then the shortened About)
- Create: `apps/management-console/src/main/resources/static/js/relationship-graph.js` (port of the spike's `cytoscape.html` + `shared.js`: ring `preset` layout grouped by kind, re-centre fetches `/graph`, `history.pushState`/`popstate`, panel, depth switch stored under `localStorage['naturalist.depth']`, and the link list re-rendered; tapping a non-focusable node selects it without re-centring)
- Create: `apps/management-console/src/main/resources/static/js/vendor/cytoscape/cytoscape.min.js` + `LICENSE`. **Before downloading, ask Pat:** name the file, the source (`cdn.jsdelivr.net/npm/cytoscape@3.30.2/dist/cytoscape.min.js` and the MIT LICENSE from the same package) and the size.
- Modify: `apps/management-console/src/main/resources/static/css/naturalist.css`. Graph, panel and legend styles come from the spike's `style.css`, with the domain colours `#c9822b` / `#4f8a3c` / `#7b5ea7` / `#5b6b7a`. Per the Pico-leak memory, declare `display` and `margin` explicitly on the new list and buttons. **Note:** the main checkout has uncommitted edits to this file. Do not touch the main checkout.
- Test: `apps/management-console/src/test/java/com/naturalist/console/HomeGraphWebMvcTest.java`

The embedded data block is `<script type="application/json" id="graph-data">$unsafe{graphJson}</script>`. Here `graphJson` is the `GraphView` serialised with `<`, `>` and `&` escaped as `<`, `>` and `&`. The server renders the link list in JTE (each end an `<a href="/?focus=…">`), so it works with no JavaScript.

- [ ] **Step 1: Tests:**
  - `home_showsNewCopy`: contains "A virtual lab for naturalists of every age." and "each keep growing", and does not contain "iNaturalist" or "The engineering is the point".
  - `home_defaultFocus_embedsSwallowtailGraph`
  - `home_rendersLinkListWithoutJs`: contains `href="/?focus=plants/aristolochia-californica"`.
  - `home_badFocus_fallsBackTo200`
  - `home_graphJson_escapesAngleBrackets`
  - The existing `HeaderWebMvcTest` home tests still pass.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS.
- [ ] **Step 5: Manual check in the browser.** Run the console after `mvn install` (see the console-run memory). Click the pipevine, then an acid, then a "makes" link. Try all four depths, the back button, Syrphidae from dill, and a phone-width viewport. Compare against the spike screenshots.
- [ ] **Step 6:** Stage.

### Task 9: Gate

- [ ] `mvn -Dmaven.repo.local=temp/m2 verify` for the full reactor (a kernel changed). Expect BUILD SUCCESS.
- [ ] `mvn -Dmaven.repo.local=temp/m2 install -DskipTests && mvn -Dmaven.repo.local=temp/m2 rewrite:run` (no `-q`). Review `git diff`, fix every marker by hand, and rerun only if you edited.
- [ ] Credential grep from CLAUDE.md returns nothing. Version grep returns nothing outside the root pom.
- [ ] Dispatch `observability-reviewer` with checkout, `base: origin/main` and the diff `pin`, after the builds finish. Fix the main-section findings and report the "Existing code" rows to Pat.
- [ ] Report to Pat, with the commit left to him.
