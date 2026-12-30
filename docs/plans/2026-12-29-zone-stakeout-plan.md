# Zone Stakeout Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A signed-in naturalist can record, view, correct and delete a stakeout of a zone, with finds in their own words.

**Architecture:** `StakeoutInfo.target` becomes a sealed `StakeoutTarget` (an organism, or the zone the info already names) and `StakeoutFind` holds a sealed `Found` (a `Visitor`, or something `Spotted`). The repositories, commands, timeline, stories and conditions stay one stack. The console gets one new form.

**Tech Stack:** Java records, Spring MVC, JTE, MyBatis, Postgres, JUnit 5, AssertJ.

**Spec:** [`2026-12-29-zone-stakeout-design.md`](2026-12-29-zone-stakeout-design.md)

## Global Constraints

- Work only in this worktree. Every Maven command takes `-Dmaven.repo.local=$PWD/temp/m2`. No engine call while Maven runs.
- Commit nothing until Pat says so. No push, no pull request.
- Run no migration and reseed no existing database. Postgres tests run against a scratch database (Task 2).
- Do not touch `apps/naturalist-app`. Existing console URLs do not change.
- Organism stakeouts and their patterns behave as before: an existing test changes only where a constructor or a JSON shape did, never in what it asserts.
- No `var`, star import, `UUID.randomUUID()` or named credential. Never weaken a test or a gate.
- Every method checks its arguments through the `Observer`; chained, one constraint per line.
- The observability reviewer stays on hold.
- Words at most 200 characters. Places: `UNDER_A_LEAF`, `ON_A_PLANT`, `IN_THE_SOIL`, `ON_THE_GROUND`, `IN_A_TREE`, `IN_THE_AIR`.

## Review Focus

1. One find whose words contain a comma ("tiny beetle, eating a leaf") stays one find with its whole text. Spring splits a single posted value at commas when it binds a `List<String>`. (Task 4)
2. A name typed in the organism search but not picked from the list is refused in words, never silently dropped. (Task 4)
3. A row with only a place or a count is refused in words, never silently dropped. (Task 4)
4. Two identical rows are refused with a sentence that says so, not the generic refusal. (Task 4)
5. A zone stakeout whose zone is no longer shared still opens, shows no zone name, and can be corrected. (Tasks 3 and 4)

---

### Task 1: The model, with every existing reader moved to it

**Files:**
- Create, in `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/`: `StakeoutTarget.java`, `Found.java`, `LookedWhere.java`
- Modify there: `Stakeout.java`, `StakeoutInfo.java`, `StakeoutFind.java`
- Modify the readers: `EcologyStakeoutCommandImpl`, `EcologyPatternQueryImpl` (core); `EcologyStakeoutInfoRepositoryMock` (repository-test); `EcologyStakeoutInfoDbo`, `EcologyStakeoutFindDbo` (rdbms); `JournalController` (console)
- Modify the seeds: `ecology/journal/stakeouts.json`, `stakeout-finds.json`
- Test: `ecology-api/.../StakeoutTest.java`

**Interfaces — produces:**

```java
public sealed interface StakeoutTarget extends ValueObject {
    @Nullable EntityRef organism();                       // the organism watched, null for a zone
    record OfOrganism(Participant participant) implements StakeoutTarget
    record OfZone() implements StakeoutTarget             // the zone is StakeoutInfo.zone
}
public sealed interface Found extends ValueObject {
    @Nullable EntityRef subject();
    @Nullable Integer count();
    record Visitor(EntityRef subject, InteractionKind kind, Integer count) implements Found
    record Spotted(@Nullable EntityRef subject, @Nullable String words, @Nullable LookedWhere where,
                   @Nullable Integer count) implements Found { public static final int MAX_WORDS_LENGTH = 200; }
}
public enum LookedWhere { ...; public String label() }    // "under a leaf", "on a plant", "in the soil",
                                                          // "on the ground", "in a tree", "in the air"
record StakeoutFind(StakeoutFindId id, StakeoutId stakeoutId, Found found)
    static StakeoutFind of(StakeoutId, EntityRef subject, InteractionKind kind, Integer count)   // a Visitor, as today
    static StakeoutFind spotted(StakeoutId, @Nullable EntityRef, @Nullable String words, @Nullable LookedWhere, @Nullable Integer count)
    @Nullable EntityRef subject()                         // found.subject()
StakeoutInfo.target : StakeoutTarget
    static StakeoutInfo of(...)                           // unchanged signature: wraps the Participant in OfOrganism
    static StakeoutInfo ofZone(NaturalistName observedBy, Instant startedOn, Duration duration, ZoneId zone,
                               @Nullable SubZoneName subZone, @Nullable String notes)
    StakeoutInfo withTarget(StakeoutTarget)
Stakeout.target() : StakeoutTarget
```

Both sealed interfaces carry `@JsonTypeInfo(use = NAME, property = "type")` with `@JsonSubTypes`, as `CladeInfo.Placement` does: `ORGANISM` / `ZONE`, `VISITOR` / `SPOTTED`. The property is `type` because a `Visitor` already has a `kind`.

- [ ] **Step 1: Write the failing tests** in `StakeoutTest`, each asserting the violated rule by name in the style of that class:
  - `aZoneStakeout_withNoFinds_isValid`
  - `aZoneStakeout_withoutAZone_isRefused` → `watchedZoneGiven`
  - `aZoneStakeout_withAVisitor_isRefused` and `anOrganismStakeout_withSomethingSpotted_isRefused` → `findsMatchTarget`
  - `spotted_inWordsOnly`, `spotted_namedOnly`, `spotted_namedAndDescribed`, `spotted_withoutACountOrPlace` → no violations
  - `spotted_withNeitherNameNorWords_isRefused`, and the same with blank words → `namedOrDescribed`
  - `spotted_wordsOf200Characters_areAccepted`, `spotted_wordsOf201Characters_areRefused` → `words`
  - `spotted_countZero_isRefused` → `countPositive`
  - `twoSpotted_withTheSameOrganismWordsAndPlace_areRefused` → `findsDistinct`
  - `oneOrganismSpottedInTwoPlaces_isAccepted`
- [ ] **Step 2: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/ecology/ecology-api -am test`. Expected: test compilation fails, `Spotted` is unknown.
- [ ] **Step 3: Implement the model.** `watchedZoneGiven` lives on `StakeoutInfo`; `findsMatchTarget` and `findsDistinct` on `Stakeout`; `namedOrDescribed` on `Spotted`. `findsDistinct` keys a visitor by subject and kind and a spotted find by subject, words and place. `targetNotFound` stays, for an organism target.
- [ ] **Step 4: Move the readers with no change in behaviour.** Match on `target().organism()` and `subject()` where null simply means no match (mock, patterns); `switch` on the sealed type where the kinds differ (Dbos, console). The second kind's console wording comes in Task 4 and its columns in Task 2: until then those two switches refuse it through the `Observer`. In the seeds, wrap the target as `{"type": "ORGANISM", "participant": {...}}` and the find as `{"found": {"type": "VISITOR", "subject": ..., "kind": ..., "count": ...}}`; no row is added.
- [ ] **Step 5: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/ecology/ecology-api -amd -am test` in the background. Expected: PASS, the existing stakeout and pattern tests included.

### Task 2: Storage

**Files:**
- Create: `deploy/migrations/2026-12-29-zone-stakeouts.sql`, `apps/test-db-seeder/src/test/java/com/naturalist/seeder/ZoneStakeoutsMigrationIT.java`
- Modify: `domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql`, `EcologyStakeoutInfoDbo`, `EcologyStakeoutFindDbo`, `EcologyStakeoutFindMapper`
- Test: `EcologyStakeoutInfoRepositoryTest`, `EcologyStakeoutFindRepositoryTest` (the shared contracts)

**Interfaces — produces:** columns `stakeout_find.words VARCHAR(200)` and `stakeout_find.looked_where VARCHAR(16)`, and:

```sql
-- stakeout: target_domain, target_rank, target_name lose NOT NULL
CONSTRAINT stakeout_target_or_zone CHECK (
    (target_domain IS NOT NULL AND target_rank IS NOT NULL AND target_name IS NOT NULL)
    OR (target_domain IS NULL AND target_rank IS NULL AND target_name IS NULL
        AND target_count IS NULL AND target_stage IS NULL AND zone_id IS NOT NULL))
-- stakeout_find: subject_domain, subject_rank, subject_name, kind, count lose NOT NULL
CONSTRAINT stakeout_find_visitor_or_spotted CHECK (
    (kind IS NOT NULL AND count IS NOT NULL AND words IS NULL AND looked_where IS NULL
        AND subject_domain IS NOT NULL AND subject_rank IS NOT NULL AND subject_name IS NOT NULL)
    OR (kind IS NULL AND (
        (subject_domain IS NOT NULL AND subject_rank IS NOT NULL AND subject_name IS NOT NULL)
        OR (subject_domain IS NULL AND subject_rank IS NULL AND subject_name IS NULL AND words IS NOT NULL))))
```

- [ ] **Step 1: Write the failing contract tests.** They insert their own rows, so the seeds, and every test that counts them, stay as they are:
  - info: `insert_aZoneStakeout_readsBackEqual`; `getByNaturalistAndParticipants_matchesAnOrganismSpottedInAZoneStakeout`; `getByNaturalistAndParticipants_aZoneStakeoutThatDidNotSpotIt_isLeftOut`
  - find: `insert_spottedInWordsOnly_readsBackEqual`; `insert_spottedWithEveryPart_readsBackEqual`; `update_namingASpottedFind_keepsItsWords`
- [ ] **Step 2: Run the mock side** (`-pl domains/ecology/ecology-repository-test -am test`). Expected: PASS already, since the mock stores entities. The Postgres side is what fails.
- [ ] **Step 3: Change the schema, Dbos and mapper.** A row with no `target_domain` reads as `OfZone`; a row with no `kind` reads as `Spotted`. A stored reference the codec cannot resolve reads as an invalid find (`found` null), never as words only, so that saving an edit cannot erase a stored name.
- [ ] **Step 4: Make the scratch database.** `createdb` a database named `naturalist_test_zone_stakeout` on the local test server, and seed it with this checkout's `test-db-seeder`. Export `NATURALIST_TEST_JDBC_URL` for it on every later Postgres run. `naturalist_test` is not touched.
- [ ] **Step 5: Run the Postgres contract**: `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/ecology/ecology-repository-rdbms -am verify`. Expected: PASS.
- [ ] **Step 6: Write `ZoneStakeoutsMigrationIT`** in the shape of `SightingPhotoShareMigrationIT`, with the two tables as they stand today pinned in the test and one organism stakeout with one find:
  - `leavesColumnsAsEcologySqlDefinesThem`, `leavesTheStoredStakeoutUnchanged`, `runAgain_changesNothing`
  - `acceptsAZoneStakeoutAndAFindInWords`
  - `refusesAStakeoutWithNeitherTargetNorZone`, `refusesAFindWithNeitherNameNorWords`, `refusesAVisitorWithWords`
- [ ] **Step 7: Write the migration** as one `DO` block with the header comment the other scripts carry (what changes, that running it again changes nothing, stop the app first, run by hand). Run the test. Expected: PASS.

### Task 3: The command and the patterns

**Files:**
- Modify: `EcologyStakeoutCommandImpl.java`, `EcologyPatternQueryImpl.java`, and the Javadoc of `JournalCommand` and `PatternQuery` where it says what a target is
- Test: `EcologyStakeoutCommandImplTest`, `EcologyPatternQueryImplTest`, `EcologyTimelineQueryImplTest`, `EcologyConditionQueryImplTest`, `EcologyStoryCommandImplTest`

**Interfaces — consumes:** Task 1. **Produces:** `correct` refuses with the rule `targetKindUnchanged` (`InvariantViolationException`).

- [ ] **Step 1: Write the failing tests.**
  - command: `record_aZoneStakeout_storesItsFinds`; `record_anEmptyZoneStakeout_isKept`; `record_inAZoneTheNaturalistMayNotUse_throwsUnknownZone`; `record_spottingAnOrganismNotInTheCatalogue_throwsUnknownParticipant`; `record_findsInWordsOnly_asksTheCatalogueNothing`; `correct_namingAFind_keepsItsWords`; `correct_aZoneNoLongerShared_isAccepted`; `correct_fromAZoneToAnOrganism_isRefused` and the reverse → `targetKindUnchanged`; `correct_anotherNaturalistsZoneStakeout_throwsEntryNotFound`; `delete_aZoneStakeout_removesItsFinds`
  - patterns: `of_anOrganismSpottedInAZoneStakeout_isSeenButGivesNoRate` (dates and entries include it, `stakeoutRatesBySoil` empty); `of_spottedWithoutACount_countsAsSeen`; `between_aZoneStakeout_isNotConsidered`
  - one each: the timeline lists a zone stakeout, conditions are looked up from its zone, a story links it
- [ ] **Step 2: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/ecology/ecology-core -am test`. Expected: FAIL on `targetKindUnchanged` and on the find without a count.
- [ ] **Step 3: Implement.** `store` compares the stored and corrected target's class. `requireKnown` collects only the references present and skips the catalogue when there are none. In the patterns a spotted find without a count is seen; only `OfOrganism` stakeouts reach the rates.
- [ ] **Step 4: Run again.** Expected: PASS.

### Task 4: The journal's screens

**Files:**
- Create: `ecology-console/src/main/java/com/naturalist/ecology/console/ZoneStakeoutForm.java`, `ecology-console/src/main/jte/ecology/zoneStakeoutForm.jte`
- Modify: `JournalController.java`, `JournalForms.java` (share its field readers), `JournalViews.java`, `stakeout.jte`, `journal.jte`, `organism.jte`, `placeFields.jte`
- Test: `JournalControllerWebMvcTest`; create `ZoneStakeoutFormTest`

**Interfaces — produces:**
- `GET` and `POST /journal/stakeouts/zone/new` (`?zone=` preselects). `POST /journal/stakeouts/{id}/edit` with `params = "watch=zone"` takes the zone form; the existing handler keeps every other post. `GET /journal/stakeouts/{id}/edit` picks the form by the stored target.
- `static ZoneStakeoutForm of(MultiValueMap<String, String> posted)`: the handler takes the raw map, so no text is split at a comma.
- Posted names: `watch=zone`, `startedOn`, `minutes`, `zone`, `subZone`, `notes`, and per row `spottedWords`, `spottedRef`, `spottedTyped`, `spottedWhere`, `spottedCount`.
- `organism.jte` gains `@param String typedName = ""`: when set, the search box posts under that name. `placeFields.jte` gains `@param boolean required = false`.

- [ ] **Step 1: Write the failing form tests** in `ZoneStakeoutFormTest`:
  - `wordsWithAComma_stayOneFind`: one row, `"tiny beetle, eating a leaf"`, gives one find with exactly that text
  - `aRowLeftBlank_isIgnored`; `aBlankCount_isNoCount`
  - refusals, with these sentences:

| Input | Sentence |
|---|---|
| no zone | `Pick the zone you watched.` |
| a name typed, not picked | `Pick "beetle" from the list, or put it in your own words.` |
| only a place or a count | `Say what you saw, in your own words or by its name.` |
| words over 200 characters | `Your words for something you saw can be at most 200 characters.` |
| a count that is not a whole number of 1 or more | `How many you saw must be a whole number, 1 or more, or left blank.` |
| two identical rows | `You listed "ant" twice in the same place. Keep one and change how many.` |

- [ ] **Step 2: Write the failing page tests** in `JournalControllerWebMvcTest`: recording and landing on the page; an empty one showing `Nothing came. That is worth knowing too.`; the page showing words, name and place; the edit form refilled; naming a find by editing; a refused form keeping every row as typed; `?zone=` preselecting; no zones showing the add-a-zone link and no form; the journal row `Watched Front Yard for 10 minutes`; a zone no longer shared showing no name and still saving; another naturalist's giving 404; signed out going to the login; deleting; and `newStakeoutForm_isUnchanged`.
- [ ] **Step 3: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/ecology/ecology-console -am test`. Expected: FAIL, no such page.
- [ ] **Step 4: Build the form and handlers.** Heading "Watch a place", 10 minutes to start, the fields and hint as the design draws them. `/journal` gets a "Watch a place" button. "Add a zone" links to `/zones/new?then=zone-stakeout`.
- [ ] **Step 5: Word a zone stakeout wherever one is shown.** `stakeoutTitle` takes the zone names already read for the page, and the timeline, the pattern's entries and the story form each read the names of all their zones once, never one per row. A find reads as its name, then its words in brackets, or its words alone; then its place; then `× n` only when counted. The page lists it under "What you saw".
- [ ] **Step 6: Run again.** Expected: PASS.

### Task 5: The way in from a zone

**Files:** modify `domains/zone/zone-console` `ZoneForms.java`, `ZonesController.java`, `zone.jte`; test `ZonesControllerWebMvcTest`

- [ ] **Step 1: Write the failing tests:** `add_thenZoneStakeout_redirectsToTheZoneStakeoutForm` (`/journal/stakeouts/zone/new?zone=<id>`), and `zone_linksToWatchThisZone` for an owned zone and for one shared by another naturalist.
- [ ] **Step 2: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/zone/zone-console -am test`. Expected: FAIL.
- [ ] **Step 3: Implement.** `THEN_ZONE_STAKEOUT = "zone-stakeout"` in all three switches. "Watch this zone" is always on the zone page, beside the "Who visits what" link: "Record a stakeout here" appears only after adding a zone from the journal, so it cannot carry it.
- [ ] **Step 4: Run again.** Expected: PASS.

### Task 6: Documentation and the gates

- [ ] **Step 1:** Update `domains/ecology/CLAUDE.md` (vocabulary: Stakeout, StakeoutInfo, StakeoutFind, `StakeoutTarget`, `Found`, `LookedWhere`; the new rules; patterns; the form's address), and the design's status line.
- [ ] **Step 2:** `mvn -Dmaven.repo.local=$PWD/temp/m2 install -DskipTests`, then `mvn -Dmaven.repo.local=$PWD/temp/m2 rewrite:run` on the changed modules. Review `git diff`, resolve every marker by hand.
- [ ] **Step 3:** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl <changed modules> -amd verify` in the background, against the scratch database. Expected: BUILD SUCCESS.
- [ ] **Step 4:** The credential grep from the root `CLAUDE.md`. Expected: no output.
- [ ] **Step 5:** Run the app on a spare port against the scratch database, and record, name, correct and delete a zone stakeout in the browser. The stack on port 8080 is not touched.
- [ ] **Step 6:** Review of the whole branch by one fresh reviewer; fix what holds up. Then report to Pat, who decides on the commit, the migration, reseeding `naturalist_test`, and dropping the scratch database.
