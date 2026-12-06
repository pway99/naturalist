# Arachnids Domain Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Move every spider out of the insects domain into a real arachnids domain with its own pages, storage and search, keeping the crab spider visible.

**Architecture:** Arachnids is built the way plants is (api / core / repository-test / repository-rdbms / console), with insects as the tie-breaker where the two differ. Ranks are one `NamedEntity` per rank with typed upward FKs; observations and photos reuse `OrganismObservation` / `OrganismImage` from `kernels/observation`. A new `Arachnida` clade places Araneae in the tree of life.

**Tech Stack:** Java 25 records, Spring Boot 4 / Framework 7, JTE, MyBatis + Postgres, JUnit 5, OpenRewrite gates.

**Spec:** [`2026-12-06-arachnids-domain-design.md`](2026-12-06-arachnids-domain-design.md)

## Global Constraints

- Follow `CLAUDE.md`, `domains/CLAUDE.md`, `docs/observability-standards.md`; insects is the reference, plants the closest template.
- No `var`, no star imports, IntelliJ format (`mvn rewrite:run`).
- Every third-party version only in root `pom.xml` `<properties>`; arachnids modules reference `${...}` or the reactor version only.
- Typed identifiers everywhere; UUIDv7 ids via the kernel generator; never `UUID.randomUUID()`.
- Argument checks through the `Observer` (`observer.arguments("m", ...)`), not `requireNonNull` (bean constructors excepted).
- Every intra-domain FK declared in `foreignKeyConstraints()` of each `TestEntitySource`.
- New read ports take `PageRequest` unless input-bounded (`project_paged_queries_gate`).
- Never weaken a gate, test or recipe to go green; fix the code.
- Moved records keep their ids and slugs; no data is deleted that is not recreated in arachnids.
- Old `/insects/...` spider URLs 404; no redirects.
- Scoped builds during tasks (`mvn verify -pl <changed> -amd`, `-Dmaven.repo.local` only if in a worktree); full gate at the end.

## Review Focus

1. A species page whose species carries no hunting strategy shows its family's; an order page shows none (and does not error). — Task 4 + Task 6 tests.
2. A family with no genera (`lycosidae`, `araneidae`) renders its page and the families list without an empty-section error. — Task 6 test.
3. `/arachnids/images/<file>` for a file that is not an arachnid image returns 404, never an insects photo. — Task 6 test.
4. `/insects/orders/araneae`, `/insects/misumessus-oblongus` return the insects 404 after the move. — Task 3 test (insects-console).
5. The hosted-database script aborts, changing nothing, when a feature assignment, functional role, citation, life stage or collection entry references the araneae subtree. — Task 9 test.

---

### Task 1: Identifiers and the Arachnida clade

**Files:**
- Create: `domains/identifiers/src/main/java/com/naturalist/arachnids/{ArachnidOrderName,ArachnidFamilyName,ArachnidGenusName,ArachnidSpeciesName,ArachnidRankName,ArachnidObservationId,ArachnidImageId}.java`
- Delete: `domains/identifiers/src/main/java/com/naturalist/arachnids/ArachnidName.java`
- Create: `kernels/clades/src/main/java/com/naturalist/clades/Arachnida.java`; Modify: `Clade.java` (permit), `CladeCatalog.java` if it lists clades
- Modify: `domains/library/library-core/src/main/java/com/naturalist/library/CladeRanks.java` (`arachnida` → `LinealRank.CLASS`)
- Test: the existing clade-catalog / traversal tests in `kernels/clades` and `CladeRanks` tests in library-core gain the new case

**Interfaces:**
- Produces: `ArachnidOrderName.of(String)` … `ArachnidSpeciesName.of(String)` (copy `PlantOrderName` etc.), `sealed interface ArachnidRankName permits` the four (copy `PlantRankName`, including `rank()`), `ArachnidObservationId` / `ArachnidImageId` (copy `PlantObservationId` / `PlantImageId`), `record Arachnida() implements Clade` with `slug() = "arachnida"`, `displayName() = "Arachnida"`, `parent() = Optional.of(new Arthropoda())`.

- [ ] **Step 1:** Add failing tests: `Clade.of("arachnida")` returns `Arachnida`, its parent chain is Arachnida → Arthropoda → Animalia → Eukaryota; `CladeRanks.rankFor(new Arachnida())` is `Optional.of(LinealRank.CLASS)`; `ArachnidFamilyName.of("thomisidae")` never equals `ArachnidGenusName.of("thomisidae")`.
- [ ] **Step 2:** Run `mvn verify -pl kernels/clades,domains/identifiers,domains/library/library-core` → FAIL (types missing).
- [ ] **Step 3:** Implement. `Arachnida`'s four-level `Description` (Durrell levels as in `Insecta.java`) must state the body plan: eight legs, two body sections (cephalothorax and abdomen), no antennae, never wings, chelicerae; spiders, harvestmen, mites, ticks, scorpions and pseudoscorpions belong; spiders do not metamorphose. Mirror Insecta's closing sentence ("Spiders are not insects") from the other side.
- [ ] **Step 4:** Run the same command → PASS. Leave `ArachnidName`'s deletion to compile-fail only the sketch (fixed in Task 2).
- [ ] **Step 5:** Commit `Arachnids: rank names, ids and the Arachnida clade`.

### Task 2: arachnids-api model

**Files:**
- Delete: `arachnids-api/.../ArachnidSpecies.java` (sketch), keep `HuntingStrategy.java`
- Create in `domains/arachnids/arachnids-api/src/main/java/com/naturalist/arachnids/`: `ArachnidOrder`, `ArachnidFamily`, `ArachnidGenus`, `ArachnidSpecies`, `ArachnidRepository` (package-private namespace), `ArachnidQuery`, `ArachnidEntityCollections`, `ArachnidsDomain`
- Modify: `arachnids-api/pom.xml` (add `clades`, `observation`, `taxonomy` deps as plants-api has)
- Test: `arachnids-api/src/test/java/.../ArachnidFamilyTest.java`, `ArachnidSpeciesTest.java`

**Interfaces:**
- Produces:
  - `record ArachnidOrder(ArachnidOrderName name, TaxonomicOrder order, Description description, Set<CommonName> commonNames, @Nullable Clade placedIn) implements NamedEntity<ArachnidOrderName>, LinnaeanOrder`
  - `record ArachnidFamily(ArachnidFamilyName name, ArachnidOrderName orderName, TaxonomicFamily family, Description description, Set<CommonName> commonNames, HuntingStrategy huntingStrategy, @Nullable String sightingNotes) implements NamedEntity<ArachnidFamilyName>, LinnaeanFamily<ArachnidOrderName>` — `huntingStrategy` required
  - `record ArachnidGenus(ArachnidGenusName name, ArachnidFamilyName familyName, TaxonomicFamily family, TaxonomicGenus genus, Description description, Set<CommonName> commonNames)` (+ `LinnaeanGenus`, components as `PlantGenus`)
  - `record ArachnidSpecies(ArachnidSpeciesName name, ArachnidGenusName genusName, TaxonomicSpecies epithet, Description description, Set<CommonName> commonNames, @Nullable HuntingStrategy huntingStrategy, @Nullable String sightingNotes)` (+ `LinnaeanSpecies`)
  - `ArachnidQuery` with `orders()`, `families()` (`forOrderName`), `genera()` (`forFamilyName`), `species()` (`forGenusName`, `forGenusNames`), `observations()`, `images()` (`forParentName(ArachnidRankName)`), and `Optional<HuntingStrategy> huntingStrategyOf(ArachnidRankName)` — species' own, else its genus's family's; genus → its family's; family → its own; order → empty.
  - Repository interfaces mirror `PlantRepository` minus roles/features: `OrderRepository`, `FamilyRepository.getByOrderName`, `GenusRepository.getByFamilyName`, `SpeciesRepository.getByGenusName/getByGenusNames`, `ImageRepository.getByParentName`, `ObservationRepository` (`EntityRepository<ArachnidObservationId, OrganismObservation<ArachnidObservationId, ArachnidRankName>>`).
  - `record ArachnidsDomain() implements DomainId`, `value() = "arachnids"`, `@DomainService`.

- [ ] **Step 1:** Failing tests: a family with null `huntingStrategy` reports an invariant violation; a species with null `huntingStrategy` is valid; records round-trip through the project Jackson mapper with names as plain slugs (memory: `@JsonValue` envelopes).
- [ ] **Step 2:** `mvn verify -pl domains/arachnids/arachnids-api -am` → FAIL.
- [ ] **Step 3:** Implement, copying plants' javadoc depth; length constants (`MAX_*_LENGTH`) match the columns Task 5 creates.
- [ ] **Step 4:** Same command → PASS.
- [ ] **Step 5:** Commit `Arachnids: rank records, hunting strategy and query/repository ports`.

### Task 3: Move the data (repository-test) and take it out of insects

**Files:**
- Delete: `arachnids-repository-test/src/main/resources/arachnids/arachnids.json`
- Create: `arachnids-repository-test/src/main/resources/arachnids/{arachnid-orders,arachnid-families,arachnid-genera,arachnid-species,field-observations,arachnid-images}.json`, `images/019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg` (`git mv` from insects)
- Create: `*TestEntitySource`, `*RepositoryMock`, `*RepositoryTest` (contract) for order, family, genus, species, observation, image — copy the plants set
- Modify: `insects-repository-test/src/main/resources/insects/{insect-orders,insect-families,insect-genera,insect-species,field-observations,insect-images}.json` (remove the six spider records); any insects test that counted them
- Test: insects-console `InsectsSpiderGoneWebMvcTest` (or a case in the existing not-found test)

**Interfaces:**
- Consumes: Task 2 records and repository interfaces.
- Produces: `ArachnidOrderTestEntitySource` … `ArachnidImageTestEntitySource`, mocks named `Arachnid<X>RepositoryMock`, contracts `Arachnid<X>RepositoryTest` (used by Task 5 ITs).

Data (Python round-trips use `ensure_ascii=False`):

| Record | Content |
|---|---|
| order `araneae` | `order: "Araneae"`, `placedIn: "arachnida"`, common name "spiders", four-level description authored (replaces the vision placeholder) |
| family `thomisidae` | `orderName: araneae`, `AMBUSH`, common name "crab spiders", description + sighting notes from the sketch `crab-spider` |
| family `lycosidae` | `ACTIVE_PURSUIT`, "wolf spiders", sketch `wolf-spider` description + notes |
| family `araneidae` | `WEB_BUILDER`, "orb weavers", sketch `orb-weaver` description + notes |
| genus `misumessus` | `familyName: thomisidae`, description authored (replaces placeholder) |
| species `misumessus-oblongus` | as in insects (epithet, description, common name "green crab spider"), `huntingStrategy: null` |
| observation `019f5f92-64d7-797a-832f-bf56b8556939` | verbatim, subject `{rank: SPECIES, value: misumessus-oblongus}` |
| image `019f5f92-64d7-797a-8330-562960aafb5c` | verbatim |

- [ ] **Step 1:** Failing tests: each contract test runs against its mock; `ArachnidFamilyTestEntitySource` rejects a family whose `orderName` has no order (FK); insects-console returns 404 for `/insects/orders/araneae` and `/insects/misumessus-oblongus`.
- [ ] **Step 2:** `mvn verify -pl domains/arachnids/arachnids-repository-test,domains/insects/insects-console -am` → FAIL.
- [ ] **Step 3:** Write the JSON, sources, mocks (domain-specific mock methods validate through the Observer and have a null-rejection contract test — memory), and remove the insects records.
- [ ] **Step 4:** Same command, plus `mvn verify -pl domains/insects -amd` → PASS; fix any insects count assertions by updating expected values, never by loosening.
- [ ] **Step 5:** Commit `Arachnids: move the spiders out of insects into arachnids test data`.

### Task 4: arachnids-core queries

**Files:**
- Create in `arachnids-core/src/main/java/com/naturalist/arachnids/`: `ArachnidQueryImpl`, `ArachnidOrderQueryImpl`, `ArachnidFamilyQueryImpl`, `ArachnidGenusQueryImpl`, `ArachnidSpeciesQueryImpl`, `ArachnidObservationQueryImpl`, `ArachnidImageQueryImpl` (copy the plants impls)
- Test: `arachnids-core/src/test/java/.../ArachnidQueryImplTest.java` using `@RegisterExtension NaturalistTestExtension`

**Interfaces:**
- Consumes: Task 2 ports, Task 3 sources/mocks.
- Produces: `@DomainService` impls Task 6 injects.

- [ ] **Step 1:** Failing tests: `huntingStrategyOf(species misumessus-oblongus) == Optional.of(AMBUSH)`; `huntingStrategyOf(genus misumessus) == AMBUSH`; `huntingStrategyOf(order araneae)` empty; `families().forOrderName(araneae)` has three; `images().forParentName(species misumessus-oblongus)` has one; no N+1 (the gate is on via the extension).
- [ ] **Step 2:** `mvn verify -pl domains/arachnids/arachnids-core -am` → FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** → PASS.
- [ ] **Step 5:** Commit `Arachnids: rank, observation and image queries`.

### Task 5: arachnids-repository-rdbms

**Files:**
- Create: `domains/arachnids/arachnids-repository-rdbms/` (pom, module entry in `domains/arachnids/pom.xml`, root pom `dependencyManagement` entries for every new arachnids module)
- Create: `src/main/resources/schema/arachnids.sql` — tables `arachnid_order`, `arachnid_order_common_name`, `arachnid_family` (+ `hunting_strategy TEXT NOT NULL`, `sighting_notes TEXT`), `arachnid_family_common_name`, `arachnid_genus`, `arachnid_genus_common_name`, `arachnid_species` (+ `hunting_strategy TEXT`, `sighting_notes TEXT`), `arachnid_species_common_name`, `arachnid_observation`, `arachnid_observation_candidate`, `arachnid_image`; view `arachnid_catalog_token` and trigram indexes as in `insects.sql`
- Create: DBOs, mappers, `Arachnid<X>EntityRepositoryRdbms`, transactions — copy plants' shapes
- Test: `Arachnid<X>EntityRepositoryRdbmsIT` per repository (implementing the Task 3 contracts), `ArachnidsSchemaDriftIT` like `InsectsSchemaDriftIT`

- [ ] **Step 1:** Write the ITs (they fail: no adapter).
- [ ] **Step 2:** `mvn verify -pl domains/arachnids/arachnids-repository-rdbms -am` → FAIL.
- [ ] **Step 3:** Implement; the mapper-select fan-out gate (`RdbmsTestExtension`) stays armed.
- [ ] **Step 4:** → PASS against the standing Postgres; the standing DB is a fixed fixture — reseed it (Task 7) rather than leaving IT rows.
- [ ] **Step 5:** Commit `Arachnids: Postgres repositories`.

### Task 6: arachnids-console and the app wiring

**Files:**
- Create: `domains/arachnids/arachnids-console/` (pom, `.jteroot`), `ArachnidsController` (`@RequestMapping("/arachnids")`), `BreadcrumbSegment`, clade-trail helpers as plants has them
- Create templates `src/main/jte/arachnids/`: `list.jte`, `nav.jte`, `breadcrumb.jte`, `cladeTrail.jte`, `not-found.jte`, `gallery.jte`, `huntingStrategy.jte`, `orders/{list,detail}.jte`, `families/{list,detail}.jte`, `genera/detail.jte`, `detail.jte` (species), `clades/detail.jte`
- Modify: `apps/management-console/pom.xml` (deps `arachnids-console`, `arachnids-repository-rdbms`, test `arachnids-repository-test`; `classpathDependencyExcludes` + `arachnids-repository-rdbms`; `gather-templates` + arachnids-console jte), `apps/management-console/src/main/jte/layout/page.jte` (`<li><a href="/arachnids">Arachnids</a></li>` after Insects), any mock-data / security route allow-list that names `/insects/**` or `/plants/**` for anonymous browse
- Test: `ArachnidsSpeciesDetailTemplateTest`, `ArachnidsFamilyDetailTemplateTest`, `ArachnidsOrderDetailTemplateTest`, `ArachnidsImagesWebMvcTest`, plus management-console `PackagedJarIT` / nav tests that enumerate consoles

Routes: `GET /arachnids`, `/arachnids/orders`, `/orders/{name}`, `/families`, `/families/{name}`, `/genera/{name}`, `/clades/{slug}`, `/{name}` (species), `/images/{filename}`, `/images/tile/{filename}` (image space `"arachnids"`). Unknown names render `not-found` with 404.

Page content (design § Console): breadcrumb `Arachnids › Araneae › Thomisidae › Misumessus › oblongus`; clade trail through Arachnida with ancestor intro panels; description; "Hunting strategy: Ambush — waits on flowers for visiting pollinators" line from `huntingStrategyOf` (one short sentence per `HuntingStrategy` constant, kept in the template or a `HuntingStrategyLabel` enum method); sighting notes; gallery; child cards. No life-stages, guild, voltinism, chemical-defence or add-photo sections.

- [ ] **Step 1:** Failing tests: species page for `misumessus-oblongus` contains "Ambush", "Arachnida", the photo tile URL `/arachnids/images/tile/019f5f92-05e3-72ec-bc50-e6acdb7b9af4.jpg`, and no "Life Stages"; `lycosidae` page renders with "Active pursuit" and no genera section; order page shows no hunting strategy; `/arachnids/images/<an insect photo filename>` → 404; nav contains `/arachnids` (anonymous).
- [ ] **Step 2:** `mvn verify -pl domains/arachnids/arachnids-console,apps/management-console -am` → FAIL.
- [ ] **Step 3:** Implement; reuse `adapters/spring-console-test` slice infra (memory: never copy TestTemplateEngine); Pico nav overrides (memory) for any new list markup.
- [ ] **Step 4:** → PASS, including `PackagedJarIT`.
- [ ] **Step 5:** Commit `Arachnids: console pages and nav`.

### Task 7: Seeding, deployment init and catalog fan-in

**Files:**
- Create: `apps/test-db-seeder/src/main/java/com/naturalist/seeder/ArachnidsSeeding.java` (order → family → genus → species → observation → image, then `Seeding.copySeedPhotos("arachnids", ...)`)
- Modify: `TestDbSeeder` (`arachnids` arg), `DeploymentDbInitializer` (`SCHEMAS` adds `"arachnids"` before `"catalog"`; `initialize` calls `ArachnidsSeeding.loadData`), `apps/test-db-seeder/pom.xml`, `schema/catalog.sql` (fan-in `UNION ALL SELECT * FROM arachnid_catalog_token`)
- Test: `DeploymentSchemaDriftIT` passes with arachnids; a seeder test or IT that the catalog view returns `misumessus-oblongus` under domain `arachnids` and no longer under `insects`

- [ ] **Step 1:** Failing IT as above.
- [ ] **Step 2:** Run `mvn verify -pl apps/test-db-seeder -am` → FAIL.
- [ ] **Step 3:** Implement; then reseed the standing DB (`apps/test-db-seeder`, all domains) so it is again the fixed fixture.
- [ ] **Step 4:** → PASS.
- [ ] **Step 5:** Commit `Arachnids: seed, deployment init and catalog fan-in`.

### Task 8: In-memory catalog contribution and linker

Follow the `domain-catalog` skill for arachnids (forward search contribution in core, console linker; no inverse references — nothing references arachnids yet).

**Files:** `arachnids-core/.../catalog/ArachnidsCatalogContribution.java`, `arachnids-console/.../catalog/ArachnidsLinker.java`, `SearchController` display-name map (`new ArachnidsDomain(), "Arachnids"`), `kernels/catalog` `EntityReferences` if it enumerates domains.

- [ ] **Step 1:** Failing tests: searching "crab" returns `misumessus-oblongus` and `thomisidae` under Arachnids, linked to `/arachnids/misumessus-oblongus` and `/arachnids/families/thomisidae`; searching "araneae" returns nothing under Insects.
- [ ] **Step 2–4:** run `mvn verify -pl domains/arachnids,apps/management-console -amd`, implement, pass.
- [ ] **Step 5:** Commit `Arachnids: catalog search and links`.

### Task 9: Hosted database move script

**Files:**
- Create: `deploy/migrations/2026-12-06-move-spiders-to-arachnids.sql`, `deploy/migrations/2026-12-06-move-spider-photos.sh`
- Modify: `docs/runbooks/local-stack.md` (a "Moving the spiders to arachnids (one-off)" section: stop app, back up, run SQL, run photo step with the printed names, start)
- Test: `apps/test-db-seeder/src/test/java/.../MoveSpidersMigrationIT.java` — runs the SQL against a scratch schema seeded with the **pre-move** insects data (from `main`'s JSON shape, inlined as INSERTs in the test resources)

SQL behaviour, one transaction:
1. Select the subtree: `araneae`, every `insect_family` with that order, genera of those, species of those; observations whose subject is any of them; images whose parent is any of them or whose observation is one of those.
2. Abort (`RAISE EXCEPTION` with the offending table and names) if any `insect_feature_assignment`, `insect_functional_role`, `insect_life_stage`, library citation association, or naturalist collection entry references the subtree.
3. Create the arachnids tables (the `arachnids.sql` DDL, no drops); insert copies (families get `hunting_strategy` from a `CASE` on known families — `thomisidae → AMBUSH`, `lycosidae → ACTIVE_PURSUIT`, `araneidae → WEB_BUILDER` — and abort naming any other family, so Pat decides); set `arachnid_order.placed_in = 'arachnida'`.
4. Delete from the insect tables, children first; recreate the catalog fan-in view.
5. `RAISE NOTICE` each moved image `resource_name`; the shell script takes those names and `mv`s each photo and tile from `<root>/insects/` to `<root>/arachnids/`, refusing if a target exists.

- [ ] **Step 1:** Failing ITs: happy path leaves no spider row in `insect_*` and the expected rows in `arachnid_*`; with an extra `insect_feature_assignment` on `thomisidae`, the script raises and every table is unchanged; with an extra family `philodromidae` under `araneae`, it raises naming it.
- [ ] **Step 2–4:** run `mvn verify -pl apps/test-db-seeder`, implement, pass.
- [ ] **Step 5:** Commit `Arachnids: one-off hosted database move`.

### Task 10: Docs

**Files:** `CLAUDE.md` (DAG rule-1 "who uses what": `taxonomy`, `clades`, `observation` gain arachnids; module layout unchanged), `domains/arachnids/README.md` and new `domains/arachnids/CLAUDE.md` (vocabulary: hunting strategy at family, species override; no life stages; sub-context layout), `docs/plans/organism-domain-blueprint.md` audience line (arachnids now has a rank layer), `domains/insects/CLAUDE.md` if it mentions spiders.

- [ ] **Step 1:** Edit; run the credential grep and the version grep from `CLAUDE.md`, both empty.
- [ ] **Step 2:** Commit `Arachnids: docs`.

### Final gate (controller)

- [ ] `mvn install -DskipTests && mvn rewrite:run` (no `-q`), review the diff, fix every marker.
- [ ] `mvn verify` from the root (arachnids is new modules plus a kernel clade change → full).
- [ ] Observability reviewer with `checkout`, `base: main`, `pin:` per `CLAUDE.md`, until `No findings`.
- [ ] Push branch, open PR.
