# EOL TraitBank, part 1: from the dump into Postgres — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for
> tracking.

**Goal:** TraitBank's June 2026 snapshot modelled in `eol-api`, held by mock and Postgres repositories, seeded
into the standing test database, and loaded whole into the Docker stack's Postgres by the importer.

**Architecture:** A `traits` sub-package in the existing EOL modules (design approach A) with its own
Postgres schema `eol_traits`, swapped by rename like `eol_hierarchy`. The api records speak EOL's language;
the rdbms repositories translate to a storage-shaped schema with numeric keys and de-duplicated text tables
(design approach L). A laptop-only script exports the Neo4j dump to a CSV set; the importer reads only that.

**Tech Stack:** Java 25 records, the `kernels/framework` identity types and Observer, MyBatis annotation
mappers, Postgres 16 `COPY`, JUnit 5 + AssertJ, `neo4j:5.26-community` in Docker (export only), bash +
Cypher.

**Spec:** [`docs/plans/2026-12-09-eol-traits-design.md`](2026-12-09-eol-traits-design.md). Read it before
any task; this plan argues from it and does not repeat it.

**Out of this plan (part 2, planned after this one lands):** the read ports and read models
(`EolTraitQuery`, `EolPageTraits`, `EolAttribution`), the console, search S1, the release watch, and the
resource-licence script. Part 1 stores licences; part 2 fills and shows them.

## Global Constraints

- Package `com.naturalist.authority.eol.traits` in `eol-api`, `eol-core`, `eol-repository-test`,
  `eol-repository-rdbms`; the seeder's seeders live in the same package (split package, as the hierarchy's).
- Postgres schema `eol_traits`; DDL in `eol-repository-rdbms/src/main/resources/schema/eol-traits.sql`,
  table names unqualified (applied with `search_path`), mappers name tables schema-qualified.
- No `var`, no star imports, IntelliJ format (`mvn rewrite:run`), no `UUID.randomUUID()`, never name a
  credential. Argument and state checks through the Observer, chained, one constraint per line.
- Records are `NamedEntity`/`ValueObject`/`NamedValue`; `EntityName` slugs are `^[a-z0-9]+(-[a-z0-9]+)*$`.
- No numeric database key, table shape or column name appears in an `eol-api` type (ADR-022, Pat's ACL
  ruling). One entity may span several tables.
- No EOL data is committed except the test sample, and the sample holds only records from CC0 or CC-BY
  sources.
- Every third-party version lives in the root `pom.xml` `<properties>`.
- Worktree builds pass `-Dmaven.repo.local=$PWD/temp/m2` to every Maven command that installs.
- Gate per PR: `mvn verify -pl <changed modules> -amd`, then `mvn install -DskipTests` and
  `mvn rewrite:run -pl <changed modules>` (no `-q`, no trailing command), the credential grep from
  `CLAUDE.md`, and the observability reviewer on any `src/main/java` change.
- Commits: implementers stage only; the controller stops for Pat's review before each commit.

## Review Focus

1. **A trait whose value term, units or person term is not in `terms.csv`.** The importer adds a
   label-less term and counts it; it never rejects the fact or fails the load. Pinned in Task 9
   (`unknownValueTerm_isAddedLabelless_andCounted`).
2. **Text with commas, quotes, newlines, tabs or HTML** in `citation`, `remarks`, `literal` and
   `scientific_name`. The export's CSV and the importer's `COPY` round-trip it byte for byte. Pinned in
   Task 8 (`roundTrip_keepsQuotesNewlinesAndCommas`) and Task 9 (fixture row `R9-PK7`).
3. **A record whose `eol_pk` is neither `R<n>-PK<n>` nor 32 hex.** Rejected and counted as `bad-pk`,
   never imported under a mangled name. Pinned in Task 1 (`fromTraitPk_refusesOtherShapes`) and Task 9.
4. **Loading twice, or promoting with no finished `next`.** Load drops a leftover `next`/`previous` first;
   promote refuses a `next` without a release row; the live schema is untouched by a failed load. Pinned
   in Task 9 (`failedLoad_leavesLiveUntouched`, `promote_refusesUnfinishedNext`).
5. **The same citation or source text on many records.** Stored once in the importer path; the
   repository write path (seeder, tests) may store duplicates, which reads must not notice. Pinned in
   Task 6 (`twoTraitsSharingACitation_readBackTheSameText`).

---

## PR 1 — The model and its test data (`eol-api`, `eol-repository-test`)

### Task 1: Names and values

**Files:**
- Create in `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/traits/`:
  `package-info.java` (`@NullMarked`), `EolTraitName.java`, `EolMetadataName.java`, `EolTermName.java`,
  `EolResourceName.java`, `EolInheritedTraitName.java`, `EolTraitReleaseName.java`, `EolTermUri.java`,
  `EolLicence.java`
- Test: `external-authorities/eol/eol-api/src/test/java/com/naturalist/authority/eol/traits/EolTraitNamesTest.java`

**Interfaces (Produces):**
- `EolTraitName extends EntityName` (max 32): `of(String slug)`, `fromTraitPk(@Nullable String pk)`
  (accepts `^R[0-9]+-PK[0-9]+$` or `^[0-9a-f]{32}$`, lowercases), `String traitPk()` (`r573-pk1` →
  `R573-PK1`; hex unchanged). Mirror `hierarchy/EolTaxonName`.
- `EolMetadataName extends EntityName` (max 40): `of`, `fromMetadataPk(@Nullable String pk)` (accepts
  `^[A-Za-z]+-[0-9]+$`, lowercases), `String metadataPk()` is not needed (YAGNI).
- `EolTermUri(String value) implements NamedValue<String>`: valid when not blank, at most 512 chars, and
  starting `http://` or `https://`; `of(String)`. Mirror `hierarchy/EolRank`.
- `EolTermName extends EntityName` (max 24): `of`, `forUri(EolTermUri uri)` = `"t-"` + first 20 lowercase
  hex chars of SHA-256 of the URI's UTF-8 bytes.
- `EolResourceName extends EntityName` (max 24): `of`, `forResourceId(@Nullable Integer id)` =
  `"resource-" + id` (id ≥ 1), `int resourceId()`.
- `EolInheritedTraitName extends EntityName` (max 48): `of`, `of(EolPageId page, EolTraitName trait)` =
  page digits + `-` + trait slug.
- `EolTraitReleaseName extends EntityName` (max 24): `of`, `forSnapshot(@Nullable LocalDate snapshot)` =
  `"traits-" + ISO date`.
- `EolLicence(String value) implements NamedValue<String>`: valid when lower-kebab and at most 32 chars;
  constants `CC0_1_0 = "cc0-1.0"`, `CC_BY_4_0 = "cc-by-4.0"`, `UNKNOWN = "unknown"` as `EolLicence`
  statics; nested `enum Origin { ZENODO, CURATED, NONE }`.

- [ ] **Step 1: Write the failing tests** — one test class, AssertJ:
  `fromTraitPk_lowercases` (`"R573-PK211621440"` → value `"r573-pk211621440"`),
  `traitPk_givesEolsFormBack` (→ `"R573-PK211621440"`; a 32-hex pk unchanged),
  `fromTraitPk_refusesOtherShapes` (`"R573PK1"`, `"pk-1"`, `""`, `null` throw `IllegalArgumentException`),
  `termName_isStableForAUri` (`forUri(EolTermUri.of("http://purl.obolibrary.org/obo/ENVO_00000446"))` equals
  itself twice, starts `"t-"`, length 22), `resourceName_roundTrips` (`forResourceId(499)` →
  `"resource-499"`, `resourceId()` 499), `inheritedName_joinsPageAndTrait`
  (`of(EolPageId.of("1045608"), EolTraitName.of("r573-pk1"))` → `"1045608-r573-pk1"`),
  `releaseName_forSnapshot` (2026-06-26 → `"traits-2026-06-26"`), `termUri_refusesNonHttp`
  (`EolTermUri.of("urn:x").isValid()` false), `licence_constantsAreValid`.
- [ ] **Step 2: Run** `mvn test -pl external-authorities/eol/eol-api -Dtest=EolTraitNamesTest` — FAIL
  (classes missing).
- [ ] **Step 3: Implement** the nine files as specified.
- [ ] **Step 4: Run** the same command — PASS.
- [ ] **Step 5: Stage** `git add external-authorities/eol/eol-api/src/*/java/com/naturalist/authority/eol/traits`.

### Task 2: The records

**Files:**
- Create in the same package: `EolTraitValue.java`, `EolTrait.java`, `EolTraitMetadata.java`,
  `EolTerm.java`, `EolResource.java`, `EolInheritedTrait.java`, `EolTraitRelease.java`
- Test: `.../eol-api/src/test/java/com/naturalist/authority/eol/traits/EolTraitInvariantsTest.java`

**Interfaces (Produces):** exactly the components in the design's model table, in that order, plus:
- `sealed interface EolTraitValue extends ValueObject permits TermValue, Measurement, Literal, PageValue`
  with nested records `TermValue(EolTermUri term)`, `Measurement(String measurement, @Nullable EolTermUri
  units, @Nullable BigDecimal normal, @Nullable EolTermUri normalUnits)`, `Literal(String text)`,
  `PageValue(EolPageId page)`; Jackson `@JsonTypeInfo(use = NAME, property = "kind")` with names `term`,
  `measurement`, `literal`, `page` (as `kernels/authority` `Citation` does).
- `EolTrait(EolTraitName name, EolPageId page, EolResourceName resource, EolTermUri predicate,
  EolTraitValue value, @Nullable String scientificName, @Nullable String source, @Nullable String citation,
  @Nullable String method, @Nullable String remarks, @Nullable String sampleSize, @Nullable EolTermUri sex,
  @Nullable EolTermUri lifeStage, @Nullable EolTermUri statisticalMethod, Set<EolTermUri> compilers,
  Set<EolTermUri> contributors, Set<EolTermUri> determinedBy, List<EolMetadataName> metadata)
  implements NamedEntity<EolTraitName>`; `String traitPk()` delegates to the name. Collections are copied
  immutable in the compact constructor; null collections become empty.
- `EolTraitMetadata(EolMetadataName name, EolTermUri predicate, EolTraitValue value)`; invariant
  `notPageValue`.
- `EolTerm(EolTermName name, EolTermUri uri, @Nullable String label, @Nullable Kind kind,
  Set<EolTermUri> parents)` with `enum Kind { MEASUREMENT, ASSOCIATION, VALUE, METADATA }`; invariant
  `nameMatchesUri` (`name.equals(EolTermName.forUri(uri))`). `uri` carries `@EntityIdentifier` if the
  framework's annotation applies to a `NamedValue` component (check `domains/CLAUDE.md`, field
  annotations); otherwise none.
- `EolResource(EolResourceName name, Integer resourceId, String title, @Nullable String partner,
  @Nullable WebAddress partnerHome, @Nullable String description, @Nullable Integer repositoryId,
  @Nullable String zenodoRecord, EolLicence licence, EolLicence.Origin licenceOrigin)`; invariants
  `nameMatchesResourceId`, and `licenceOrigin == NONE` exactly when `licence` is `unknown`.
- `EolInheritedTrait(EolInheritedTraitName name, EolPageId page, EolTraitName trait)`; invariant
  `nameMatchesParts`.
- `EolTraitRelease(EolTraitReleaseName name, LocalDate snapshot, String zenodoRecord, String archiveMd5,
  @Nullable EolLicence licence, Instant importedAt, Long traitCount, Long metadataCount, Long
  inferredCount, Long resourceCount)`; invariants as `hierarchy/EolHierarchyRelease` (md5 32 hex, record
  id via `PublishedRelease.isRecordId`, counts ≥ 0) plus `nameMatchesSnapshot`.

- [ ] **Step 1: Write the failing tests:** for each record, a valid instance has no violations
  (`isValid()` true), and one test per named invariant shows it firing:
  `trait_withBlankPredicateUri_isInvalid`, `metadata_withPageValue_isInvalid`,
  `term_whoseNameIsNotItsUrisHash_isInvalid`, `resource_unknownLicenceWithZenodoOrigin_isInvalid`,
  `resource_nameNotItsId_isInvalid`, `inherited_nameNotItsParts_isInvalid`,
  `release_badMd5_isInvalid`, `release_nameNotItsSnapshot_isInvalid`,
  `trait_nullCollections_becomeEmpty`, and `traitValue_roundTripsThroughJackson` (each of the four kinds
  written and read back equal with the project's `ObjectMapper` the `TestEntitySource` uses).
  Mirror `hierarchy/EolHierarchyInvariantsTest`.
- [ ] **Step 2: Run** `mvn test -pl external-authorities/eol/eol-api -Dtest=EolTraitInvariantsTest` — FAIL.
- [ ] **Step 3: Implement** the seven records.
- [ ] **Step 4: Run** — PASS; then `mvn test -pl external-authorities/eol/eol-api` — all PASS.
- [ ] **Step 5: Stage** the new files.

### Task 3: The repository namespace and collections

**Files:**
- Create: `.../eol-api/.../traits/EolTraitRepository.java` (package-private class with nested protected
  interfaces), `.../eol-api/.../traits/EolTraitEntityCollections.java`

**Interfaces (Produces):**
- `EolTraitRepository.TraitRepository extends EntityRepository<EolTraitName, EolTrait>`
- `EolTraitRepository.MetadataRepository extends EntityRepository<EolMetadataName, EolTraitMetadata>`
- `EolTraitRepository.TermRepository extends EntityRepository<EolTermName, EolTerm>`
- `EolTraitRepository.ResourceRepository extends EntityRepository<EolResourceName, EolResource>`
- `EolTraitRepository.InheritedTraitRepository extends EntityRepository<EolInheritedTraitName,
  EolInheritedTrait>`
- `EolTraitRepository.ReleaseRepository extends EntityRepository<EolTraitReleaseName, EolTraitRelease>`
  with `Optional<EolTraitRelease> getCurrent()` (latest `importedAt`).
- `EolTraitEntityCollections`: `TraitCollection`, `TermCollection`, `ResourceCollection` (as
  `hierarchy/EolHierarchyEntityCollections`). Page reads and their collections come in part 2.

- [ ] **Step 1: Write** both files (no behaviour of their own; Task 5's contracts test them).
- [ ] **Step 2: Run** `mvn compile -pl external-authorities/eol/eol-api` — BUILD SUCCESS.
- [ ] **Step 3: Stage** them.

### Task 4: The test sample from the June 2026 dump

**Files:**
- Create: `apps/eol-importer/src/test/neo4j/extract-trait-seed.cypher`,
  `apps/eol-importer/src/test/python/extract_trait_seed.py` (reads the Cypher output, writes the JSON)
- Create in `external-authorities/eol/eol-repository-test/src/main/resources/eol/`: `eol-traits.json`,
  `eol-trait-metadata.json`, `eol-terms.json`, `eol-trait-resources.json`, `eol-inherited-traits.json`,
  `eol-trait-releases.json`

**Interfaces:** JSON field names are the records' component names; `EolTraitValue` carries `"kind"`.

- [ ] **Step 1:** Start the local graph (`docker start eol-traitbank-neo4j`, wait for
  `cypher-shell "RETURN 1"`). The Cypher reads **from `Trait` nodes only** (the store has broken page →
  trait chains; see the design's "Snapshot"): whole traits (page, resource, predicate) whose page id is
  one of 1045608, 2682739, 396549, 166, 1151806, from resources whose Zenodo licence is CC0 or CC-BY
  (`temp/eol-traits/zenodo_eol.json`, resource id → licence; copy the list of allowed ids into the
  Cypher as a literal), about 50 in all: at least one each of a term value, a measurement with normalised
  units, a literal, a page value (a GloBI interaction if one qualifies), sex, life stage, a person link,
  metadata references, and one inherited link per seed page where one exists; plus one trait on a page
  not in the DH seed slice. Terms: every URI the sample uses, with parents only where both ends are in
  the sample. Resources: those used, plus one real `unknown`-licence resource with no records.
- [ ] **Step 2: Run** the script with `python3 -I`, scripts outside any data folder; it writes the six
  files with `ensure_ascii=False`, sorted by name, two-space indent.
- [ ] **Step 3: Check** by hand: no record from a non-CC0/CC-BY resource
  (`python3 -I` one-liner over `eol-traits.json` against the allowed ids prints nothing); the release
  row is `traits-2026-06-26`, record `22927080`, md5 `464bf234fe5170d42d5a726c71d91a95`, licence
  `cc-by-4.0`, and the counts are the design's expected import counts (19,640,072 traits).
- [ ] **Step 4: Stage** the scripts and the six files.

### Task 5: Test sources, mocks and contracts

**Files (all in `external-authorities/eol/eol-repository-test/src/main/java/com/naturalist/authority/eol/traits/`):**
- Create: `EolTraitTestEntitySource`, `EolTraitMetadataTestEntitySource`, `EolTermTestEntitySource`,
  `EolTraitResourceTestEntitySource`, `EolInheritedTraitTestEntitySource`,
  `EolTraitReleaseTestEntitySource`; `TestEolTraitIdentifiers` (nested `Traits`, `Terms`, `Resources`,
  `Releases`, each with the seed's names and a `NotFound`); the six `...RepositoryMock`s
  (`@MockDomainService`, `AbstractTestEntityRepository`); the six `...RepositoryTest` contract interfaces
  (`EntityRepositoryTest`, with `newEntity`, `ghostEntity`, `modifiedEntity`, `notFoundName`,
  `knownEntityNames`)
- Tests in `.../eol-repository-test/src/test/java/.../traits/`: six `...RepositoryMockTest`, six
  `...TestEntitySourceTest`, `EolTraitTestEntitySourceForeignKeyTest`

**Interfaces:** Consumes Tasks 1–4. Foreign keys (`foreignKeyConstraints()`):
- trait → resource (`EolTrait::resource`, resource source), trait → predicate term
  (`t -> EolTermName.forUri(t.predicate())`, term source);
- metadata → predicate term;
- inherited → trait (`EolInheritedTrait::trait`, trait source);
- term has none (parents may name terms outside the sample only if Task 4 left them in; it does not).

- [ ] **Step 1: Write the failing tests:** the mock tests and source tests as the hierarchy's
  (`hierarchy/EolHierarchyReleaseRepositoryMockTest`, `EolHierarchyReleaseTestEntitySourceTest`), each
  source's `minimumEntities()` its seed count; the FK test
  `insertingATraitWhoseResourceIsNotCatalogued_isRefused` and
  `insertingATraitWhosePredicateIsNotATerm_isRefused`; the release contract's
  `getCurrent_isTheJune2026Release` and `getCurrent_isTheLatestImport`.
- [ ] **Step 2: Run** `mvn test -pl external-authorities/eol/eol-repository-test` — FAIL (classes missing).
- [ ] **Step 3: Implement** the sources, identifiers, mocks and contract interfaces.
- [ ] **Step 4: Run** — PASS.
- [ ] **Step 5: Gate** PR 1 (Global Constraints), stage everything, and **stop for Pat's review.**

---

## PR 2 — Postgres storage, seeding and the deployment migration (`eol-repository-rdbms`, `apps/test-db-seeder`, `deploy/`)

### Task 6: Schema, DBOs, mappers and rdbms repositories

**Files:**
- Create: `external-authorities/eol/eol-repository-rdbms/src/main/resources/schema/eol-traits.sql` — the
  design's Storage DDL, with `DROP TABLE IF EXISTS … CASCADE` first, as `schema/eol.sql`.
- Create in `.../eol-repository-rdbms/src/main/java/com/naturalist/authority/eol/traits/`: one DBO,
  mapper and `...EntityRepositoryRdbms` per repository of Task 3 (mirror `hierarchy/EolHierarchyRelease*`),
  plus `EolTraitTexts` (package-private: inserts a text row into one of the six text tables and returns
  its id; one mapper method per table).
- Tests in `.../eol-repository-rdbms/src/test/java/.../traits/`: six `...EntityRepositoryRdbmsIT`
  (the Task 5 contracts on `RdbmsTestExtension.shared()`), `EolTraitsSchemaDriftIT` (as
  `hierarchy/EolSchemaDriftIT`), `EolTraitStorageIT`.

**Interfaces:**
- The trait DBO holds numeric ids; the mapper's select joins `term` (predicate, value, units, sex, life
  stage, statistical method), the text tables, `trait_person` (aggregated) and `trait_metadata` (to the
  metadata slugs) so `toEntity()` needs no further read. One select per `getByNameSet` call, never one
  per trait (N+1 gate).
- Writes decompose: terms are referenced by `(SELECT id FROM eol_traits.term WHERE uri = #{…})`; a write
  whose term URI is missing fails as an FK violation (the importer adds unknown terms; the repository does
  not). Text columns insert a new text row per write (dedupe is the importer's job); an update replaces
  the trait's text ids and leaves the old text rows (harmless in tests, never in production paths).
- `value_kind` letters `T`, `M`, `L`, `P`; `toEntity()` observes an inconsistent row (kind letter with the
  wrong columns) at WARN and hands on the invalid value it reads (J4: a Dbo's read is permissive; the
  consumer decides).
- `EolInheritedTrait`'s name is derived from `(page_id, trait_pk)` on read and never stored.

- [ ] **Step 1: Write the failing ITs:** the six contract ITs; `EolTraitsSchemaDriftIT`; and in
  `EolTraitStorageIT`: `twoTraitsSharingACitation_readBackTheSameText`,
  `measurementTrait_roundTripsUnitsAndNormal`, `pageValue_roundTrips`,
  `personLinks_roundTripAsSets`, `metadataOrder_isKept`, `inconsistentValueKind_isObservedOnRead`
  (row inserted by plain SQL with kind `T` and no value term).
- [ ] **Step 2:** Seed the standing DB's new schema for the ITs (Task 7 does it for real; here run
  `Seeding.applySchema` through Task 7's code, or write Task 7 first and run it) and **run**
  `mvn verify -pl external-authorities/eol/eol-repository-rdbms` — FAIL.
- [ ] **Step 3: Implement** schema, DBOs, mappers, repositories.
- [ ] **Step 4: Run** — PASS.
- [ ] **Step 5: Stage.**

### Task 7: Seeder, deployment initializer and migration

**Files:**
- Create: `apps/test-db-seeder/src/main/java/com/naturalist/authority/eol/traits/` seeders (one per
  entity, as `hierarchy/EolTaxonSeeder`), `apps/test-db-seeder/src/main/java/com/naturalist/seeder/EolTraitsSeeding.java`
  (`SCHEMA = "eol_traits"`; applies `schema/eol-traits.sql`; seeds terms, then resources, metadata,
  traits, inherited links, release)
- Modify: `apps/test-db-seeder/.../seeder/TestDbSeeder.java` (seeds `eol_traits` under `--only eol` too),
  `apps/test-db-seeder/.../seeder/DeploymentDbInitializer.java` (creates `eol_traits` like
  `eol_hierarchy`; drift covers it in its own expected schema `naturalist_expected_eol_traits`)
- Create: `deploy/migrations/2026-12-10-add-eol-traits.sql` (idempotent, one transaction, no DROPs, as
  `2026-12-09-add-eol-hierarchy.sql`); a runbook entry "Adding the EOL traits" in
  `docs/runbooks/local-stack.md` after "Adding the EOL hierarchy"; the backup's `pg_dump` exclusion
  `--exclude-schema 'eol_traits*'` wherever `eol_hierarchy*` is excluded (`grep -rn "eol_hierarchy\*"`).
- Tests: extend `DeploymentSchemaDriftIT`; `AddEolTraitsMigrationIT` (as `AddCladesMigrationIT`: the
  migration on a database without the schema, then `db-init` drift is clean; run twice is a no-op).

- [ ] **Step 1: Write the failing tests** named above.
- [ ] **Step 2: Run** `mvn verify -pl apps/test-db-seeder` — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Seed the standing test database** (the "local database" Pat asked for):
  `java -jar apps/test-db-seeder/target/test-db-seeder-1.0.0-SNAPSHOT-jar-with-dependencies.jar eol`
  (the argument is the domain; it touches nothing in `public`); then `psql` counts in `eol_traits` equal the seed JSON counts.
- [ ] **Step 5: Run** `mvn verify -pl external-authorities/eol/eol-repository-rdbms,apps/test-db-seeder -amd`
  — PASS.
- [ ] **Step 6: Gate** PR 2, stage, **stop for Pat's review.**

---

## PR 3 — Export and import (`apps/eol-importer`)

### Task 8: The Neo4j export script

**Files:**
- Create: `apps/eol-importer/src/main/neo4j/export-traitbank.sh`,
  `apps/eol-importer/src/main/neo4j/export-traits.cypher` (and one `.cypher` per CSV),
  `apps/eol-importer/src/main/neo4j/README.md` (how to run it, what it writes)
- Test: `apps/eol-importer/src/test/neo4j/export-smoke.sh` (run by hand, not by Maven: it needs Docker and
  the dump)

**Interfaces (Produces) — the CSV set, UTF-8, RFC 4180 quoting, header row, empty field = null:**
- `traits.csv`: `eol_pk,page_id,resource_id,predicate,value_term,object_page_id,literal,measurement,units,normal_measurement,normal_units,scientific_name,source,citation,method,remarks,sample_size,sex,life_stage,statistical_method`
  — every `Trait` node, whole or not (the importer rejects; the export judges nothing).
- `trait_people.csv`: `eol_pk,role,term` with role `compiler`, `contributor` or `determined_by`.
- `metadata.csv`: `eol_pk,predicate,value_term,literal,measurement,units` — only `MetaData` nodes some
  trait links to.
- `trait_metadata.csv`: `trait_pk,metadata_pk,position` (position = the order Neo4j returns, from 0).
- `inferred.csv`: `page_id,trait_pk`, read from the `Trait` end (`(t)<-[:inferred_trait]-(p)`).
- `terms.csv`: `uri,label,kind`; `term_parents.csv`: `uri,parent_uri`;
  `resources.csv`: `resource_id,repository_id,name,description`.
- `unreadable.csv`: `node_id,eol_pk,error`.
- `source.txt`: `dump=`, `md5=`, `snapshot=2026-06-26`, `neo4j=5.26.x`, `check_errors=`,
  `check_relationship_records=`, then one `rows.<file>=` line per CSV and `unreadable=`.

The script: md5 check against `signatures-md5.txt`; load (skipped with `--loaded` when the data folder
already holds it); `neo4j-admin database check` summary into `source.txt` (skippable with
`--check-summary <file>`, since the check takes 30 minutes and was run on 2026-12-09); server on
`127.0.0.1` with auth off; each export reads from `Trait` (or `Term`/`Resource`) nodes in id batches with
`CALL { … } IN TRANSACTIONS OF 10000 ROWS ON ERROR CONTINUE REPORT STATUS AS status`, retrying a failed
batch node by node; writes through the official `neo4j:5.26-community` image's `cypher-shell
--format plain` piped through a converter, or the driver (design: left to the builder), so long as
quoting round-trips.

- [ ] **Step 1: Write** `export-smoke.sh`: exports from the loaded local graph into
  `temp/eol-traits/export-smoke/` limited to the seed pages (`--pages 1045608,2682739`), then checks with
  `python3 -I` that every file parses as CSV with its header, that `roundTrip_keepsQuotesNewlinesAndCommas`
  holds (a literal containing `"`, `,` and a newline exists in the slice and reads back equal to the Cypher
  value), and that `source.txt` names the dump and md5.
- [ ] **Step 2: Run** it — FAIL (no script).
- [ ] **Step 3: Implement** the script and Cypher.
- [ ] **Step 4: Run** the smoke — PASS. Then the **full export** in the background
  (`temp/eol-traits/export-2026-06-26/`); compare `rows.traits.csv` with 23,510,329 and the whole count
  the importer will find with 19,640,072.
- [ ] **Step 5: Stage** the script, Cypher and README.

### Task 9: `eol-importer traits load|promote|rollback|drop-previous`

**Files:**
- Modify: `apps/eol-importer/src/main/java/com/naturalist/eol/importer/EolImporter.java` (a `traits`
  command family: `traits load --archive --md5 --dir --snapshot --zenodo-record --resources
  [--licences] [--schema eol_traits] [--report-dir]`; `traits promote|rollback|drop-previous`)
- Create in `apps/eol-importer/src/main/java/com/naturalist/eol/importer/traits/`: `TraitCsvSet`
  (opens the seven CSVs, checks headers by name, reads `source.txt`), `TraitStagingLoad` (`COPY` into
  `UNLOGGED` staging, then keyed inserts that resolve terms and resources by join and de-duplicate texts by
  `md5(text)` then exact text), `TraitRejections` (reasons below, counted through the Observer and
  tallied per resource), `TraitStructureChecks`, `TraitImportReport`
- Reuse: `ImportSchemas`, `Promotion` (parameterised by schema; check it already is), `DhArchive.md5`
  logic for the archive digest (extract a shared `ArchiveDigest` if it is private)
- Test: `apps/eol-importer/src/test/java/com/naturalist/eol/importer/traits/EolTraitsImporterIT.java`,
  fixture `apps/eol-importer/src/test/resources/traits-fixture/` (the seven CSVs and `source.txt`,
  columns shuffled, built from the Task 4 sample by a script beside `extract_trait_seed.py`, plus one row
  of each rejection)

**Interfaces:** rejection reasons (Observer constraint names): `bad-pk`, `bad-page-id`, `no-page`,
`no-resource`, `no-predicate`, `unreadable`, `unparseable-normal-measurement`,
`metadata-without-record`, `inferred-without-record`. Unknown term URIs are added label-less and counted
as `added-term`. A resource id missing from `resources.csv` gets the design's placeholder resource and is
counted `placeholder-resource`. Licences: `--licences` optional; without it every resource is `unknown`
/ `NONE` (part 2 fills them).

- [ ] **Step 1: Write the failing IT** (scratch schemas `eol_traits_it_<random>`, always dropped):
  `load_matchesTheSeedColumnByColumn` (fixture load equals the standing `eol_traits` the seeder wrote),
  `eachRejection_isCountedByReason` (one per reason, report lists them),
  `unknownValueTerm_isAddedLabelless_andCounted`, `sharedCitation_isStoredOnce`,
  `failedLoad_leavesLiveUntouched` (a broken header refuses before the database is touched; a failing
  structure check rolls `next` back), `promote_refusesUnfinishedNext`, `promote_thenRollback_restores`,
  `md5Mismatch_refuses`, `sourceTxtMd5Mismatch_refuses`.
- [ ] **Step 2: Run** `mvn verify -pl apps/eol-importer` — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** — PASS.
- [ ] **Step 5: Gate** PR 3, stage, **stop for Pat's review.**

### Task 10: Load June 2026 into the Docker stack

- [ ] **Step 1:** Run the Task 7 migration against the Docker stack's database (`127.0.0.1:5433`), as the
  runbook entry says.
- [ ] **Step 2:** `eol-importer traits load` from `temp/eol-traits/export-2026-06-26/` against it, in the
  background; then read the report: 19,640,072 imported, rejections matching the design's table, unreadable
  ≤ ~16k. Stop and ask Pat if a count is far off.
- [ ] **Step 3:** Measure: load time, `pg_total_relation_size` per table, `EXPLAIN (ANALYZE, BUFFERS)` of
  the largest page's trait read; write them into the design's "On the hosted VM" and the hosting checklist.
- [ ] **Step 4:** Pat reviews the report; `eol-importer traits promote` on their word.
