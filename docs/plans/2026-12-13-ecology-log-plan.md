# Ecology log (project 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A signed-in naturalist keeps a private log of sightings (several participants, interactions,
photos), timed watches and stories, sees each entry's conditions (soil profile and soil temperature looked
up from zone and time), and gets count-backed patterns over their own log.

**Architecture:** A new `ecology` domain (api, core, repository-test, repository-rdbms, test-context,
console) with sub-context packages `com.naturalist.ecology.log` (this project) and, later,
`com.naturalist.ecology.relationship`. Conditions come from two read stacks this plan builds first: the
zone catalogue (`ZoneInfo`, `SubZone`) and sensor readings (`Sensor`, `SensorReading`), each with mock and
rdbms adapters behind one behavioural contract. Patterns are computed in `ecology-core` from the log plus
conditions; nothing derived is stored.

**Tech Stack:** Java records, Spring Boot 4 console with JTE, MyBatis + Postgres rdbms adapters,
`TestEntitySource` JSON fixtures, dynamic test contexts, OpenRewrite enforcement.

**Spec:** [`docs/plans/2026-12-13-ecology-domain-design.md`](2026-12-13-ecology-domain-design.md). Read it
first; this plan does not repeat its reasons.

## Global Constraints

- `CLAUDE.md`, `domains/CLAUDE.md`, `docs/observability-standards.md` apply to every task.
- Reference domain for patterns: insects (`domains/insects`); for a surrogate-id entity with an rdbms
  stack: plants observations (`PlantObservationEntityRepositoryRdbms`, `PlantObservationTransaction`,
  `plants.sql` `plant_observation`).
- `EntityId`s are UUIDv7 from the kernel generator (`XxxId.create()`); new ids live in
  `domains/identifiers/src/main/java/com/naturalist/ecology/`.
- No `var`, no star imports, IntelliJ format, no "Service" suffix; standalone classes carry the
  `Ecology`/`Zone`/`Sensor` prefix, nested ports are bare (ADR-020 §5).
- Repository interfaces package-private; every domain-specific repository method checks arguments with
  `observer().arguments("m", ...).throwWhenInvalid()` and has a null-rejection contract test.
- Read ports that list take `PageRequest` unless input-bounded; fan-out batches (N+1 gates armed).
- Every third-party version only in the root `pom.xml`; new modules get root `dependencyManagement`
  entries at `${project.version}`.
- Nothing in `ecology` is readable by anyone but the entry's owner. A missing entry and someone else's entry
  are refused with **one** answer (`EntryNotFoundException`), each counted under its own name.
- Copy: the soil temperature is always "soil temperature at N in" (N from `Sensor.depthInches`); sighting
  counts are "where you saw it"; only watch rates may say "while watching"; below the minimum a pattern says
  "Too little to go on yet".
- Constants: `Conditions.READING_WINDOW = Duration.ofHours(2)`; `Pattern.MINIMUM_ENTRIES = 5`;
  watch duration 1 minute to 4 hours; notes ≤ 2000 chars (`OrganismObservation.MAX_NOTES_LENGTH`); story
  title ≤ 120, body ≤ 10000; participant stage label ≤ 40.
- Modules each task touches: build with `mvn verify -pl <changed> -amd` during work, full `mvn verify` at
  the end; in this worktree pass `-Dmaven.repo.local=<worktree>/temp/m2` to every install.
- Commits only when Pat says "commit". Where a step says **Commit**, the executor stages and stops for Pat.

## Review Focus

1. **Another naturalist's entry id in a URL or form** (`/log/sightings/{id}` of someone else): the same
   404 page as a missing id, no data in the response. Tested in Task 9 and Task 11.
2. **A sighting with no zone, or a zone with no sensor**: conditions read "No conditions recorded", patterns
   leave the entry out of condition groups but keep it in first/last seen. Tested in Task 9 and Task 10.
3. **Deleting a sighting a story links to**: the story stays and loses only that link; deleting a sighting
   with photos deletes the photo rows and the stored files. Tested in Task 8.
4. **A photo upload that fails after storing** (database write throws): the stored file is deleted, nothing
   is persisted. Tested in Task 8.
5. **Readings exactly 2 hours away, and two equally near readings**: 2 h counts as inside; the earlier
   reading wins a tie. Tested in Task 9.

---

### Task 1: Zone catalogue — model, fixtures, repositories, queries

**Files:**
- Create: `domains/identifiers-test/src/main/java/com/naturalist/zone/TestZoneIdentifiers.java`
- Create: `domains/zone/zone-repository-test/src/main/java/com/naturalist/zone/{ZoneInfoTestEntitySource,SubZoneTestEntitySource,ZoneInfoRepositoryMock,SubZoneRepositoryMock,ZoneInfoRepositoryTest,SubZoneRepositoryTest}.java`
- Create: `domains/zone/zone-repository-test/src/main/resources/zone/{zone-info.json,sub-zones.json}`
- Create: `domains/zone/zone-repository-test/src/test/java/com/naturalist/zone/{ZoneInfoRepositoryMockTest,SubZoneRepositoryMockTest,ZoneInfoTestEntitySourceTest,SubZoneTestEntitySourceTest}.java`
- Create: `domains/zone/zone-api/src/main/java/com/naturalist/zone/{ZoneRepository,ZoneQuery,ZoneEntityCollections}.java`
- Create: `domains/zone/zone-core/src/main/java/com/naturalist/zone/{ZoneInfoQueryImpl,SubZoneQueryImpl}.java`
- Create: `domains/zone/zone-core/src/test/java/com/naturalist/zone/{ZoneTestContextInternal,ZoneSubZoneQueryImplTest}.java` (+ `META-INF/services/com.naturalist.test.context.TestContext`)
- Create: `domains/zone/zone-test-context/` module with `ZoneTestContext` facade; add to `domains/zone/pom.xml` and root `dependencyManagement`.

**Interfaces:**
- Produces: `ZoneQuery.InfoQuery extends EntityQuery<ZoneName, ZoneInfo, ZoneInfoCollection>` with
  `ZoneInfoCollection all()` (input-bounded: a garden has a handful of zones);
  `ZoneQuery.SubZoneQuery extends EntityQuery<SubZoneName, SubZone, SubZoneCollection>` with
  `SubZoneCollection forZones(Set<ZoneName> zones)`. `ZoneQuery` exposes `info()` and `subZones()`.

- [ ] **Step 1:** Write the fixtures from real data: zones `backyard` and `box-1` (types from `ZoneType`
  matching the garden), and every sub-zone the soil profiles and plantings already name, each with its
  `soilProfileName` from `soil/profile/soil-profile-info.json`. `TestZoneIdentifiers` holds two known names
  per type plus one `NotFound` scope.
- [ ] **Step 2:** Write `ZoneInfoRepositoryTest` / `SubZoneRepositoryTest` contracts (ADR-002 three cases per
  method; `getByZoneNames(Set<ZoneName>)` on the sub-zone repository: null rejected, unknown zone → empty,
  `backyard` → its sub-zones only) and the mock tests that implement them. Run
  `mvn verify -pl domains/zone/zone-repository-test -am` → FAIL (no mocks).
- [ ] **Step 3:** Implement repositories (`ZoneRepository` namespace class, nested `protected interface
  InfoRepository`, `SubZoneRepository`), sources (`SubZone` declares a `ForeignKeyConstraint` on
  `parentZoneName` → `ZoneInfoTestEntitySource`) and mocks. Run → PASS.
- [ ] **Step 4:** Write `ZoneSubZoneQueryImplTest` (`@Wired ZoneQuery`): `forZones(Set.of(BACKYARD))`
  returns its sub-zones; `forZones(null)` throws `InvariantViolationException`; a two-zone set is one
  repository read (the N+1 gate stays armed). Implement the thin query impls. Run
  `mvn verify -pl domains/zone/zone-core -am` → PASS.
- [ ] **Step 5: Commit** — "Zones are stored and queried: the garden's zones and their sub-zones".

### Task 2: Zone catalogue — rdbms adapter and seeding

**Files:**
- Create module `domains/zone/zone-repository-rdbms/` (pom, root `dependencyManagement`, `domains/zone/pom.xml`)
- Create: `src/main/resources/schema/zone.sql` (`zone_info(name PK, type)`, `sub_zone(name PK, parent_zone_name FK, …, soil_profile_name)`)
- Create: `ZoneInfoDbo`, `SubZoneDbo`, `ZoneInfoMapper`, `SubZoneMapper`, `ZoneInfoEntityRepositoryRdbms`, `SubZoneEntityRepositoryRdbms`
- Create tests: `ZoneInfoEntityRepositoryRdbmsIT`, `SubZoneEntityRepositoryRdbmsIT` (implement the Task 1 contracts), `ZoneSchemaDriftIT`
- Create: `apps/test-db-seeder/src/main/java/com/naturalist/seeder/ZoneSeeding.java`; modify `TestDbSeeder` / `DeploymentDbInitializer` registration as `GardenSeeding` is registered
- Create: `deploy/migrations/2026-12-1X-add-zones.sql`; modify `docs/runbooks/local-stack.md` with the migration line

**Interfaces:** Consumes Task 1's repository interfaces. Produces nothing new.

- [ ] **Step 1:** Write the two ITs and the drift IT; run `mvn verify -pl domains/zone/zone-repository-rdbms -am` → FAIL.
- [ ] **Step 2:** Implement schema, DBOs (snake_case auto-mapped), mappers and repositories (`@DomainService`,
  constructor `requireNonNull` as beans do). `getByZoneNames` is one `IN` select. Run → PASS against the standing Postgres.
- [ ] **Step 3:** Add `ZoneSeeding`, the migration and the runbook line; rerun the seeder and checksum-diff the
  standing DB as `project_standing_test_db_pollution` describes. Expected: only the two new tables differ.
- [ ] **Step 4: Commit** — "Zones persist in Postgres".

### Task 3: Sensor readings — model, fixtures, repositories, queries

**Test data (Pat, 2026-12-13): synthetic for now; an external Ecowitt client comes later.** Write
`sensor-readings.json` by hand: 4-hourly readings for two sensors (a WH52 in `backyard` at 10 in, a WH51 in
`box-1`), 2026-04-02 to 2026-04-10, soil temperatures in a plausible spring range with a daily swing and the
2026-04-06T13:00 `backyard` peak of 29.3 °C (84.8 °F, from `domains/sensors/CLAUDE.md`); WH51 readings carry no
temperature. Every reading's `notes` is `"synthetic test data"` so it can never pass for a measurement.

**Files:**
- Create: `domains/identifiers-test/src/main/java/com/naturalist/sensors/TestSensorsIdentifiers.java`
- Create: `domains/sensors/sensors-repository-test/src/main/java/com/naturalist/sensors/{SensorTestEntitySource,SensorReadingTestEntitySource,SensorRepositoryMock,SensorReadingRepositoryMock,SensorEntityRepositoryTest,SensorReadingEntityRepositoryTest}.java` + `resources/sensors/{sensors.json,sensor-readings.json}` + mock and source tests
- Create: `domains/sensors/sensors-api/src/main/java/com/naturalist/sensors/{SensorsRepository,SensorsQuery,SensorsEntityCollections}.java`
- Create: `domains/sensors/sensors-core/src/main/java/com/naturalist/sensors/{SensorQueryImpl,SensorReadingQueryImpl}.java` + `SensorsTestContextInternal`, `SensorReadingQueryImplTest`
- Create: `domains/sensors/sensors-test-context/` facade module

**Interfaces:**
- Consumes: `ZoneName`, `SubZoneName` (identifiers).
- Produces: `SensorsQuery.SensorQuery extends EntityQuery<SensorName, Sensor, SensorCollection>` with
  `SensorCollection forZones(Set<ZoneName> zones)`; `SensorsQuery.ReadingQuery extends EntityQuery<SensorReadingId,
  SensorReading, SensorReadingCollection>` with
  `SensorReadingCollection forZonesBetween(Set<ZoneName> zones, Instant from, Instant to)` (inclusive both
  ends; input-bounded by the window).

- [ ] **Step 1:** Write contracts: `forZonesBetween` — null set / null instants / `from` after `to` rejected;
  a window with no readings → empty; the window holding `2026-04-06T13:00` for `backyard` returns that reading
  (84.8 °F peak, per `domains/sensors/CLAUDE.md`) and no `box-1` readings. Mock tests implement them. Run → FAIL.
- [ ] **Step 2:** Implement repository namespace, sources (`SensorReading.sensorName` FK → `SensorTestEntitySource`),
  mocks. Run → PASS.
- [ ] **Step 3:** Write `SensorReadingQueryImplTest` (two zones, one window, one read); implement the thin
  query impls. Run `mvn verify -pl domains/sensors/sensors-core -am` → PASS.
- [ ] **Step 4: Commit** — "Sensor readings are stored and queried by zone and time".

### Task 4: Sensor readings — rdbms adapter and seeding

Same shape as Task 2: module `domains/sensors/sensors-repository-rdbms/`, `schema/sensors.sql`
(`sensor(name PK, …, zone_name, sub_zone_name)`, `sensor_reading(id UUID PK, sensor_name FK, zone_name,
sub_zone_name, recorded_at TIMESTAMPTZ, …)` with an index on `(zone_name, recorded_at)`), DBOs, mappers,
repositories, ITs implementing Task 3's contracts, `SensorsSchemaDriftIT`, `SensorsSeeding`, a migration and
the runbook line.

- [ ] **Step 1:** Write the ITs; run → FAIL.
- [ ] **Step 2:** Implement; `forZonesBetween` is one select on the index. Run → PASS.
- [ ] **Step 3:** Seed and checksum-diff as in Task 2.
- [ ] **Step 4: Commit** — "Sensor readings persist in Postgres".

### Task 5: Ecology domain scaffold and log model

**Files:**
- Create modules `domains/ecology/{ecology-api,ecology-core,ecology-repository-test,ecology-repository-rdbms,ecology-test-context,ecology-console}` with `domains/ecology/pom.xml`, `domains/pom.xml` entry, root `dependencyManagement`, and `domains/ecology/CLAUDE.md` (vocabulary: sighting, watch, story, participant, interaction, condition, pattern; the owner-only rule; the copy rules above)
- Create: `domains/identifiers/src/main/java/com/naturalist/ecology/{SightingId,WatchId,StoryId,SightingPhotoId}.java`
- Create in `ecology-api/src/main/java/com/naturalist/ecology/log/`: `InteractionKind`, `Participant`, `Interaction`, `Sighting`, `Watch`, `Story`, `SightingPhoto`
- Test: `ecology-api/src/test/java/com/naturalist/ecology/log/{SightingTest,WatchTest,StoryTest,InteractionKindTest}.java`
- Modify root `CLAUDE.md` module layout and DAG: `ecology-api → framework, identifiers, catalog, observation`;
  `ecology-core → ecology-api, zone-api, sensors-api, soil-api, catalog`; rule-1 list gains ecology.

**Interfaces (produces):**
```java
public enum InteractionKind { NECTAR_FROM, POLLEN_FROM, EATS, LAYS_EGGS_IN, PARASITE_OF, PREYS_ON, RESTS_ON, VISITS, GROWS_IN;
    public String label();                  // "collecting nectar from", ...
    public Optional<String> ontologyTerm(); // TraitBank predicate URI, empty where none
}
public record Participant(EntityRef subject, @Nullable Integer count, @Nullable String stage) implements ValueObject
public record Interaction(EntityRef subject, InteractionKind kind, EntityRef object) implements ValueObject
public record Sighting(SightingId id, NaturalistName observedBy, List<Participant> participants,
        List<Interaction> interactions, Instant observedOn, @Nullable ZoneName zone, @Nullable SubZoneName subZone,
        @Nullable GridCell area, @Nullable String notes, @Nullable Identification identification) implements Entity<SightingId>
public record Watch(WatchId id, NaturalistName observedBy, Participant target, Instant startedOn, Duration duration,
        List<Watch.Found> found, @Nullable ZoneName zone, @Nullable SubZoneName subZone, @Nullable GridCell area,
        @Nullable String notes) implements Entity<WatchId>
    // nested: record Found(EntityRef subject, InteractionKind kind, Integer count) implements ValueObject
public record Story(StoryId id, NaturalistName writtenBy, String title, String body, List<SightingId> sightings,
        List<WatchId> watches, Instant writtenOn) implements Entity<StoryId>
public record SightingPhoto(SightingPhotoId id, SightingId sightingId, Instant dateAdded, FileName resourceName)
        implements Entity<SightingPhotoId>
```
Each gets the `with*` methods the commands need (`withParticipants`, `withInteractions`, `withNotes`,
`withZone`, …; `Story.withoutSighting(SightingId)`, `withoutWatch(WatchId)`).

- [ ] **Step 1:** Write the invariant tests, each asserting a named violation:
  `SightingTest` — no participants → `participantsNotEmpty`; the same subject twice → `participantsDistinct`;
  an interaction end not among participants → `interactionEndsAreParticipants`; subject == object →
  `interactionEndsDiffer`; sub-zone without zone → `subZoneHasZone`; count 0 → `countPositive`; 2001-char
  notes → `notes`. `WatchTest` — duration 30 s and 4 h 1 min refused (`durationInRange`), 1 min and 4 h
  accepted; empty `found` valid; target among found → `targetNotFound`. `StoryTest` — blank title, 121-char
  title, 10001-char body refused; empty links valid. `InteractionKindTest` — every constant has a non-blank
  label. Run `mvn verify -pl domains/ecology/ecology-api -am` → FAIL.
- [ ] **Step 2:** Implement the records and enum with those invariants (chained Observer constraints, one per line).
  Fill `ontologyTerm` from the predicates the standing DB's TraitBank import holds
  (`SELECT DISTINCT predicate FROM eol_trait WHERE value_kind = 'page'` or its schema equivalent); a kind
  with no match returns empty. Run → PASS.
- [ ] **Step 3: Commit** — "Ecology domain: sightings, watches and stories as records".

### Task 6: Log repositories, fixtures and contracts

**Files:**
- Create: `domains/identifiers-test/src/main/java/com/naturalist/ecology/TestEcologyIdentifiers.java`
- Create: `ecology-api/.../log/{LogRepository,LogQuery,LogEntityCollections}.java`
- Create: `ecology-repository-test/.../log/{EcologySighting,EcologyWatch,EcologyStory,EcologySightingPhoto}{TestEntitySource,RepositoryMock,RepositoryTest}.java` + `resources/ecology/log/{sightings,watches,stories,sighting-photos}.json` + mock and source tests
- Create: `ecology-core/.../log/{EcologySightingQueryImpl,EcologyWatchQueryImpl,EcologyStoryQueryImpl,EcologySightingPhotoQueryImpl}.java`, `EcologyTestContextInternal`

**Interfaces (produces), on the nested repositories; `LogQuery.*Query` mirrors them returning `Page<…>` or the matching `LogEntityCollections` collection (`SightingCollection`, `WatchCollection`, `StoryCollection`, `SightingPhotoCollection`) instead of `List`:**
- `SightingRepository`: `Page<Sighting> getByNaturalist(NaturalistName observedBy, PageRequest request)` (newest
  first); `List<Sighting> getByNaturalistAndParticipants(NaturalistName observedBy, Set<EntityRef> subjects)`;
  `void delete(SightingId id)`.
- `WatchRepository`: `Page<Watch> getByNaturalist(NaturalistName, PageRequest)`;
  `List<Watch> getByNaturalistAndParticipants(NaturalistName, Set<EntityRef>)` (target or found);
  `void delete(WatchId)`.
- `StoryRepository`: `Page<Story> getByNaturalist(NaturalistName, PageRequest)`;
  `List<Story> getBySighting(SightingId)`; `List<Story> getByWatch(WatchId)`; `void delete(StoryId)`.
- `SightingPhotoRepository`: `List<SightingPhoto> getBySightings(Set<SightingId>)`; `void delete(SightingPhotoId)`.

Fixtures: real entries from the garden — at least the swallowtail on pipevine (with a larva-eats
interaction), a honey bee on a nectar plant in `backyard`, an empty watch and a watch with finds, and one story
linking two of them — owned by two test naturalists. Photo fixtures reference existing seed photo file names.
Sources declare FKs: photo → sighting; the story's links are value lists, so the delete command (Task 8), not
an FK, keeps them clean.

- [ ] **Step 1:** Write the four contracts (ADR-002 cases for every method above; `getByNaturalist` pages by
  `PageRequest` with a second-page case; `getByNaturalistAndParticipants` returns only the owner's entries;
  deleting an unknown id is a no-op; deleting a sighting with a photo row fails with
  `ForeignKeyConstraintException`) and their mock tests. Run → FAIL.
- [ ] **Step 2:** Implement repositories, sources, mocks and the thin query impls. Run
  `mvn verify -pl domains/ecology/ecology-repository-test,domains/ecology/ecology-core -am` → PASS.
- [ ] **Step 3: Commit** — "Ecology log entries are stored and read per naturalist".

### Task 7: Log rdbms adapter and seeding

**Files:** `ecology-repository-rdbms`: `schema/ecology.sql`, DBOs, mappers, `EcologySightingTransaction`,
`EcologyWatchTransaction`, `EcologyStoryTransaction`, four `*EntityRepositoryRdbms`, four ITs implementing Task 6's
contracts, `EcologySchemaDriftIT`; `apps/test-db-seeder/.../EcologySeeding.java`; a migration; runbook line.

Schema (my calls; the builder may refine column types):
`sighting(id UUID PK, observed_by, observed_on, zone_name, sub_zone_name, area_lat, area_lon, notes, identification columns as plant_observation)`,
`sighting_participant(sighting_id FK ON DELETE CASCADE, ordinal, subject_domain, subject_slug, count, stage, PK(sighting_id, ordinal))`,
`sighting_interaction(sighting_id FK ON DELETE CASCADE, ordinal, subject_domain, subject_slug, kind, object_domain, object_slug)`,
`watch(…)` + `watch_found(watch_id FK ON DELETE CASCADE, ordinal, subject_domain, subject_slug, kind, count)`,
`story(id, written_by, title, body, written_on)`, `story_sighting(story_id FK CASCADE, sighting_id FK CASCADE, ordinal)`,
`story_watch(…)` likewise, `sighting_photo(id, sighting_id FK, date_added, resource_name)`.
Index `sighting_participant(subject_domain, subject_slug)` and `sighting(observed_by, observed_on DESC)`.

- [ ] **Step 1:** Write the ITs; run → FAIL.
- [ ] **Step 2:** Implement; each read assembles parents plus one batched child select per child table, keyed on
  the id set (as `PlantObservationEntityRepositoryRdbms.assemble` does). Run → PASS.
- [ ] **Step 3:** Seed and checksum-diff as in Task 2.
- [ ] **Step 4: Commit** — "Ecology log persists in Postgres".

### Task 8: Log commands — record, correct, delete, photos

**Files:**
- Create: `ecology-api/.../log/{LogCommand,EntryNotFoundException,UnknownParticipantException}.java`
- Create: `ecology-core/.../log/{EcologySightingCommandImpl,EcologyWatchCommandImpl,EcologyStoryCommandImpl,EcologyPhotoCommandImpl,EcologyDeleteSightingTransaction,EcologyParticipants}.java`
- Test: `ecology-core/src/test/java/com/naturalist/ecology/log/{EcologySightingCommandImplTest,EcologyWatchCommandImplTest,EcologyStoryCommandImplTest,EcologyPhotoCommandImplTest}.java`

**Interfaces (produces):**
```java
interface LogCommand {
  SightingCommand sightings(); WatchCommand watches(); StoryCommand stories(); PhotoCommand photos();
  interface SightingCommand {
    SightingId record(NaturalistName naturalist, List<Participant> participants, List<Interaction> interactions,
                      Instant observedOn, @Nullable ZoneName zone, @Nullable SubZoneName subZone, @Nullable String notes);
    void correct(NaturalistName viewer, Sighting corrected);   // same id, same owner
    void delete(NaturalistName viewer, SightingId id);
  }
  interface WatchCommand { WatchId record(NaturalistName, Participant target, Instant startedOn, Duration duration,
                      List<Watch.Found> found, @Nullable ZoneName, @Nullable SubZoneName, @Nullable String notes);
                      void correct(NaturalistName viewer, Watch corrected); void delete(NaturalistName viewer, WatchId id); }
  interface StoryCommand { StoryId write(NaturalistName, String title, String body, List<SightingId>, List<WatchId>);
                      void revise(NaturalistName viewer, Story revised); void delete(NaturalistName viewer, StoryId id); }
  interface PhotoCommand { SightingPhotoId add(NaturalistName viewer, SightingId sighting, ImageUpload upload);
                      void remove(NaturalistName viewer, SightingPhotoId photo); }
}
```
`EcologyParticipants` resolves a set of `EntityRef`s through `Catalog` in one call and answers which are
unknown. Photos store under `ImageStore` space `"ecology"`, with the existing photo sizes, through the
same store-before-persist path and usage protections as `InsectPhotoCommandImpl`.

- [ ] **Step 1:** Write the tests:
  - `record` with an uncatalogued participant throws `UnknownParticipantException`, nothing stored, counted;
    an unknown zone or a sub-zone outside its zone is refused the same way (`zoneExists`, `subZoneInZone`).
  - `correct` / `delete` / `revise` / `remove` by another naturalist and on a missing id both throw
    `EntryNotFoundException`, counted under `entryFound` and `ownedByViewer` respectively, nothing changed.
  - `write` linking another naturalist's sighting throws `EntryNotFoundException`.
  - Deleting a sighting linked by a story leaves the story with that link removed; deleting a sighting with two
    photos deletes both rows and both stored files (`ImageStore` fake records deletes).
  - `PhotoCommand.add` where the repository insert throws: the stored file is deleted, no row exists.
  Run `mvn verify -pl domains/ecology/ecology-core -am` → FAIL.
- [ ] **Step 2:** Implement. `EcologyDeleteSightingTransaction` updates linking stories, deletes photo rows, deletes
  the sighting, then deletes stored files after the database work commits. Run → PASS.
- [ ] **Step 3: Commit** — "Naturalists record, correct and delete log entries and photos".

### Task 9: Conditions

**Files:**
- Create: `ecology-api/.../log/{Conditions,LogConditions,ConditionQuery}.java`
- Create: `ecology-core/.../log/EcologyConditionQueryImpl.java`
- Test: `ecology-core/src/test/java/com/naturalist/ecology/log/EcologyConditionQueryImplTest.java`

**Interfaces (produces):**
```java
public record Conditions(@Nullable SoilProfileName soilProfile, @Nullable SoilReading soilTemperature) implements ReadModel {
    public static final Duration READING_WINDOW = Duration.ofHours(2);
    public boolean recorded();  // either part present
    public record SoilReading(BigDecimal celsius, DepthInches depth, Instant recordedAt, SensorName sensor) implements ValueObject {}
}
public record LogConditions(Map<SightingId, Conditions> sightings, Map<WatchId, Conditions> watches) implements ReadModel {
    public Conditions of(SightingId id);  // an empty Conditions when absent
    public Conditions of(WatchId id);
}
public interface ConditionQuery {
    LogConditions forEntries(Collection<Sighting> sightings, Collection<Watch> watches);
}
```
Soil profile: the sub-zone's `soilProfileName`, else the zone's soil profile without a sub-zone. Soil
temperature: the reading nearest the entry's time (a watch uses its midpoint) within `READING_WINDOW`
inclusive, from a sensor in the entry's sub-zone, else any sensor in its zone; a tie goes to the earlier reading.

- [ ] **Step 1:** Write tests: an entry 2 h from a reading gets it, 2 h 1 min does not; two readings equally near →
  the earlier; a sub-zone entry prefers its sub-zone's sensor; no zone → `recorded()` false; a page of 20 entries
  across two zones costs one zone read, one sensor read and one reading read (gate armed); `forEntries(null, …)`
  throws. Run → FAIL.
- [ ] **Step 2:** Implement with one `SubZoneQuery.forZones`, one `SensorQuery.forZones`, one
  `ReadingQuery.forZonesBetween(zones, earliest − window, latest + window)` and one soil-profile read per call.
  Run → PASS.
- [ ] **Step 3: Commit** — "Log entries show the soil and soil temperature they were recorded in".

### Task 10: Patterns

**Files:**
- Create: `ecology-api/.../log/{Pattern,PatternQuery}.java`
- Create: `ecology-core/.../log/EcologyPatternQueryImpl.java`
- Test: `ecology-core/src/test/java/com/naturalist/ecology/log/EcologyPatternQueryImplTest.java`

**Interfaces (produces):**
```java
public record Pattern(PatternSubject subject, @Nullable LocalDate firstSeen, @Nullable LocalDate lastSeen,
        List<Group> sightingsBySoil, List<Group> sightingsBySoilTemperature, List<RateGroup> watchRatesBySoil,
        List<SightingId> sightings, List<WatchId> watches) implements ReadModel {
    public static final int MINIMUM_ENTRIES = 5;
    public boolean enough();  // sightings.size() + watches.size() >= MINIMUM_ENTRIES
    public record Group(String label, Integer count, List<SightingId> entries) implements ValueObject {}
    public record RateGroup(String label, BigDecimal perTenMinutes, Duration watched, List<WatchId> entries) implements ValueObject {}
}
public sealed interface PatternSubject permits PatternSubject.Of, PatternSubject.Between { … } // one participant, or (subject, kind, object)
public interface PatternQuery { Pattern forNaturalist(NaturalistName naturalist, PatternSubject subject); }
```
Soil temperature bands: under 10 °C, 10–20 °C, over 20 °C (labels from the band, with the depth). Groups list
only entries with that condition; entries without conditions still count toward first/last seen and `enough()`.

- [ ] **Step 1:** Write tests on fixture entries: first/last seen dates; `Between(honey bee, NECTAR_FROM, plant)`
  groups sightings by soil profile with the right counts; a watch of 20 minutes finding 4 bees gives 2.0 per ten
  minutes; an empty watch gives 0 and still counts as watched time; four entries → `enough()` false, five → true;
  another naturalist's entries never appear; a subject with no entries → empty pattern, `enough()` false. Run → FAIL.
- [ ] **Step 2:** Implement over `getByNaturalistAndParticipants` (sightings, watches) plus one `ConditionQuery`
  call each. Run → PASS.
- [ ] **Step 3: Commit** — "Patterns count a naturalist's own evidence, by soil and soil temperature".

### Task 11: Console — the log pages

**Files:**
- Create: `ecology-console/src/main/java/com/naturalist/ecology/console/{LogController,LogForms}.java`
- Create: `ecology-console/src/main/jte/ecology/{log,sighting,sightingForm,watch,watchForm,story,storyForm,pattern,not-found}.jte`
- Test: `ecology-console/src/test/java/com/naturalist/ecology/console/{LogControllerWebMvcTest,LogTemplateTest}.java`
- Modify: `apps/management-console/pom.xml` (dependency + `gather-templates` line), `SecurityConfiguration` (`/log/**` authenticated, verified), the header nav ("My log"), `PackagedJarIT` expectations if it lists modules.

Routes: `GET /log` (newest first, `PageRequest.console`, sightings/watches/stories in one dated list; a footer
"Earlier sightings" linking the existing insect and plant collection pages); `GET/POST /log/sightings/new`,
`GET /log/sightings/{id}`, `GET/POST /log/sightings/{id}/edit`, `POST /log/sightings/{id}/delete`,
`POST /log/sightings/{id}/photos`; the same for watches and stories; `GET /log/patterns?subject=…[&kind=…&object=…]`.
The participant picker uses `Catalog.search` through a small JSON endpoint `GET /log/participants?q=` returning
`EntityRef` + label. Each entry page shows a conditions box ("No conditions recorded" when empty). The pattern
page shows counts, "where you saw it", "while watching" rates and "Too little to go on yet" below the minimum.

- [ ] **Step 1:** Write the slice tests (request-attribute auth, as the other `-console` slices): anonymous `GET /log`
  redirects to login; another naturalist's sighting id → 404 page with none of its notes in the body; a form with an
  uncatalogued participant re-renders with the error; the pattern page below the minimum contains
  "Too little to go on yet"; the conditions box contains "soil temperature at" followed by the fixture sensor's depth in inches. Run → FAIL.
- [ ] **Step 2:** Implement the controller, forms and templates (Pico nav overrides per
  `project_pico_nav_details_overrides`; `page.jte` stays spring-web-only). Run
  `mvn verify -pl domains/ecology/ecology-console,apps/management-console -am` → PASS, `PackagedJarIT` included.
- [ ] **Step 3:** Run the app (`mvn install -DskipTests` with the private m2, then the console), log a sighting with a
  photo in `backyard`, a watch and a story, and open the pattern page in the browser pane. Expected: conditions show
  the April 2026 soil temperature for an entry dated in that window.
- [ ] **Step 4: Commit** — "Naturalists keep a log: sightings, watches, stories and patterns".

### Task 12: Gate

- [ ] **Step 1:** `mvn verify` from the worktree root → BUILD SUCCESS.
- [ ] **Step 2:** `mvn install -DskipTests -Dmaven.repo.local=<worktree>/temp/m2 && mvn rewrite:run -Dmaven.repo.local=<worktree>/temp/m2` (no `-q`, no trailing command); keep its fixes, resolve every `/*~~>*/` marker by hand, rerun only if markers were edited.
- [ ] **Step 3:** The credential grep from `CLAUDE.md` → no output; the version grep → nothing outside the root pom.
- [ ] **Step 4:** Dispatch `observability-reviewer` with `checkout`, `base: main`, and `pin` per `CLAUDE.md`; fix main-section findings and re-dispatch until `No findings`; report "Existing code" rows to Pat untouched.
- [ ] **Step 5:** Record in `~/dev/naturalist-notes/work-tracker.md` (that repo only) the follow-ups: the Ecowitt
  external client (replaces the synthetic sensor readings), stage 2,
  project 2, project 3, the geo layer, air temperature, precipitation data, rank roll-up in patterns.
- [ ] **Step 6:** Stop for Pat's review and "commit".
