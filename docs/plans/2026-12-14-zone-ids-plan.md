# Re-key zones on ZoneId (step 0) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give every zone a `ZoneId` (UUIDv7) key and a renameable `ZoneName` title, and move every domain
that points at a zone from the name to the id, with no change in behaviour.

**Architecture:** Three green-build moves, in order: rename the type `ZoneName` to `ZoneId` everywhere (still
a slug); add a new `ZoneName` title to `ZoneInfo` and show titles on pages; then switch `ZoneId` from an
`EntityName` slug to an `EntityId` UUIDv7, with the ADR-022 amendment, schemas, fixtures and a hand-run
migration for existing databases.

**Tech Stack:** Java 25 records, MyBatis + Postgres 16, Spring Boot 4 consoles with JTE, Maven, the Kaname
engine (`kecli`) for type and component renames, OpenRewrite gate.

**Spec:** [docs/plans/2026-12-14-zone-ownership-design.md](2026-12-14-zone-ownership-design.md), sections
"Identity: an ADR-022 amendment" and "Step 0: the re-keying refactor". Steps 1 and 2 of that design get
their own plans after this one merges.

## Global Constraints

- No change in behaviour: every page, form and lookup works as before; `mvn verify` green at the end of
  every task.
- `ZoneId extends EntityId`, lives in `domains/identifiers/src/main/java/com/naturalist/zone/ZoneId.java`,
  built like `SightingId` (`of(UUID)`, `create()` via `EntityId.newUUID()`). Never `UUID.randomUUID()`.
- `ZoneName` becomes `record ZoneName(String value) implements NamedValue<String>` in the same package of
  `identifiers`, built like `kernels/framework/.../WebAddress.java`: `of(String)` strips; `@JsonValue` on
  `value()`; valid when not blank and at most 64 characters. It is a title, not kebab-case.
- Fixed test ids (UUIDv7), used in every fixture and in `TestZoneIdentifiers`:
  - `backyard` → `019b1beb-d900-7886-8348-4914a9e51501`, title `Backyard`
  - `box-1` → `019b1beb-d901-7ad3-b8dc-75b4353ceaf1`, title `Box 1`
  - NotFound → `019b1beb-d902-7337-8ec9-b5342b8c8941`
- Sub-zones keep `SubZoneName` keys. Only their parent link becomes a `ZoneId`.
- The zone table keeps its bigint `id` as the adapter's internal key; `zone_id UUID NOT NULL UNIQUE` is
  the domain key. Every other domain's column is `zone_id UUID`, a soft reference with no FK.
- House rules: no `var`, no star imports, Observer not `requireNonNull` in domain code, mock repository
  methods validate arguments, mock/rdbms parity, no select in a loop.
- Work in a worktree; pass `-Dmaven.repo.local=<worktree>/temp/m2` to every Maven command there. Never run
  `kecli` while Maven runs. Stage, do not commit: Pat commits on his word, and the controller stops for
  review after each task.

## Review Focus

1. **A page that showed a zone shows a UUID instead of its title** (garden list and planted-zone page,
   soil list and profile, journal entry pages, patterns). Each page must look up titles in one batched read.
   Pinned by the template tests in Task 2 (`GardenConsoleTemplateTest`, `SoilConsoleTemplateTest`, `JournalTemplateTest`).
2. **A sighting form posting an old slug** (`zone=backyard`) after the switch: it must be refused as an
   unknown zone with today's message, not a 500 from UUID parsing. Pinned in Task 3 (`JournalControllerWebMvcTest`).
3. **The migration meeting a `zone_name` that names no zone** in any domain's table: it must refuse and
   change nothing. Pinned by Task 4's migration IT.
4. **The migration run twice**: the second run refuses with a clear message and changes nothing. Task 4.
5. **A `/garden/planted-zones/{zone}` link with a malformed id**: it answers the existing not-found page,
   not a 400 or 500. Pinned in Task 3 (`GardenNamedValueEdgeWebMvcTest`).

---

### Task 1: Rename the type `ZoneName` to `ZoneId` everywhere

A pure rename: the class is still an `EntityName` slug, so nothing else changes. It leaves the name
`ZoneName` free for the title.

**Files:**
- Rename: `domains/identifiers/src/main/java/com/naturalist/zone/ZoneName.java` → `ZoneId.java`, and every
  reference (197 in 74 main files, plus tests), through the engine.
- Rename record components through the engine, with their JSON keys and Dbo/mapper fields:
  `zoneName` → `zone` in `Planting`, `PlantedZone`, `Sensor`, `SensorReading`, `SoilProfileInfo`,
  `IrrigationEvent`, `AmendmentEvent`, soil `PrecipitationEvent`, `TillageEvent`, weather
  `PrecipitationEvent`, `ZonePrecipitationEvent`; `parentZoneName` → `parentZone` in `SubZone`.
  `ZoneInfo.name` keeps its name in this task: `NamedEntity` requires `name()`.
- Modify JTE templates that call the old accessors (the engine does not parse JTE):
  `garden/list.jte`, `garden/plantedZone.jte`, `soil/list.jte`, `soil/profile.jte`, and any ecology
  template the compile reports.
- Modify fixture JSON keys to match the component names: `garden/planting.json`, `sensors/sensors.json`,
  `sensors/sensor-readings.json`, `soil/profile/soil-profile-info.json`, `zone/sub-zones.json`,
  `zone/zone-info.json`. Values stay `backyard` / `box-1` in this task.
- `TestZoneIdentifiers`: `Zone.*.name` → `Zone.*.id`.

**Interfaces:**
- Produces: `com.naturalist.zone.ZoneId` (still `extends EntityName`, `of(String)`); accessors `zone()`
  and `SubZone.parentZone()`; `ZoneInfo.name()` returns the `ZoneId`.

- [ ] **Step 1:** Preview and apply the type rename: `kecli apply java_type_name_change` from
  `com.naturalist.zone.ZoneName` to `com.naturalist.zone.ZoneId` (`kecli help java_type_name_change` for
  arguments). Then each component rename with `java_record_component_name_change`, chaining with
  `--no-rebuild` on all but the last.
- [ ] **Step 2:** Update the JTE templates and JSON keys listed above; grep `zoneName\|parentZoneName`
  across `*.jte`, `*.json`, `*.xml` (MyBatis mappers) and `*.sql` outside `target/` until only column names
  remain (columns are renamed in Task 3).
- [ ] **Step 3:** Run `mvn -pl domains/identifiers -amd verify -Dmaven.repo.local=<worktree>/temp/m2`.
  Expected: BUILD SUCCESS.
- [ ] **Step 4:** Stage; report to the controller for review.

### Task 2: A zone has a title (`ZoneName` as a `NamedValue<String>`)

**Files:**
- Create: `domains/identifiers/src/main/java/com/naturalist/zone/ZoneName.java` (record, per Global
  Constraints).
- Create test: `domains/identifiers/src/test/java/com/naturalist/zone/ZoneNameTest.java`.
- Modify: `ZoneInfo` → `ZoneInfo(ZoneId name, ZoneName title, ZoneType type)` (still a `NamedEntity`, whose
  `name()` must stay the key); invariants add `.namedValue(title, "title")`. Task 3 renames these to the
  design's final `id` and `name`. `ZoneInfoDbo`, `ZoneInfoMapper` and `zone.sql`: new column
  `title VARCHAR(64) NOT NULL`. `zone-info.json`: `"title": "Backyard"` / `"Box 1"`.
- Modify: `ZoneTest`, `ZoneInfoRepositoryTest`, `ZoneInfoTestEntitySourceTest`.
- Modify pages to show titles: ecology `JournalController.places(...)` and `place(...)` use the title
  instead of `pretty(slug)`; garden-console and soil-console add a `zone-api` dependency and look up titles
  with `zoneQuery.info().findByNameSet(ids)`, one read per page; their templates take a
  `Map<ZoneId, String>` of titles.
- Modify tests: `GardenConsoleTemplateTest`, `SoilConsoleTemplateTest`, the ecology console tests that
  assert zone labels.

**Interfaces:**
- Consumes: `ZoneId`, `ZoneInfo.name()` (the key) from Task 1.
- Produces: `ZoneName.of(String)`, `ZoneInfo.title()`.

- [ ] **Step 1: Write the failing test** `ZoneNameTest`:
  - `ZoneName.of("  Front Yard Meadow ").value()` equals `"Front Yard Meadow"` and `isValid()`.
  - `ZoneName.of("")`, `ZoneName.of("   ")`, `ZoneName.of(null)` and a 65-character value are not valid.
  - A 64-character value is valid; `"Box 1"` is valid (spaces and capitals allowed).
  - JSON round trip writes `"Front Yard Meadow"`, not an object.
- [ ] **Step 2:** Run `mvn -pl domains/identifiers test -Dtest=ZoneNameTest`. Expected: compile failure.
- [ ] **Step 3:** Implement `ZoneName` and the `ZoneInfo` component, Dbo, mapper, schema and fixtures.
- [ ] **Step 4: Write failing template assertions**: the garden list and soil list render `Backyard`
  for the fixture zone, and do not render `019b1beb` or `backyard` as the label.
- [ ] **Step 5:** Implement the title lookups in the three consoles.
- [ ] **Step 6:** Run `mvn -pl domains/identifiers,domains/zone/zone-api -amd verify -Dmaven.repo.local=<worktree>/temp/m2`.
  Expected: BUILD SUCCESS.
- [ ] **Step 7:** Stage; report for review.

### Task 3: `ZoneId` becomes a UUIDv7 `EntityId`, and ADR-022 allows it across domains

**Files:**
- Modify: `ZoneId` → `extends EntityId`, per Global Constraints. `ZoneInfo implements Entity<ZoneId>`
  as `ZoneInfo(ZoneId id, ZoneName name, ZoneType type)`: engine-rename the components `name` → `id`, then
  `title` → `name` (JSON keys follow); invariants `.entityId(id, "id")`. Update the rule in
  `kernels/framework/.../ddd/Entity.java`'s Javadoc too.
- Docs: add a dated amendment to `docs/adr/rationale/ADR-022-entity-identity-unified.md`: "An `EntityId`
  that lives in `domains/identifiers` may be referenced across domains by value, as an `EntityName` is
  (Pat, 2026-12-14; first case `ZoneId`)." Create the short form `docs/adr/ADR-022-entity-identity-unified.md`
  stating the rule and the amendment, and point `docs/adr/README.md` at it. Root `CLAUDE.md`: the Identity
  bullet "never crosses a domain boundary by value", the typed-identifiers non-negotiable, and
  `.claude/agents/observability-reviewer.md` if it repeats the rule.
- Schemas: `zone.sql` (`zone_info.zone_id UUID NOT NULL UNIQUE`; `name` column dropped, `title` keeps the
  title); `ecology.sql`, `garden.sql`, `soil.sql`, `sensors.sql`: `zone_name VARCHAR(64)` → `zone_id UUID`,
  same nullability, index `sensor_reading_zone_name_recorded_at_idx` and `sensor_zone_name_idx` renamed to
  `..._zone_id_...`; comments say "soft ref to zone_info.zone_id, no FK". Check constraints
  `*_sub_zone_has_zone` use `zone_id`.
- Dbos and mappers in zone, ecology, garden, sensors and soil repository-rdbms: read and write the UUID.
- Fixtures: every `backyard` / `box-1` value in the JSON files from Task 1 plus
  `ecology/journal/sightings.json` and `stakeouts.json` becomes the fixed UUID; `zone-info.json` gains
  `"id"`. `TestZoneIdentifiers` and `TestGardenIdentifiers` use `ZoneId.of(UUID.fromString(...))`.
- Ecology: `JournalForms` parses the posted `zone` as a UUID; a value that does not parse is
  `UnknownZoneException`'s message, never an exception escaping. Garden: `/garden/planted-zones/{zone}`
  takes a `ZoneId`, and a malformed or unknown id renders `garden/not-found`.
- Seeder: `ZoneCatalogueSeeder` writes `zone_id`.

**Interfaces:**
- Consumes: Tasks 1–2.
- Produces: `ZoneId.of(UUID)`, `ZoneId.create()`; the fixed ids above.

- [ ] **Step 1: Write the failing tests:**
  - `JournalControllerWebMvcTest.zoneThatIsNotAnIdIsRefusedAsUnknown`: POST `/journal/sightings/new` with `zone=backyard` gives the error
    "That zone, or sub-zone, is not one the garden has." and no exception.
  - `GardenNamedValueEdgeWebMvcTest.malformedZoneIdIsNotFound`: GET `/garden/planted-zones/not-a-uuid` renders
    `garden/not-found` with status 404.
  - `ZoneInfoRepositoryTest`: `getByName(Backyard.id)` returns the zone titled `Backyard`;
    `getByName(NotFound.id)` is empty.
- [ ] **Step 2:** Run the three tests in their modules. Expected: FAIL (compile or assertion).
- [ ] **Step 3:** Implement the type switch, Dbos, mappers, schemas, fixtures, form parsing and controller.
  The compiler lists every site; `kecli java_find_unresolved_types` after the type change if useful.
- [ ] **Step 4:** Write the ADR amendment, the short form, the README row and the `CLAUDE.md` edits.
- [ ] **Step 5:** Run the full build: `mvn verify -Dmaven.repo.local=<worktree>/temp/m2` (identifiers is
  shared by every domain). Expected: BUILD SUCCESS, including the rdbms ITs against the standing database
  after rerunning `apps/test-db-seeder` there.
- [ ] **Step 6:** Stage; report for review.

### Task 4: Migrate an existing database to zone ids

**Files:**
- Create: `deploy/migrations/2026-12-14-zone-ids.sql`.
- Create test: `apps/test-db-seeder/src/test/java/com/naturalist/seeder/ZoneIdsMigrationIT.java`, built
  like `AddEolTraitsMigrationIT`.
- Modify: `docs/runbooks/local-stack.md`, new section "Giving zones ids (one-off)" after "Adding the zone
  catalogue (one-off)", in the same shape: what refuses, the `docker compose exec ... -f - <` command,
  the success notice.

**Interfaces:**
- Consumes: the Task 3 schemas: the script's result must pass `DeploymentDbInitializer`'s drift check.

The script is one `DO $zoneids$ ... $zoneids$` block. It refuses, changing nothing, when
`zone_info.zone_id` already exists, or when any `zone_name` in `sighting`, `stakeout`, `planting`,
`soil_profile_info`, `sensor` or `sensor_reading` names no `zone_info.name`. Otherwise it adds
`zone_id UUID`, fills it, sets `NOT NULL UNIQUE`, adds `title` from a name-to-title rule (`backyard` →
`Backyard`, `box-1` → `Box 1`, any other: hyphens to spaces, first letter capitalised), drops `name`, then
in each other table adds `zone_id`, fills it by joining on the old name, drops `zone_name`, and recreates
the renamed indexes and check constraints. `backyard` and `box-1` take the fixed ids from Global
Constraints, so the Docker stack and the fixtures agree. Any other zone gets a fresh UUIDv7:

```sql
encode(set_bit(set_bit(overlay(uuid_send(gen_random_uuid())
    placing substring(int8send(floor(extract(epoch FROM clock_timestamp()) * 1000)::bigint) FROM 3)
    FROM 1 FOR 6), 52, 1), 53, 1), 'hex')::uuid
```

It ends with `RAISE NOTICE 'gave % zones ids', n;`.

- [ ] **Step 1: Write the failing IT** `ZoneIdsMigrationIT` against a scratch schema built from the
  pre-change DDL (copied into the test's resources as `zone-ids-before.sql`):
  - `migratesBackyardToItsFixedIdAndTitle`: after the run, `zone_info` has `zone_id`
    `019b1beb-d900-7886-8348-4914a9e51501` and `title` `Backyard`, and a sighting that named `backyard`
    holds that id.
  - `givesAnyOtherZoneAVersion7Id`: a zone `front-meadow` gets an id whose version is 7.
  - `refusesWhenRunTwice`: the second run raises and the schema is unchanged.
  - `refusesAnUnknownZoneName`: a planting naming `nowhere` makes the run raise; nothing changed.
  - `passesTheDriftCheck`: the migrated schema's columns equal those of the Task 3 schema files.
- [ ] **Step 2:** Run `mvn -pl apps/test-db-seeder verify -Dit.test=ZoneIdsMigrationIT`. Expected: FAIL.
- [ ] **Step 3:** Write the script and the runbook section.
- [ ] **Step 4:** Rerun. Expected: PASS.
- [ ] **Step 5:** Stage; report for review.

### Task 5: Gate and hand-off

- [ ] **Step 1:** `mvn install -DskipTests -Dmaven.repo.local=<worktree>/temp/m2 && mvn rewrite:run -Dmaven.repo.local=<worktree>/temp/m2`
  (no `-q`, no trailing command). Review `git diff`; fix every `/*~~>*/` marker by hand; rerun only if you
  edited.
- [ ] **Step 2:** Credential grep from `CLAUDE.md` returns nothing.
- [ ] **Step 3:** After all Maven runs finish, dispatch `observability-reviewer` with the checkout, `base:
  main` and the `pin` hash; fix every main-section finding and re-dispatch until `No findings`.
- [ ] **Step 4:** Tell Pat the migration must run on the Docker stack's database before the rebuilt app
  starts, with the runbook command, and that nothing is committed.
