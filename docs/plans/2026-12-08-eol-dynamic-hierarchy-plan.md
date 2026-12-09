# EOL Dynamic Hierarchy Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Model EOL's Dynamic Hierarchy (DH) as its own context in `external-authorities/eol`, load DH 3.2 into a Postgres schema of its own, serve lineage / children / name-with-synonyms reads, and have the running app report a newer DH release in an admin page and in metrics.

**Architecture:** A `hierarchy` sub-package in `eol-api` holds the model and ports. New modules `eol-core` (query impls, release watch), `eol-repository-test` (mocks, seed slice, contracts) and `eol-repository-rdbms` (MyBatis over schema `eol_hierarchy`) follow the arachnids layout. The plain-`main` importer `apps/eol-importer` `COPY`-loads a release into `eol_hierarchy_next` and swaps it in with renames. `eol-client` gains a Zenodo adapter, and management-console gains a daily check, gauges and `/admin/eol-hierarchy`.

**Tech Stack:** Java 25 records, JUnit 5 + AssertJ, MyBatis annotation mappers, Postgres (PgJDBC `CopyManager`), JDK `HttpClient`, JDK `com.sun.net.httpserver` for the adapter test, Micrometer, Spring `@Scheduled`, JTE.

**Spec:** [`docs/plans/2026-12-08-eol-dynamic-hierarchy-design.md`](2026-12-08-eol-dynamic-hierarchy-design.md). Read it before any task; this plan does not repeat its reasoning.

**Templates to copy:** the arachnids genus stack is the shape for every entity here:
`ArachnidGenus` (record), `ArachnidGenusTestEntitySource`, `ArachnidGenusRepositoryMock`,
`ArachnidGenusRepositoryTest` (+ `…MockTest`, `…TestEntitySourceTest`, `…ForeignKeyTest`),
`ArachnidGenusQueryImpl`, `ArachnidQueryImplTest` + `ArachnidsTestContextInternal` (`@Wired`),
`ArachnidGenusEntityRepositoryRdbms` / `…Mapper` / `…Dbo` (`doGetPage` = `LIMIT n+1` + `countInWindow`),
`ArachnidGenusEntityRepositoryRdbmsIT`, `ArachnidsSchemaDriftIT`, `ArachnidGenusSeeder` / `ArachnidsSeeding`.
Use the `test-entity-source`, `entity-repository` and `entity-query` skills for those stacks.

## Global Constraints

- Every class implements exactly one of `NamedEntity`, `Entity`, `Aggregate`, `ReadModel`, `ValueObject`, `BehavioralCollection` (root `CLAUDE.md`).
- No `var`, no star imports, IntelliJ format; no version literal outside the root `pom.xml` `<properties>`.
- Argument checks go through the Observer (`observer().arguments("method", i -> …).throwWhenInvalid()`), one constraint per line; repository mock methods validate too, each with a null-rejection contract test.
- Never name a credential. The importer reads `database-credential` through `FileSecretProvider` and `naturalist.db.url` / `naturalist.db.username` / `naturalist.secrets.directory`, with no defaults, exactly as `DeploymentDbInitializer`.
- `eol-api` depends only on `framework` and `authority`. Repository modules depend only on `eol-api` (+ framework, persistence). No domain api gains `eol-api` in this effort.
- No select inside a loop or a per-element stream op (N+1 gate, `NoSelectInIteration`). `matching` is three selects; lineage is one.
- Schema `eol_hierarchy`; staging `eol_hierarchy_next`; kept-back `eol_hierarchy_previous`. Mappers qualify tables (`eol_hierarchy.taxon`); `schema/eol.sql` names them unqualified and is applied with `search_path` set.
- Seed release: name `dh-3-2`, version `3.2`, Zenodo record `18341714`, md5 `e53a374ec9bfd8377923c4bbc4e92ac8`, 2,551,661 taxa, 2,164,778 synonyms. Zenodo concept record: `13239662`.
- The app never downloads or imports a release. Only `GET https://zenodo.org/api/records/<record>/versions/latest`.
- Git: one task = one PR (ADR-019). Implementers stage only; the controller stops for review, and Pat says "commit".
- Gate per task: `mvn verify -pl <changed modules> -amd`, then `mvn install -DskipTests && mvn rewrite:run` on the changed modules (no `-q`, no trailing command), review the diff, resolve every marker. For any task touching `src/main/java`, dispatch the `observability-reviewer` (checkout, base, pin) after the build finishes.

## Decisions made while planning (deviations from the design text)

1. **Importer IT checks the load by SQL, not through the repositories.** Mappers name `eol_hierarchy.taxon`, so they cannot read a scratch schema. The IT instead compares the promoted scratch schema with the seeded `eol_hierarchy` column by column (`EXCEPT` both ways). The seeder wrote that schema through MyBatis, so this still proves `COPY` and the mapping agree. The design doc already says so.
2. **`load` writes the release row into the staging schema**, so `promote` only renames. Each schema's `release` table holds its own one row; `getCurrent()` reads that row.
3. **The degraded check is noticed with `Handling.SWALLOWED`** (the enum has no `degraded`). The design doc already says so.
4. **The release check is two ports, one impl:** `ReleaseStatusQuery.status()` (the cached answer, for the page and gauges) and `EolReleaseCheckCommand.check()` (calls Zenodo, for the scheduler). No "Service" names.
5. **Gauges are bound in management-console** by a `MeterBinder` over `status()`. The framework `Metric` has counters only, and consoles are adapters. The `check` counter is incremented in `eol-core` through `Metric.counter`.
6. **Test identifiers live in `eol-repository-test`** (`TestEolHierarchyIdentifiers`), because `domains/identifiers-test` cannot see `eol-api`.
7. **Self-referencing FK.** `EolTaxon.parent` is declared as a `ForeignKeyConstraint` on `EolTaxonTestEntitySource` itself. A null parent (Life) is skipped by the framework. The seeder inserts taxa root-first (sorted by depth), not in file order.
8. **Design non-goal "Any console page for the DH"** reads "Any console page for browsing the DH", since the release page is now in scope. The design doc already says so.

## Review Focus

1. **A synonym and its accepted name both match** (`matching("Metazoa")` when "Metazoa" is also some synonym's text): the accepted taxon appears once, `via = ACCEPTED_NAME`. Test in Task 4.
2. **A name typed with diacritics, a rank marker or a subgenus** (`Quercus agrifolia var. oxyadenia`, `Apis (Apis) mellifera`, `Bütschlii`): matches EOL's canonical form. Tests in Task 1 (`matchKey`) and Task 4 (`matching`).
3. **A DH row that breaks a data fact** (bad `taxonID`, `eolID` = `new`, landmark `4`, duplicate page id, a parent that does not exist, a cycle): never silently dropped or loaded; counted in the report, structural failure aborts before promote. Tests in Task 6.
4. **Zenodo answers 500, times out, or returns a title with no version** after an earlier success: verdict `UNKNOWN`, last good `published` and `lastSuccessAt` kept, page still renders. Tests in Task 8 and Task 9.
5. **A connection pooled before `promote`** runs the lineage statement after it: it answers from the new tables. Test in Task 6.

---

### Task 1: The hierarchy model in `eol-api`, and the tightened `EolPageId`

**Files** (all main files under `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/hierarchy/` unless noted):
- Create: `EolTaxonName.java`, `EolSynonymName.java`, `EolReleaseName.java`, `EolRank.java`, `EolLandmark.java`, `EolProvenance.java`, `EolSearchName.java`, `EolTaxon.java`, `EolSynonym.java`, `EolHierarchyRelease.java`, `EolLineage.java`, `EolNameMatch.java`, `package-info.java` (`@NullMarked`, as the other eol packages do)
- Modify: `…/authority/eol/EolPageId.java` (`isValid`)
- Test: `eol-api/src/test/java/com/naturalist/authority/eol/hierarchy/` `EolTaxonNameTest`, `EolSearchNameTest`, `EolLandmarkTest`, `EolTaxonTest`; modify `…/eol/EolPageIdTest.java`

**Interfaces:**
- Produces (every later task uses these exact names):
  - `EolTaxonName extends EntityName` — `static of(String slug)`, `static fromTaxonId(String taxonId)` (refuses anything not `EOL-` + 12 digits, then lowercases), `String taxonId()` (uppercased), `maxLength()` 16.
  - `EolSynonymName` — same shape, prefix `SYN-` / `syn-`.
  - `EolReleaseName extends EntityName` — `of(String)`, `static forVersion(String version)` → `dh-` + version with `.` → `-`, lowercased (`3.2` → `dh-3-2`); max 16.
  - `record EolRank(String value) implements NamedValue<String>` — `of`; any non-blank text, max 32.
  - `record EolLandmark(Integer value) implements NamedValue<Integer>` — `of`; valid only for 1, 2, 3. Javadoc says what each level means (look it up in EOL's DH notes; 3 = most prominent, Life is 3).
  - `record EolProvenance(String datasetId, String source, @Nullable WebAddress furtherInformation) implements ValueObject`.
  - `record EolSearchName(String value) implements NamedValue<String>` — `of`; `String matchKey()`.
  - `record EolTaxon(EolTaxonName name, @Nullable EolTaxonName parent, String scientificName, String canonicalName, @Nullable String authorship, @Nullable EolRank rank, @Nullable EolPageId pageId, @Nullable EolLandmark landmark, EolProvenance provenance) implements NamedEntity<EolTaxonName>`.
  - `record EolSynonym(EolSynonymName name, EolTaxonName acceptedTaxon, String scientificName, String canonicalName, @Nullable String authorship, @Nullable EolRank rank, EolProvenance provenance) implements NamedEntity<EolSynonymName>`.
  - `record EolHierarchyRelease(EolReleaseName name, String version, String zenodoRecord, String archiveMd5, Instant importedAt, long taxonCount, long synonymCount) implements NamedEntity<EolReleaseName>`.
  - `record EolLineage(List<Step> steps) implements ReadModel` with nested `record Step(EolTaxonName taxon, @Nullable EolPageId pageId, String canonicalName, @Nullable EolRank rank, @Nullable EolLandmark landmark)` and `static EolLineage of(List<EolTaxon> rootFirst)`; invariant: `steps` not empty.
  - `record EolNameMatch(EolTaxon accepted, Via via, @Nullable EolSynonym synonym) implements ReadModel`, `enum Via { ACCEPTED_NAME, SYNONYM }`; invariant: `synonym` set iff `via == SYNONYM`.

- [ ] **Step 1: Write the failing tests**

`EolSearchNameTest` (parameterised, input → `matchKey()`):

```java
"Quercus agrifolia var. oxyadenia" -> "quercus agrifolia oxyadenia"
"Quercus agrifolia oxyadenia"      -> "quercus agrifolia oxyadenia"
"Apis (Apis) mellifera"            -> "apis mellifera"
"Bursaria bütschlii"               -> "bursaria butschlii"
"× Pleuriditrichum"                -> "pleuriditrichum"
"x Pleuriditrichum"                -> "pleuriditrichum"
"Rosa 'Peace'"                     -> "rosa peace"
"  Danaus   plexippus  "           -> "danaus plexippus"
"Carex sect. Phacocystis"          -> "carex phacocystis"
"Poa annua subsp. annua"           -> "poa annua annua"
"Galium f. album"                  -> "galium album"
```

plus `matchKey_neverLowercasesWithDefaultLocale` (set `Locale.setDefault(new Locale("tr"))`, `"ILIUM"` → `"ilium"`, restore in `finally`).

`EolTaxonNameTest`: `fromTaxonId("EOL-000001071526").value()` is `"eol-000001071526"`; `.taxonId()` is `"EOL-000001071526"`; `fromTaxonId("EOL-1071526")`, `fromTaxonId("SYN-000000000001")` and `fromTaxonId(null)` throw `InvariantViolationException` naming `taxonId`. Same three cases for `EolSynonymName`. `EolReleaseName.forVersion("3.2").value()` is `"dh-3-2"`.

`EolLandmarkTest`: 1, 2, 3 valid; 0, 4, null invalid.

`EolPageIdTest`: add `"1045608"` valid; `"new"`, `"0"`, `"-5"`, `"12a"`, `""` invalid.

`EolTaxonTest`: a Life-shaped taxon (`parent` null, rank null) passes `invariants()`; blank `canonicalName` fails naming `canonicalName`. `EolNameMatch` with `via = SYNONYM` and null synonym fails; `EolLineage.of(List.of())` fails.

- [ ] **Step 2: Run and see them fail**

Run: `mvn test -pl external-authorities/eol/eol-api`
Expected: compilation fails (types missing).

- [ ] **Step 3: Implement the types listed under Interfaces**

`matchKey()` order: `Normalizer.normalize(NFD)` and strip `\p{M}`; lowercase with `Locale.ROOT`; remove `'`, `"`, `‘`, `’`; remove `×` and a standalone `x` token that precedes a word; remove `\([^)]*\)`; remove the tokens `var.`, `subvar.`, `subsp.`, `ssp.`, `f.`, `forma`, `subf.`, `sect.`, `subsect.`, `ser.`, `subgen.`; collapse whitespace; trim. This method is the only home of the rule (the importer calls it).

`EolPageId.isValid()`: non-blank and matches `[1-9][0-9]*`.

- [ ] **Step 4: Run the tests**

Run: `mvn verify -pl external-authorities/eol/eol-api -amd`
Expected: BUILD SUCCESS (eol-client-mock's fixture page ids are numeric already).

- [ ] **Step 5: Gate and stage**

Run the gate from Global Constraints for `eol-api`; stage. Commit message (when Pat says commit): `EOL hierarchy: the DH model in eol-api`.

### Task 2: The seed slice and its TestEntitySources (new module `eol-repository-test`)

**Files:**
- Create: `external-authorities/eol/eol-repository-test/pom.xml` (copy `arachnids-repository-test/pom.xml`: deps `eol-api`, `framework-test`); add `<module>eol-repository-test</module>` to `external-authorities/eol/pom.xml`.
- Create (package `com.naturalist.authority.eol.hierarchy`, `src/main/java`): `EolTaxonTestEntitySource`, `EolSynonymTestEntitySource`, `EolHierarchyReleaseTestEntitySource`, `TestEolHierarchyIdentifiers`.
- Create: `src/main/resources/eol/eol-taxa.json`, `eol/eol-synonyms.json`, `eol/eol-releases.json`.
- Create: `apps/eol-importer/src/test/python/extract_seed_slice.py` (the module itself arrives in Task 6; the script only needs a home). Run with `python3 -I`, arguments `--taxon-tsv <path> --out <dir>`.
- Test (`src/test/java`): `EolTaxonTestEntitySourceTest`, `EolSynonymTestEntitySourceTest`, `EolHierarchyReleaseTestEntitySourceTest`, `EolTaxonTestEntitySourceForeignKeyTest`, `EolSynonymTestEntitySourceForeignKeyTest`.

**Interfaces:**
- Consumes: Task 1 types.
- Produces: `TestEolHierarchyIdentifiers` with nested holders (arachnids style, `.name` fields): `Taxa.Life`, `Taxa.Metazoa`, `Taxa.Archaeplastida`, `Taxa.Endopterygota`, `Taxa.Hymenoptera`, `Taxa.ApisMellifera`, `Taxa.StagmomantisCalifornica`, `Taxa.DanausPlexippus`, `Taxa.Araneae`, `Taxa.QuercusAgrifolia`, `Taxa.Cystopteridaceae`, `Taxa.Pleuriditrichum` (the nothogenus), `Taxa.WithoutPageId`, `Taxa.HomonymPlant`, `Taxa.HomonymAnimal`, `Taxa.NotFound`; `PageIds.ApisMellifera = EolPageId.of("1045608")`, `PageIds.Metazoa = "1"`, `PageIds.StagmomantisCalifornica = "396549"`, `PageIds.DanausPlexippus = "2682739"`, `PageIds.Araneae = "166"`, `PageIds.QuercusAgrifolia = "1151806"`, `PageIds.Endopterygota = "3016961"`, `PageIds.Life = "2913056"`, `PageIds.NotFound = "999999999"`; `Synonyms.Animalia`, `Synonyms.Plantae`, `Synonyms.NotFound`; `Releases.Dh32`, `Releases.NotFound`.

- [ ] **Step 1: Write the extraction script and run it on 3.2**

It reads `temp/eol-dh/3.2/taxon.tsv` by header name and writes the three JSON files in the TestEntitySource format (look at `arachnid-genera.json`). It selects: the full parent chain to Life (`EOL-000000000001`, page 2913056) of each page id above; up to 4 siblings of each lowest node (for `children`); the synonyms whose `canonicalName` is `Animalia` or `Plantae` and 5 species synonyms of the chosen species; `× Pleuriditrichum` with its chain; Cystopteridaceae with its chain; 2 accepted taxa with blank `eolID` and 1 with `new` (written with no page id); one genus name accepted in both Plantae and Metazoa (suggestion: `Morus`) with both chains. It applies the Task 6 repair rules to `canonicalName` (Cystopteridaceae must read `Cystopteridaceae`; the nothogenus `× Pleuriditrichum`). Release file: the one `dh-3-2` row from Global Constraints, `importedAt` `2026-12-08T00:00:00Z`. Use `json.dump(..., ensure_ascii=False)`. Expected: roughly 150 taxa.

  The same run also writes the importer fixture `apps/eol-importer/src/test/resources/dh-fixture/taxon.tsv`: the same rows as **raw DH lines** (canonical names *unrepaired*, `eolID` `new` kept, `higherClassification` included), with the columns in a shuffled order, plus one hand-written line per importer `Rejection` (Task 6). The JSON and the TSV come from one selection, so Task 6 can compare them.

- [ ] **Step 2: Write the TestEntitySource tests**

Standard `…TestEntitySourceTest` cases (arachnids). Plus:
- `EolTaxonTestEntitySourceTest.everyTaxonButLifeHasAParentInTheFile`
- `EolTaxonTestEntitySourceTest.lifeIsTheOnlyRoot` (exactly one taxon with null parent, and it is `Taxa.Life`)
- `EolTaxonTestEntitySourceTest.pageIdsAreUnique`
- `EolSynonymTestEntitySourceTest.animaliaPointsToMetazoa` (`acceptedTaxon` equals `Taxa.Metazoa.name`)
- ForeignKey tests: inserting a taxon whose parent is `Taxa.NotFound.name` and a synonym whose accepted taxon is `Taxa.NotFound.name` each throw `ForeignKeyConstraintException`.

- [ ] **Step 3: Implement the three sources**

`loadFile("eol/eol-taxa.json")` etc. `EolTaxonTestEntitySource.foreignKeyConstraints()` = `ForeignKeyConstraint.of("parent", EolTaxon::parent, EolTaxonTestEntitySource.class)`; synonyms: `("acceptedTaxon", EolSynonym::acceptedTaxon, EolTaxonTestEntitySource.class)`. Unique constraint on taxa: `pageId`.

- [ ] **Step 4: Run** `mvn verify -pl external-authorities/eol/eol-repository-test -am` → BUILD SUCCESS.

- [ ] **Step 5: Gate and stage.** Message: `EOL hierarchy: the DH 3.2 seed slice`.

### Task 3: Repositories, mocks and contract tests

**Files:**
- Create: `eol-api/…/hierarchy/EolHierarchyRepository.java` (package-private class, nested `protected interface`s, as `ArachnidRepository`).
- Create in `eol-repository-test/src/main/java/…/hierarchy/`: `EolTaxonRepositoryMock`, `EolSynonymRepositoryMock`, `EolHierarchyReleaseRepositoryMock` (`@MockDomainService`, extend `AbstractTestEntityRepository`), and contracts `EolTaxonRepositoryTest`, `EolSynonymRepositoryTest`, `EolHierarchyReleaseRepositoryTest` (extend `EntityRepositoryTest`).
- Test: `eol-repository-test/src/test/java/…/hierarchy/` `EolTaxonRepositoryMockTest`, `EolSynonymRepositoryMockTest`, `EolHierarchyReleaseRepositoryMockTest`.

**Interfaces:**
- Produces:

```java
interface TaxonRepository extends EntityRepository<EolTaxonName, EolTaxon> {
    Optional<EolTaxon> getByPageId(EolPageId pageId);
    List<EolTaxon> getByPageIds(Set<EolPageId> pageIds);
    List<EolTaxon> getLineage(EolTaxonName name);          // root first; empty when not found
    List<EolTaxon> getLineageByPageId(EolPageId pageId);   // root first; empty when not found
    Page<EolTaxon> getChildren(EolTaxonName parent, PageRequest request); // by canonicalName, then name
    List<EolTaxon> getBySearchName(EolSearchName name, @Nullable EolRank rank);
}
interface SynonymRepository extends EntityRepository<EolSynonymName, EolSynonym> {
    List<EolSynonym> getBySearchName(EolSearchName name, @Nullable EolRank rank);
    Page<EolSynonym> getByAcceptedTaxon(EolTaxonName accepted, PageRequest request); // by canonicalName
}
interface ReleaseRepository extends EntityRepository<EolReleaseName, EolHierarchyRelease> {
    Optional<EolHierarchyRelease> getCurrent(); // the most recent importedAt; empty when none
}
```

`getBySearchName` compares `name.matchKey()` with `EolSearchName.of(entity.canonicalName()).matchKey()`; a non-null `rank` must equal the entity's rank.

- [ ] **Step 1: Write the contract tests** (default methods; the inherited `EntityRepositoryTest` cases come free). Per method: null rejection naming the argument, not-found, expected result. The expected results:
  - `getByPageId_apisMellifera` → `Taxa.ApisMellifera.name`
  - `getByPageIds_skipsUnknown` (`{ApisMellifera, NotFound}`) → one taxon
  - `getLineage_apisMellifera_isRootFirst`: first step `Taxa.Life.name`, last `Taxa.ApisMellifera.name`, contains `Taxa.Hymenoptera.name`, every element's parent is the element before it.
  - `getLineageByPageId_matchesGetLineage` for `PageIds.ApisMellifera`
  - `getLineage_ofLife_isLifeAlone`; `getLineage_notFound_isEmpty`
  - `getLineage_passesThroughUnrankedAndPageless` (Stagmomantis chain contains `Taxa.Endopterygota.name`)
  - `getChildren_pagesInCanonicalOrder` (`PageRequest.of(0, 2)` of a node with ≥ 3 children in the slice: 2 items, `hasNext()`; page 1 continues in order)
  - `getBySearchName_rankMarkerAndDiacriticsMatch` (`"Danaus  plexippus"` finds it); `getBySearchName_homonym_returnsBoth` (`Morus`, rank `genus`) → 2; `getBySearchName_rankFilters` (`Morus`, rank `species`) → 0
  - synonyms: `getBySearchName_animalia` → `Synonyms.Animalia.name`; `getByAcceptedTaxon_metazoa` contains `Synonyms.Animalia.name`
  - release: `getCurrent_isDh32`
  - `newEntity()` for taxa: parent `Taxa.Metazoa.name`, a fresh `eol-9…` name, `pageId` null; `ghostEntity()` with an unknown parent.

- [ ] **Step 2: Run them** (`…MockTest` classes) → fail (mocks missing).
- [ ] **Step 3: Implement the mocks.** Lineage in the mock walks the in-memory parent map (`entityStream()` collected once into a `Map`), stopping after 200 steps with `IllegalStateException`. Each method starts with `observer().arguments(...).throwWhenInvalid()`; `rank` is nullable, so it is not constrained.
- [ ] **Step 4: Run** `mvn verify -pl external-authorities/eol/eol-repository-test -am` → BUILD SUCCESS.
- [ ] **Step 5: Gate, observability review, stage.** Message: `EOL hierarchy: repositories and their contracts`.

### Task 4: Queries and their impls (new module `eol-core`)

**Files:**
- Create: `eol-api/…/hierarchy/EolHierarchyQuery.java` (public namespace interface), `EolHierarchyEntityCollections.java` (`TaxonCollection`, `SynonymCollection`, `ReleaseCollection`, `NameMatchCollection`, each with `of` / `empty`).
- Create: `external-authorities/eol/eol-core/pom.xml` (copy `arachnids-core`; deps `eol-api`; test deps `eol-repository-test`, `framework-test`); register the module.
- Create in `eol-core/src/main/java/…/hierarchy/`: `EolHierarchyQueryImpl`, `EolTaxonQueryImpl`, `EolSynonymQueryImpl`, `EolReleaseQueryImpl` (`@DomainService`, extend `AbstractEntityQuery`).
- Test: `eol-core/src/test/java/…/hierarchy/EolHierarchyQueryImplTest.java`, `EolHierarchyTestContextInternal.java`.

**Interfaces:**
- Consumes: Task 3 repositories.
- Produces:

```java
public interface EolHierarchyQuery {
    TaxonQuery taxa();
    SynonymQuery synonyms();
    ReleaseQuery releases();
    interface TaxonQuery extends EntityQuery<EolTaxonName, EolTaxon, TaxonCollection> {
        Optional<EolTaxon> byPageId(EolPageId pageId);
        TaxonCollection byPageIds(Set<EolPageId> pageIds);
        Optional<EolLineage> lineage(EolPageId pageId);
        Optional<EolLineage> lineage(EolTaxonName name);
        Page<EolTaxon> children(EolTaxonName parent, PageRequest request);
        Page<EolTaxon> children(EolPageId parent, PageRequest request); // empty page when not found
        NameMatchCollection matching(EolSearchName name, @Nullable EolRank rank);
    }
    interface SynonymQuery extends EntityQuery<EolSynonymName, EolSynonym, SynonymCollection> {
        Page<EolSynonym> forTaxon(EolTaxonName taxon, PageRequest request);
    }
    interface ReleaseQuery extends EntityQuery<EolReleaseName, EolHierarchyRelease, ReleaseCollection> {
        Optional<EolHierarchyRelease> current();
    }
}
```

`EolTaxonQueryImpl` takes `TaxonRepository` and `SynonymRepository`. `matching` = `taxa.getBySearchName` (select 1), `synonyms.getBySearchName` (select 2), `taxa.getByEntityNameSet(acceptedTaxa of those synonyms, minus those already matched)` (select 3; skipped when the set is empty). Result: accepted-name matches first (sorted by canonicalName, then name), then synonym matches, each accepted taxon once.

- [ ] **Step 1: Write `EolHierarchyQueryImplTest`** (`@RegisterExtension NaturalistTestExtension`, `@Wired EolHierarchyQuery query`):
  - `lineage_byPageId_apisMellifera_rootFirst` (first step canonicalName `Life`, last pageId `1045608`)
  - `lineage_byPageId_notFound_isEmpty`; `lineage_rejectsNull` (message names `pageId`)
  - `children_byPageId_ofUnknownPage_isEmptyPage`
  - `matching_animalia_reachesMetazoaViaSynonym` (one match, `via` `SYNONYM`, `synonym.name()` `Synonyms.Animalia.name`, `accepted.name()` `Taxa.Metazoa.name`)
  - `matching_metazoa_isAcceptedName` (`via` `ACCEPTED_NAME`, synonym null)
  - `matching_acceptedAndSynonymBothMatch_listsTaxonOnce` (Review Focus 1: the slice's species synonym whose canonical text equals an accepted name, or a synonym of `Morus`; assert distinct accepted names and `ACCEPTED_NAME` wins)
  - `matching_withRankMarker_findsVariety` (Review Focus 2: `"Quercus agrifolia var. oxyadenia"` if the slice holds the variety, else the species written with a subgenus)
  - `matching_homonym_returnsBothKingdoms`
  - `matching_isThreeSelectsAtMost` (the select gate passes; nothing extra to assert beyond the extension being armed)
  - `forTaxon_metazoa_pagesSynonyms`; `current_isDh32`
- [ ] **Step 2: Run** `mvn test -pl external-authorities/eol/eol-core -am` → fails.
- [ ] **Step 3: Implement** the impls. Every public method starts with the Observer check.
- [ ] **Step 4: Run** → BUILD SUCCESS.
- [ ] **Step 5: Gate, observability review, stage.** Message: `EOL hierarchy: lineage, children and name matching queries`.

### Task 5: Postgres storage (new module `eol-repository-rdbms`), seeder and deployment initializer

**Files:**
- Create: `external-authorities/eol/eol-repository-rdbms/pom.xml` (copy `arachnids-repository-rdbms`), register the module.
- Create: `src/main/resources/schema/eol.sql` — tables `taxon`, `synonym`, `release` exactly as the design's Storage section; unqualified names; starts with `DROP TABLE IF EXISTS` lines (`withoutDrops` strips them for deployments). Indexes: `taxon(parent_id)`, `taxon(match_key)`, `synonym(accepted_id)`, `synonym(match_key)`, unique `taxon(page_id) WHERE page_id IS NOT NULL`.
- Create in `src/main/java/…/hierarchy/`: `EolTaxonDbo`, `EolSynonymDbo`, `EolHierarchyReleaseDbo` (with `DboSchema`), `EolTaxonMapper`, `EolSynonymMapper`, `EolHierarchyReleaseMapper` (`@Mapper`, tables `eol_hierarchy.taxon` etc.), `EolTaxonEntityRepositoryRdbms`, `EolSynonymEntityRepositoryRdbms`, `EolHierarchyReleaseEntityRepositoryRdbms` (`@DomainService`, extend `AbstractEntityRepository`).
- Create: `apps/test-db-seeder/src/main/java/com/naturalist/authority/eol/hierarchy/EolTaxonSeeder.java`, `EolSynonymSeeder.java`, `EolHierarchyReleaseSeeder.java`; `apps/test-db-seeder/src/main/java/com/naturalist/seeder/EolSeeding.java`.
- Modify: `TestDbSeeder.java` (`only.contains("eol")` line before `CatalogSeeding`), `Seeding.java` (add `applySchema(DataSource, String resource, String schemaName)`: `CREATE SCHEMA IF NOT EXISTS`, `SET search_path TO <schema>`, apply, reset to `public`), `DeploymentDbInitializer.java`, `apps/test-db-seeder/pom.xml` (deps `eol-repository-rdbms`, `eol-repository-test`).
- Test: `src/test/java/…/hierarchy/` `EolTaxonEntityRepositoryRdbmsIT`, `EolSynonymEntityRepositoryRdbmsIT`, `EolHierarchyReleaseEntityRepositoryRdbmsIT` (each `implements` its Task 3 contract, `RdbmsTestExtension.shared()`), `EolSchemaDriftIT`, `EolTaxonLineageSelectCountIT`.

**Interfaces:**
- Consumes: Task 3 contracts; `EolSearchName.matchKey()` (the repository computes `match_key` on insert; the importer computes the same in Java).
- Produces: `schema/eol.sql` on the classpath of `eol-repository-rdbms` (Task 6 applies it); `Seeding.applySchema(DataSource, String, String)`.

- [ ] **Step 1: Write the ITs.** The three contract ITs; `EolSchemaDriftIT` copies `ArachnidsSchemaDriftIT` with `SCRATCH = "eol_drift_check"`, `schema/eol.sql`, `discover("com.naturalist.authority.eol.hierarchy")`. `EolTaxonLineageSelectCountIT.lineage_isOneSelect` and `children_isAtMostTwoSelects` (count through the persistence-test select recorder used by `RdbmsTestExtension`).
- [ ] **Step 2: Seed the standing DB and run the ITs to see them fail.**
  Run: `mvn install -DskipTests -pl apps/test-db-seeder -am` then the seeder with `--only eol` (as `apps/test-db-seeder/README` says), then `mvn verify -pl external-authorities/eol/eol-repository-rdbms`. Expected: compilation errors, then failures, until Step 3.
- [ ] **Step 3: Implement** DBOs, mappers and repositories. Lineage mapper SQL:

```sql
WITH RECURSIVE up(id, parent_id, depth) AS (
    SELECT id, parent_id, 0 FROM eol_hierarchy.taxon WHERE taxon_id = #{name}   -- or page_id = #{pageId}
  UNION ALL
    SELECT t.id, t.parent_id, up.depth + 1
    FROM eol_hierarchy.taxon t JOIN up ON t.id = up.parent_id
    WHERE up.depth < 200
)
SELECT <columns> FROM up JOIN eol_hierarchy.taxon t ON t.id = up.id
LEFT JOIN eol_hierarchy.taxon p ON p.id = t.parent_id
ORDER BY up.depth DESC
```

`parent` is read back as `p.taxon_id`; `accepted_id` likewise by join. Inserts resolve `parent_id` / `accepted_id` by nested select (zero rows → `EntityNotFoundException`, as arachnids). `getCurrent()` = `ORDER BY imported_at DESC LIMIT 1`.

  `EolSeeding.seed`: `Seeding.applySchema(dataSource, "schema/eol.sql", "eol_hierarchy")`, then taxa sorted root-first (depth from the in-memory parent map), synonyms, release. `DeploymentDbInitializer`: after the `SCHEMAS` loop, create schema `eol_hierarchy` and apply `eol.sql` under that `search_path` (no data loaded); extend `drift` to build the expected `eol` tables in a second scratch schema and compare with `table_schema = 'eol_hierarchy'`; add a test for that drift (there is an existing initializer test: extend it).
- [ ] **Step 4: Run** `mvn verify -pl external-authorities/eol/eol-repository-rdbms,apps/test-db-seeder -am` → BUILD SUCCESS. Then confirm the standing DB still passes its checksum diff (memory: standing test DB is a fixed fixture; `public` must be unchanged).
- [ ] **Step 5: Gate, observability review, stage.** Message: `EOL hierarchy: Postgres schema eol_hierarchy`.

### Task 6: The importer (`apps/eol-importer`)

**Files:**
- Create: `apps/eol-importer/pom.xml` (plain jar with `exec`/shade main as `test-db-seeder` does; deps `eol-api`, `eol-repository-rdbms` for `schema/eol.sql`, `persistence`, `framework`, PgJDBC, HikariCP; test deps `persistence-test`, `eol-repository-test`); add to `apps/pom.xml` and the apps table in `apps/CLAUDE.md`.
- Create in `src/main/java/com/naturalist/eol/importer/`:
  - `EolImporter` — `main(String[] args)`: commands `load`, `promote`, `drop-previous`, `rollback`; options `--archive`, `--version`, `--zenodo-record`, `--md5`, `--schema` (default `eol_hierarchy`), `--report-dir` (default `temp/eol-import`).
  - `ImportSchemas` — `record ImportSchemas(String live)` with `next()` = live + `_next`, `previous()` = live + `_previous`; refuses names that are not `[a-z_][a-z0-9_]*`.
  - `DhArchive` — opens a `.zip` (entry `taxon.tsv`, any directory) or a directory; `String md5()` over the zip bytes; `Reader taxa()`.
  - `DhColumns` — maps the header by name. Required: `taxonID`, `acceptedNameUsageID`, `parentNameUsageID`, `scientificName`, `canonicalName`, `taxonRank`, `taxonomicStatus`, `datasetID`, `source`, `furtherInformationURL`, `eolID`, `Landmark`; authorship is `scientificNameAuthorship`, or `authority` in older releases. Missing → `IllegalArgumentException` naming every missing column. `higherClassification` is ignored.
  - `CanonicalNameRepair` — `static Repaired repair(String scientificName, String canonicalName, @Nullable String authorship)`, `record Repaired(String canonicalName, @Nullable Rule rule)`, `enum Rule { HYBRID_SIGN, PARENTHESISED_AUTHOR }` (rules exactly as the design).
  - `DhRowCheck` — `static Checked check(DhRow row)` returning accepted, synonym, or rejected with `enum Rejection { BAD_TAXON_ID, UNKNOWN_STATUS, ACCEPTED_WITHOUT_PARENT, SYNONYM_WITHOUT_ACCEPTED, SYNONYM_WITH_PARENT, BAD_PAGE_ID, BAD_LANDMARK, BLANK_NAME }`; `eolID` blank or `new` → no page id, not a rejection.
  - `StagingLoad` — `COPY` (`CopyManager`) into unkeyed staging tables in `next`, then the keyed insert by join, then indexes; streams, never holds the file.
  - `StructureChecks` — returns a list of failures: root count ≠ 1; dangling parent; dangling accepted; a lineage longer than 200 (cycle); duplicate page id.
  - `ImportReport` — writes `<report-dir>/<version>-report.md`: counts by status and rank, both repair counts, accepted taxa without page id, rejections by reason with the first 5 rows each, and the diff against `live` when it exists (page ids lost / changed / new; taxa re-parented by parent page id; canonical names changed on the same page id).
  - `Promotion` — `promote`, `dropPrevious`, `rollback`, each one transaction.
- Test (`src/test/java/…/importer/`): `CanonicalNameRepairTest`, `DhColumnsTest`, `DhRowCheckTest`, `EolImporterIT`; fixture `src/test/resources/dh-fixture/taxon.tsv`.

**Interfaces:**
- Consumes: `EolSearchName.matchKey()`, `EolTaxonName.fromTaxonId`, `EolPageId.isValid`, `EolLandmark`, `schema/eol.sql`, `FileSecretProvider`.
- Produces: the CLI the design shows, plus `rollback` (it is the same renames reversed).

- [ ] **Step 1: Write the unit tests.**
  - `CanonicalNameRepairTest`: (`× Pleuriditrichum …`, `Pleuriditrichum`, null) → `× Pleuriditrichum`, `HYBRID_SIGN`; (`Cystopteridaceae (Payer) Shmakov`, `Payer`, `(Payer) Shmakov`) → `Cystopteridaceae`, `PARENTHESISED_AUTHOR`; (`Quercus agrifolia var. oxyadenia (Torr.) J.T.Howell`, `Quercus agrifolia oxyadenia`, `(Torr.) J.T.Howell`) → unchanged, rule null; (`Bursaria bütschlii`, `Bursaria butschlii`, null) → unchanged.
  - `DhColumnsTest`: a shuffled 3.2 header maps every column; a header with `authority` instead of `scientificNameAuthorship` maps; a header missing `eolID` and `Landmark` throws naming both.
  - `DhRowCheckTest`: one case per `Rejection`, plus `eolID` `new` and blank → accepted with no page id; the root row (`EOL-000000000001`, no parent) accepted.
- [ ] **Step 2: Write `EolImporterIT`** on the standing test DB (seeded with `--only eol` from Task 5, so `eol_hierarchy` holds the slice), base schema `eol_it_<8 random lowercase letters>`, all three schemas dropped in `finally`. The fixture is Task 2's `dh-fixture/taxon.tsv` (raw rows, shuffled columns, one row per `Rejection`); the `EXCEPT` includes `canonical_name` and `match_key`, so it proves the repair rules and `matchKey()` agree with what the seeder stored:
  - `load_thenPromote_matchesTheSeededSchema`: after `load` + `promote`, `SELECT <all columns but id> FROM <it>.taxon EXCEPT SELECT … FROM eol_hierarchy.taxon` is empty both ways (parent compared as the parent's `taxon_id`), same for `synonym`; the release row reads `3.2`, `18341714`.
  - `load_countsEveryRejection`: the report lists each `Rejection` once, and the accepted+synonym+rejected counts equal the fixture's row count.
  - `load_refusesAWrongMd5` and `load_refusesACycle` (a second fixture with two taxa parenting each other): nothing created in `<it>` (only `_next` may remain), exit with a failure.
  - `promote_pooledConnectionSeesTheNewTables` (Review Focus 5): open a Hikari connection, prepare the lineage CTE against `<it>` (qualified), execute once; `load` a second fixture where one species has a different parent; `promote`; execute the same prepared statement on the same connection; the new parent comes back.
  - `rollback_restoresThePreviousRelease` and `dropPrevious_removesIt`.
- [ ] **Step 3: Run** `mvn verify -pl apps/eol-importer -am` → fails.
- [ ] **Step 4: Implement** the classes above. Count rejections and phases through the Observer (`Metric.counter("eol.import.rejected").tag("reason", …)`); log progress every 500k rows. Staging tables `UNLOGGED` (builder's call per design).
- [ ] **Step 5: Run** → BUILD SUCCESS.
- [ ] **Step 6: Gate, observability review, stage.** Message: `EOL hierarchy: the DH importer`.

### Task 7: App wiring, `mock-data` doubles and the docs

**Files:**
- Modify: `apps/management-console/pom.xml` — deps `eol-core`, `eol-repository-rdbms`; test dep `eol-repository-test`; add `com.naturalist:eol-repository-rdbms` to `classpathDependencyExcludes`.
- Modify: `MockPersistenceWiringTest` (if it lists modules) so the eol mocks are asserted like the others.
- Modify: root `CLAUDE.md` (module layout: `external-authorities/eol/…`; DAG lines from the design's "Module and DAG changes"; rule-1 "who uses what" unchanged), `apps/CLAUDE.md` (members table).
- Create: `external-authorities/eol/CLAUDE.md` — vocabulary (taxon, synonym, page id, landmark, release), the data facts list from the design's Constraints, the repair rules, the schema-swap lifecycle, and "never switch `ExternalAuthority.lookup` to the DH before the real client lands (PL-13)".
- Test: a `@SpringBootTest` already present (`ConsoleApplicationTests` or equivalent) must start with `EolHierarchyQuery` injectable under `mock-data`; add `EolHierarchyWiringTest` asserting `query.taxa().byPageId(PageIds.ApisMellifera)` is present.

- [ ] **Step 1: Write `EolHierarchyWiringTest`** → fails (no bean).
- [ ] **Step 2: Add the dependencies and excludes** → passes.
- [ ] **Step 3: Run** `mvn verify -pl apps/management-console -am` and `PackagedJarIT` → BUILD SUCCESS. Start the console against the seeded DB (`spring-boot:run` after `mvn install`) and confirm startup.
- [ ] **Step 4: Gate, stage.** Message: `EOL hierarchy: wire into the console`.

### Task 8: Release watch — model, ports, Zenodo adapter

**Files:**
- Create in `eol-api/…/hierarchy/`: `PublishedRelease.java`, `EolReleaseStatus.java`, `EolHierarchyPublications.java`, `EolReleaseCheckCommand.java`, and `ReleaseStatusQuery` nested in `EolHierarchyQuery` (`releaseStatus()` accessor).
- Create in `eol-core/…/hierarchy/`: `ReleaseWatch.java` (`@DomainService`, implements both ports), `DhVersions.java` (parse + compare).
- Create in `eol-client/src/main/java/com/naturalist/authority/eol/`: `ZenodoHierarchyPublications.java`, `ZenodoRecordReader.java`.
- Create in `eol-client-mock/src/main/java/com/naturalist/authority/eol/`: `EolHierarchyPublicationsMock.java` (`@MockDomainService`), resource `eol/zenodo-latest-18341714.json`.
- Create: `eol-client/src/test/resources/eol/zenodo-versions-latest-18341714.json` (captured verbatim with `curl -s https://zenodo.org/api/records/18341714/versions/latest`), `zenodo-record-17297786-variant.json` (the "3.1 with higher classification" record), `zenodo-record-13239663-test.json` (title without a version); add three rows to `eol-client/src/test/resources/eol/README.md`.
- Modify: `deploy/egress-proxy/squid.conf.template` (`zenodo.org` on the `https_hosts` line), `docs/adr/ADR-029-egress-allowlist.md` (host table row `zenodo.org | 443 | ZenodoHierarchyPublications`), `deploy/egress-proxy/probe.sh` (an `expect 200 … CONNECT zenodo.org:443` line beside the model API one), `check.sh` if it lists hosts.
- Test: `eol-core/…/ReleaseWatchTest.java`, `DhVersionsTest.java`; `eol-client/…/ZenodoRecordReaderTest.java`, `ZenodoHierarchyPublicationsTest.java`.

**Interfaces:**

```java
public record PublishedRelease(String zenodoRecord, String title, @Nullable String version, LocalDate published,
                               String archiveName, String archiveMd5, long archiveSize) implements ValueObject { }
public record EolReleaseStatus(@Nullable EolHierarchyRelease live, @Nullable PublishedRelease published,
                               Verdict verdict, Instant checkedAt, @Nullable Instant lastSuccessAt) implements ReadModel {
    public enum Verdict { CURRENT, NEW_UPLOAD, NEWER_VERSION, NOT_IMPORTED, UNKNOWN }
    public static EolReleaseStatus notYetChecked(Instant now); // verdict UNKNOWN, all nullable fields null
}
public interface EolHierarchyPublications { PublishedRelease latest(String zenodoRecord); } // throws on failure
public interface EolReleaseCheckCommand { EolReleaseStatus check(); }
interface ReleaseStatusQuery { EolReleaseStatus status(); } // nested in EolHierarchyQuery; never calls Zenodo
final class DhVersions { static @Nullable String parse(String title); static int compare(String a, String b); }
```

`ReleaseWatch(ReleaseRepository, EolHierarchyPublications, Clock)`. `check()`: read `getCurrent()`; ask `latest(live == null ? "13239662" : live.zenodoRecord())`; verdict: no live → `NOT_IMPORTED`; same record → `CURRENT`; version null → `UNKNOWN`; `compare(published, live) > 0` → `NEWER_VERSION`; else `NEW_UPLOAD`. Any `RuntimeException` from the feed → `observer.noticeError("check", "latest", e, Handling.SWALLOWED)`, verdict `UNKNOWN`, keep the previous `published` and `lastSuccessAt`. Counter `eol.hierarchy.release.check` tagged `outcome` `ok` / `failed`. The last status is held in a `volatile` field; `status()` returns it (`notYetChecked` before the first check).

`DhVersions.parse`: `version (\d+(?:\.\d+)*)` in the title, case-insensitive; `compare` numerically per segment (`3.10` > `3.2`).

`ZenodoHierarchyPublications`: JDK `HttpClient` (default proxy selector, so `https.proxyHost` applies), connect timeout 5 s, request timeout 10 s, no retry (the next scheduled run retries); base URL a constructor parameter (`https://zenodo.org`) so the test can point at localhost. Non-200 → `IllegalStateException` with the status. `ZenodoRecordReader.read(String json)` takes `id`, `metadata.title`, `metadata.publication_date`, and the first `files[]` entry's `key`, `size`, `checksum` minus the `md5:` prefix.

- [ ] **Step 1: Capture the three Zenodo responses** with `curl` into the fixtures (public, no auth).
- [ ] **Step 2: Write the tests.**
  - `DhVersionsTest`: `parse("EOL Dynamic Hierarchy version 3.2")` = `3.2`; `"… version 3.1 with higher classification"` = `3.1`; `"EOL Dynamic Hierarchy: DH223test.zip"` = null; `compare("3.10","3.2") > 0`; `compare("3.2","3.2") == 0`; `compare("2.2.6","3") < 0`.
  - `ZenodoRecordReaderTest`: the 18341714 fixture reads `18341714`, version `3.2`, `2026-01-22`, `eolDH32a.zip`, `e53a374ec9bfd8377923c4bbc4e92ac8`, `200936409`.
  - `ZenodoHierarchyPublicationsTest` (JDK `HttpServer` on port 0): serves the fixture at `/api/records/18341714/versions/latest` → reads it; serves 500 → throws; sleeps past the request timeout (shorten via a package-private constructor) → throws.
  - `ReleaseWatchTest` (fake feed, fixed `Clock`): `checkBeforeAnyImport_isNotImported_andAsksTheConceptRecord`; `sameRecord_isCurrent`; `sameVersionOtherRecord_isNewUpload`; `higherVersion_isNewerVersion`; `titleWithoutVersion_isUnknown`; `failureAfterSuccess_keepsLastPublishedAndLastSuccess` (Review Focus 4); `status_beforeFirstCheck_isNotYetChecked`; `status_neverCallsTheFeed`.
- [ ] **Step 3: Run** `mvn test -pl external-authorities/eol/eol-core,external-authorities/eol/eol-client -am` → fails.
- [ ] **Step 4: Implement.**
- [ ] **Step 5: Run** → BUILD SUCCESS. Run `deploy/egress-proxy/probe.sh` locally if the proxy stack is up; otherwise note it for the VM check (ADR-029 already owes one).
- [ ] **Step 6: Gate, observability review, stage.** Message: `EOL hierarchy: watch Zenodo for a newer DH release`.

### Task 9: Release watch in the console — schedule, gauges, admin page

**Files:**
- Create in `apps/management-console/src/main/java/com/naturalist/console/eol/`: `EolReleaseCheckJob.java`, `EolReleaseMetrics.java` (`MeterBinder`), `AdminEolHierarchyController.java`.
- Create: `src/main/jte/admin/eol-hierarchy.jte`; modify `src/main/jte/admin/nav.jte` (link "EOL Hierarchy", `current` `eol-hierarchy`).
- Test: `src/test/java/com/naturalist/console/eol/EolReleaseCheckJobTest.java`, `EolReleaseMetricsTest.java`, `src/test/java/com/naturalist/console/admin/AdminEolHierarchyControllerWebMvcTest.java`; extend `AdminSecurityWebMvcTest` with the new path.

**Interfaces:**
- Consumes: `EolReleaseCheckCommand.check()`, `EolHierarchyQuery.releaseStatus().status()`.
- Produces:
  - `EolReleaseCheckJob`: `@EventListener(ApplicationReadyEvent.class)` and `@Scheduled(cron = "${naturalist.eol.release-check-cron:0 23 4 * * *}")`, both calling `check()`; it never throws (the command already degrades; wrap anyway with `noticeError(..., Handling.SWALLOWED)` for anything unexpected).
  - Gauges from `EolReleaseMetrics.bindTo`: `eol.hierarchy.release.newer` (1 iff `NEWER_VERSION`), `eol.hierarchy.release.upload` (1 iff `NEW_UPLOAD`), `eol.hierarchy.release.last_success` (epoch seconds, `NaN` before the first success), `eol.hierarchy.release.live` (1, tags `version`, `zenodo_record`; registered on first status with a live release; tags `none` before an import).
  - `GET /admin/eol-hierarchy` → template `admin/eol-hierarchy` with the `EolReleaseStatus`.

- [ ] **Step 1: Write the tests.**
  - `EolReleaseMetricsTest` (`SimpleMeterRegistry`, a stub query): `newerVersion_setsNewerGauge`, `newUpload_setsUploadGauge`, `beforeAnyCheck_lastSuccessIsNaN`.
  - `EolReleaseCheckJobTest`: a command that throws → the job returns normally.
  - `AdminEolHierarchyControllerWebMvcTest` (pattern: `AdminResilienceControllerWebMvcTest`): `NEWER_VERSION` → page shows the live version `3.2`, the published version, a link `https://zenodo.org/records/<record>`, and the commands `eol-importer load --archive <archiveName> --version <v> --zenodo-record <record> --md5 <md5>` and `eol-importer promote`; `UNKNOWN` after success → shows "last checked successfully" with the date and no error status; `NOT_IMPORTED` → says no release is loaded; no form or button posts anywhere (`doesNotContain("<form")`).
  - `AdminSecurityWebMvcTest`: a non-admin gets 403 on `/admin/eol-hierarchy`.
- [ ] **Step 2: Run** `mvn test -pl apps/management-console` → fails.
- [ ] **Step 3: Implement.** Follow `project_pico_nav_details_overrides`: declare display/margin on the new nav link; the template uses only `spring-web` types if it touches `layout/page.jte`.
- [ ] **Step 4: Run** `mvn verify -pl apps/management-console -am` → BUILD SUCCESS; run the console locally (`mvn install` first), open `/admin/eol-hierarchy` and `/metrics`, and confirm the gauges appear (the live Zenodo call works from a dev machine).
- [ ] **Step 5: Gate, observability review, stage.** Message: `EOL hierarchy: release status page and metrics`.

### Task 10: The full DH 3.2 import (Pat reviews)

No new code. Owner: the controller, with Pat.

- [ ] **Step 1:** Download `eolDH32a.zip` from record 18341714 into `temp/eol-dh/dl/` (it may already be there), check its md5 is `e53a374ec9bfd8377923c4bbc4e92ac8`.
- [ ] **Step 2:** `eol-importer load --archive temp/eol-dh/dl/eolDH32a.zip --version 3.2 --zenodo-record 18341714 --md5 e53a374ec9bfd8377923c4bbc4e92ac8` against the **local** database (not the standing test DB). Expected: report shows 2,551,661 accepted and 2,164,778 synonyms (less rejections), `HYBRID_SIGN` 3,820, `PARENTHESISED_AUTHOR` 11, 67,915 accepted without page id. A repair count far from these stops here.
- [ ] **Step 3:** Pat reads `temp/eol-import/3.2-report.md`. On his yes: `promote`.
- [ ] **Step 4:** Spot-check through the console's mock-free run: lineage of page 1045608 reaches Life; `matching("Animalia")` → Metazoa. Record load time and `pg_total_relation_size` of the schema in the design's "Left to the builder" section and the hosting readiness checklist (tracker row 8).
- [ ] **Step 5:** Add `--exclude-schema 'eol_hierarchy*'` to the nightly `pg_dump` in the backup script (launch 3.5) if it exists by then; otherwise add the line to the hosting checklist.
- [ ] **Step 6:** Update tracker row 18 in `~/dev/naturalist-notes` (commit there, never here); delete it once everything above has shipped.
