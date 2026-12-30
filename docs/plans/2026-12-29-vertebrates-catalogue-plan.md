# Vertebrates Catalogue (Slice 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Birds and reptiles have catalogue pages, facts, sources, search and a place on the tree of life.

**Architecture:** One `vertebrates` domain on the arachnids structure (api, core, repository-test, repository-rdbms, console, test-context). Rank records are shared; each fact is its own `Entity` attached to a rank name, bird and reptile facts in the sub-packages `bird` and `reptile`. A core factory resolves the facts a rank shows from its ancestry in one batch.

**Tech Stack:** Java 25 records, Spring Boot 4, JTE, MyBatis and Postgres 16, JUnit 5, OpenRewrite gates.

**Spec:** [`2026-12-29-vertebrates-domain-design.md`](2026-12-29-vertebrates-domain-design.md)

## Global Constraints

- One pull request per module (Pat, 2026-12-29), stacked in task order. Nothing is merged without Pat.
- Root `CLAUDE.md`, `domains/CLAUDE.md`, `docs/observability-standards.md`. No `var`, no star imports, IntelliJ format.
- Every Maven run passes `-Dmaven.repo.local=<worktree>/temp/m2`. Run nothing against the standing or Docker database: the `*IT`s and the seeder use a throwaway Postgres 16 through `NATURALIST_TEST_JDBC_URL`.
- Shared rank records hold only what every vertebrate has. No group branch in repositories, shared queries or rank templates.
- Every seeded description and fact comes from a published source, cited on its rank. A fact with no source is left out and reported.
- Only `DANGEROUS` venom is inherited. No photos, observations, journal or identification code in this slice.
- `apps/naturalist-app` and the ecology domain are not touched.
- The observability reviewer is on hold; Observer checks are still written.

## Review Focus

1. A snake with no venom record, or only a `MILD` or `NOT_VENOMOUS` record on an ancestor: the page says "We don't know yet if this is venomous. Don't touch it." (Tasks 6, 8)
2. A species with no record of its own under a `DANGEROUS` family: the danger notice shows and names the family. (Tasks 6, 8)
3. A bird order with no EOL page: its page renders, shows its other source and has no empty link. (Task 8)
4. A squamate family with no `placedIn`: listed as "Snakes and lizards, not sorted yet", never as a lizard. (Task 8)
5. `/vertebrates/{name}` for a name the catalogue lacks, and a malformed one: 404, not 500. (Task 8)

---

### Task 1: Identifiers

**Files:** `domains/identifiers/.../vertebrates/{VertebrateOrderName,VertebrateFamilyName,VertebrateGenusName,VertebrateSpeciesName,VertebrateRankName,VertebrateDietId,VertebrateActivityId,BirdNestingId,ReptileVenomId,ReptileBirthId}.java`; `domains/identifiers-test/.../vertebrates/TestVertebratesIdentifiers.java`; test `VertebrateRankNameTest`.

**Produces:** `VertebrateRankName.of(String, LinealRank)` and `.read(String, String)`; each id has `of(UUID)` and `create()`.

- [x] Names, ids and test identifiers, copied in shape from arachnids; `VertebrateRankNameTest` passes.

### Task 2: Clades

**Files:** `domains/clades/clades-repository-test/.../clades.json` (`vertebrata` 2774383, `reptilia` 1703, `dinosauria` 3014672, `aves` 695, `serpentes` 46559499); `CladeRegion.java` (`VERTEBRATE`); `CladeForest.java` (`VERTEBRATA = EolPageId.of("2774383")`, tested before the animal region); the region switches in the insects, plants, arachnids and eol consoles (to `/vertebrates/clades/{slug}`); `deploy/migrations/2026-12-29-add-vertebrate-clades.sql`; `domains/clades/CLAUDE.md`.

- [ ] Test in `TreeOfLifeQueryImplTest`: the outline of `aves` has region `VERTEBRATE`, that of `animalia` stays `ANIMAL`, and `aves`'s trail holds `vertebrata`, `reptilia`, `dinosauria` in that order. It fails first.
- [ ] Add the clades, the region and the routing; a test per console that a `VERTEBRATE` step links to `/vertebrates/clades/aves`.
- [ ] Migration: refuses when any of the five names or EOL nodes exists; otherwise inserts the five rows as `clades.json` holds them.

### Task 3: vertebrates-api

**Files:** `com/naturalist/vertebrates/{VertebrateGroup,VertebrateOrder,VertebrateFamily,VertebrateGenus,VertebrateSpecies,VertebrateDiet,Food,VertebrateActivity,ActivityTime,VertebrateFacts,VertebrateRepository,VertebrateQuery,VertebrateEntityCollections,VertebratesDomain}.java`, `bird/{BirdNesting,NestType,ChickDevelopment,BirdNestingRepository,BirdNestingQuery,BirdNestingCollection}.java`, `reptile/{ReptileVenom,VenomStatus,ReptileBirth,BirthMode,ReptileRepository,ReptileQuery,ReptileEntityCollections}.java`.

**Produces:**
- `VertebrateOrder(VertebrateOrderName name, VertebrateGroup group, TaxonomicOrder order, Description description, Set<CommonName> commonNames, @Nullable CladeName placedIn, @Nullable EolPageId eolPage)`; `VertebrateFamily` adds `orderName` and has `placedIn`; genus and species as arachnids, without strategy and notes.
- `VertebrateDiet(VertebrateDietId id, VertebrateRankName subject, Set<Food> foods)`; `VertebrateActivity(VertebrateActivityId id, VertebrateRankName subject, Set<ActivityTime> times)`.
- `BirdNesting(BirdNestingId id, VertebrateRankName subject, @Nullable NestType nest, @Nullable ChickDevelopment chicks)`, invariant `somethingRecorded`.
- `ReptileVenom(ReptileVenomId id, VertebrateRankName subject, VenomStatus status, @Nullable String advice)`, invariant `adviceWhenDangerous`; `ReptileBirth(ReptileBirthId id, VertebrateRankName subject, BirthMode mode)`.
- `VertebrateFacts(VertebrateGroup group, @Nullable VertebrateDiet diet, @Nullable VertebrateActivity activity, @Nullable BirdNesting nesting, @Nullable ReptileVenom venom, @Nullable ReptileBirth birth)`, a `ReadModel`; each fact's `subject()` says which rank it came from.
- `VertebrateQuery`: `orders()` (with `forGroup(VertebrateGroup)`), `families()`, `genera()`, `species()` with the arachnid parent rollups and their batched forms, and `Optional<VertebrateFacts> factsOf(VertebrateRankName)`.
- Every fact query and repository: `getBySubjects(Set<VertebrateRankName>)` / `forSubjects(...)`.

- [ ] Invariant tests per record, first: an order without a group, an empty food set, a nesting record with neither part, and a dangerous venom without advice each report the named violation. Facts survive a JSON round trip with plain slugs.

### Task 4: vertebrates-repository-test

**Files:** JSON catalogues, `*TestEntitySource`, `*RepositoryMock`, `*RepositoryTest` for the four ranks and five facts; `VertebratesSeedDataTest`.

- [ ] `VertebratesSeedDataTest`, first: 26 species, 16 under bird orders and 10 under reptile orders; every species has a diet and an activity record; every bird fact's subject is under a `BIRD` order and every reptile fact's under a `REPTILE` one; snake families are placed in `serpentes`. Missing facts are listed in the test with the reason.
- [ ] Every source declares its parent foreign key and a unique constraint on a fact's subject. Contracts have the three ADR-002 cases per method.

### Task 5: Library sources

**Files:** `citations.json`, `citation-associations.json`, `VertebratesEntityRefResolverMock.java`, `CitationAssociationTestEntitySource.java`, and the seeder's and the app's resolver lists.

- [ ] Test: every seeded vertebrate rank has at least one citation. Then add the sources, each note naming the facts it supports.

### Task 6: vertebrates-core and its test context

**Files:** query implementations, `VertebrateFactsFactory`, `VertebratesEntityRefResolver`, `catalog/VertebratesCatalogContribution`, `*TestContextInternal`, `domains/vertebrates/vertebrates-test-context`.

- [ ] `VertebrateFactsFactoryTest`, first: a species' own record wins; a missing one comes from the nearest ancestor; `DANGEROUS` on `viperidae` reaches a species under it; `MILD` and `NOT_VENOMOUS` on a family reach no genus or species; an unknown rank is empty. The N+1 gate stays armed.
- [ ] Every rank is found by slug, scientific name and common name through the contribution; `placedIn` names only clades the tree knows.

### Task 7: vertebrates-repository-rdbms, seeder and migration

**Files:** `schema/vertebrates.sql` (tables per rank with common names, `vertebrate_diet` and `vertebrate_activity` with their value tables, `bird_nesting`, `reptile_venom`, `reptile_birth`, view `vertebrate_catalog_token`), DBOs, mappers, repositories, `*IT`s, `VertebratesSchemaDriftIT`; seeders, `VertebratesSeeding`, `TestDbSeeder`, `DeploymentDbInitializer`, `catalog.sql`; `deploy/migrations/2026-12-29-add-vertebrates.sql` and its IT; `docs/runbooks/local-stack.md`.

- [ ] Each `*IT` implements the Task 4 contract and fails before the adapter exists.
- [ ] Migration IT: on a database built before vertebrates it gives the same schema and rows as a fresh seed; run twice, it refuses and changes nothing.

### Task 8: vertebrates-console

**Files:** `VertebratesController`, view models, `catalog/VertebratesLinker`, clade trail and tree, templates under `src/main/jte/vertebrates/`, tests.

- [ ] Web tests for the five Review Focus lines, first, then: a bird page has no reptile section and a reptile page no nesting section; `/birds` and `/reptiles` list only their own; the linker answers a URL for all four rank names; every reptile page says to watch and not touch.

### Task 9: management-console

**Files:** pom (console, rdbms, core, test jars, `gather-templates`), `SecurityConfiguration` (`/birds/**`, `/reptiles/**`, `/vertebrates/**`), `SearchController`, `layout/page.jte`, CSS; root `CLAUDE.md`, READMEs, blueprint table, `domains/vertebrates/CLAUDE.md`.

- [ ] Tests, first: the three address families are open to an anonymous reader; `PackagedJarIT` renders a vertebrate page; search shows a "Birds and reptiles" result that opens.
- [ ] Full gate: `mvn verify`, `mvn install -DskipTests && mvn rewrite:run`, the credential and version greps, and a look at the pages in a browser against the throwaway database.
