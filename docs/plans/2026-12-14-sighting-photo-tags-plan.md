# Sighting photo tags and upload-while-recording — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** "Record a sighting" takes up to ten photos, and each sighting photo records which of its sighting's participants it shows.

**Architecture:**
- `SightingPhoto` gains `List<EntityRef> shows`, stored in a new `sighting_photo_subject` child table, and held inline in the mock's JSON.
- The photo command auto-tags a photo of a one-participant sighting and gains `tag(...)`.
- Correcting a sighting prunes dropped participants from its photos' tags, in one `Transaction<SightingCorrection>`.
- The console makes the new-sighting form multipart, and gives each photo tile a "Who's in it" form.

**Tech Stack:** Java 25 records, Spring MVC + JTE (ecology-console), MyBatis + Postgres (ecology-repository-rdbms), the in-memory `TestEntitySource` mocks.

**Spec:** [2026-12-14-sighting-photo-tags-design.md](2026-12-14-sighting-photo-tags-design.md) (read it first). Parent design: [2026-12-13-ecology-domain-design.md](2026-12-13-ecology-domain-design.md).

## Global Constraints

- Root `CLAUDE.md` and `domains/CLAUDE.md` / `domains/ecology/CLAUDE.md` bind every task:
  - no `var`, no star imports;
  - argument and state checks go through the Observer: `forMethod` only for 2+ observations, one constraint per line;
  - every throw is observed first;
  - never weaken a test or gate.
- Observability rubric: `docs/observability-standards.md`. Read-side assemblers degrade (count at WARN, leave out); writes refuse.
- The ripple sites of `new SightingPhoto(...)` and `new EcologySightingPhotoEntityRepositoryRdbms(...)` are exactly:
  - `EcologyPhotoCommandImpl`
  - `EcologySightingPhotoRepositoryTest`
  - `EcologySightingEntityRepositoryRdbmsIT`
  - `EcologySightingPhotoDbo`
  - `EcologySightingPhotoEntityRepositoryRdbmsIT`
  - `EcologySightingPhotoEntityRepositoryRdbms`
  - `EcologyCatalogueSeeder`

  Re-grep after each task: a record arity change breaks every site.
- Mock/RDBMS parity: whatever the JSON mock accepts, the schema accepts, and the reverse.
- Worktree builds use `-Dmaven.repo.local=<worktree>/temp/m2`.
- Ten photos maximum per form. `max-request-size: 100MB`. `max-file-size` stays `21MB`.
- Photos on the new-sighting form: `<input type="file" name="photos" accept="image/*" multiple>`, with no `capture` attribute.
- Copy:
  - the skipped note reads "N of M photos could not be read and were not added.";
  - the too-many refusal reads "Choose at most 10 photos.";
  - a form shown again after a refusal adds "Choose the photos again." when photos had been chosen.

## Review Focus

1. **A participant dropped by an edit** while a photo is tagged with it: the photo loses that tag, and the sighting update and the photo updates commit together.
2. **A tag post naming something that is not a participant of the photo's sighting** (a forged form, or a participant removed in another tab): the post is refused without a partial write, and the page says so in words.
3. **The new-sighting form refused** (bad participant, unknown zone) after photos were chosen: nothing is stored, no files are orphaned, and the form asks for the photos again.
4. **Every photo of a multi-photo post unreadable**: the sighting still exists, and the note says "5 of 5".
5. **Deleting a sighting or a photo that has tags**: the tag rows go first, and the Postgres foreign key never refuses.

---

### Task 1: The photo carries its tags (api, mock, contract)

**Files:**
- Modify: `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/SightingPhoto.java`
- Modify: `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/JournalRepository.java` (Javadoc only)
- Modify: `domains/ecology/ecology-repository-test/src/main/resources/ecology/journal/sighting-photos.json`
- Modify: `domains/ecology/ecology-repository-test/src/main/java/com/naturalist/ecology/journal/EcologySightingPhotoRepositoryTest.java`
- Modify: every other `new SightingPhoto(` site listed under Global Constraints (pass `List.of()` for now; Tasks 2–3 replace it)
- Test: the api module's record test, if ecology-api has one for `Sighting`; otherwise put the invariant tests in `EcologySightingPhotoRepositoryTest` as refusals

**Interfaces:**
- Produces:
  - `record SightingPhoto(SightingPhotoId id, SightingId sightingId, Instant dateAdded, FileName resourceName, List<EntityRef> shows)`
  - `SightingPhoto withShows(List<EntityRef> shows)`, which returns a copy

- [ ] **Step 1: Write the failing tests**
  - `photo_withNullShows_isInvalid`, `photo_withANullTag_isInvalid` and `photo_withTheSameSubjectTwice_isInvalid`: each asserts `isNotValid()` on the invariants.
  - `update_replacesTheTags_readsThemBack` (contract): insert a photo with `shows = [first participant of its sighting]`, update it with both participants, then `getBySightings` returns both, in order.
  - In the JSON, give photo `…ec0400000001` the tag `{"domain":"insects","rank":"SPECIES","name":"battus-philenor"}` and every other photo `"shows": []`. The `TestEntitySourceTest` then proves the JSON loads.
- [ ] **Step 2: Run them and watch them fail.** Run `mvn -pl domains/ecology/ecology-api,domains/ecology/ecology-repository-test -am install -Dmaven.repo.local=$PWD/temp/m2`. Expect compile errors or failures naming `shows`.
- [ ] **Step 3: Implement.** Add the `shows` component and these invariants:
  - `noNullElements(shows,"shows")`
  - `valueObjectCollection(shows,"shows")`
  - `isTrue(showsDistinct(),"showsDistinct")`, written null-safe like `Sighting.participantsDistinct`

  Then update the Javadoc ("the participants of its sighting it shows; that they are participants is the photo command's check"), and fix each ripple site with `List.of()`.
- [ ] **Step 4: Run the same build.** Expect it to pass.
- [ ] **Step 5: Commit:** "A sighting photo names the participants it shows".

### Task 2: Tags in Postgres

**Files:**
- Modify: `domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql`. Add `DROP TABLE IF EXISTS sighting_photo_subject;` first in the drop list, and the new table after `sighting_photo`.
- Create: `deploy/migrations/2026-12-14-add-sighting-photo-tags.sql`. It must be idempotent: `CREATE TABLE IF NOT EXISTS`, plus a `RAISE NOTICE` like `2026-12-14-watch-to-stakeout.sql`.
- Create: `domains/ecology/ecology-repository-rdbms/src/main/java/com/naturalist/ecology/journal/EcologySightingPhotoSubjectDbo.java`
- Create: `.../EcologySightingPhotoTransaction.java`, modelled on `EcologySightingTransaction`.
- Modify: `EcologySightingPhotoMapper`, `EcologySightingPhotoEntityRepositoryRdbms`, `EcologySightingPhotoDbo` (`toEntity(List<EntityRef> shows)`), `EcologySightingPhotoEntityRepositoryRdbmsIT`, `EcologySightingEntityRepositoryRdbmsIT`, and `apps/test-db-seeder/.../EcologyCatalogueSeeder.java` (the constructor change).

**Table:**
```sql
CREATE TABLE sighting_photo_subject (
    photo_id       UUID         NOT NULL REFERENCES sighting_photo (id),   -- no cascade: tags go first
    ordinal        INTEGER      NOT NULL,                                  -- read back in order
    subject_domain VARCHAR(64)  NOT NULL,
    subject_rank   VARCHAR(32)  NOT NULL,
    subject_name   VARCHAR(128) NOT NULL,
    PRIMARY KEY (photo_id, ordinal),
    UNIQUE (photo_id, subject_domain, subject_rank, subject_name)
);
```

**Interfaces:**
- Consumes: `SightingPhoto.shows()` (Task 1), and `ParticipantRefCodec.rankOf` / `resolve`, the same way `EcologySightingParticipantDbo` uses them.
- Produces:
  - `EcologySightingPhotoEntityRepositoryRdbms(EcologySightingPhotoMapper mapper, EcologySightingPhotoTransaction transaction, ParticipantRefCodec codec)`
  - `EcologySightingPhotoTransaction(EcologySightingPhotoMapper mapper, ParticipantRefCodec codec)`, with `insert`, `update`, `save`, `delete(String photoId)` and `deleteBySighting(String sightingId)`. Each is `@Transactional`, deletes subject rows before photo rows, and inserts subject rows after the photo row.

- [ ] **Step 1:** The contract test from Task 1 already runs here through the IT. Add `deleteBySighting_ofAPhotoWithTags_removesBoth` to the contract test as well, so both adapters prove it. Run it, and see that it fails with the `List.of()` stub.
- [ ] **Step 2:** Implement:
  - mapper statements: `selectSubjects(Collection<String> photoIds)`, `insertSubject(EcologySightingPhotoSubjectDbo)`, `deleteSubjects(String photoId)` and `deleteSubjectsBySighting(String sightingId)`;
  - `assemble(List<EcologySightingPhotoDbo>)`, with one batched subject select per read, mirroring `EcologySightingEntityRepositoryRdbms.assemble`. It must make no select per photo: the N+1 gate checks.
- [ ] **Step 3:** Run `mvn -pl domains/ecology/ecology-repository-rdbms,apps/test-db-seeder -am install -Dmaven.repo.local=$PWD/temp/m2`. It needs the standing test database, with the schema reapplied for ecology only. Expect it to pass.
- [ ] **Step 4:** Commit: "Sighting photo tags are stored in sighting_photo_subject".

### Task 3: The photo command tags, and correcting a sighting prunes them

**Files:**
- Modify: `domains/ecology/ecology-api/.../JournalCommand.java`. Add to `PhotoCommand`:
  `void tag(NaturalistName viewer, SightingPhotoId photo, List<EntityRef> shows)`. Javadoc: replaces the tags; `@throws EntryNotFoundException` as `remove` does; `@throws InvariantViolationException` when a tag is not a participant of the photo's sighting.
- Modify: `domains/ecology/ecology-core/.../EcologyPhotoCommandImpl.java`
  - `add` tags the photo with the sole participant when the sighting has exactly one. The sighting is already loaded by `ownedBy`: keep its return value.
  - Add `tag`.
- Create: `domains/ecology/ecology-core/.../SightingCorrection.java`
  - `record SightingCorrection(Sighting sighting, List<SightingPhoto> retagged) implements Aggregate`
  - Invariants: `namedEntity(sighting)`, `noNullElements(retagged)`, `isTrue(photosBelongToSighting)` and `isTrue(tagsAreParticipants)`.
- Create: `.../EcologyCorrectSightingTransaction.java`, which `extends Transaction<SightingCorrection>`. `doExecute` runs `sightings.update(sighting)`, then `photos.update(p)` for each retagged photo.
- Modify: `EcologySightingCommandImpl.store`. Read `photos.getBySightings(Set.of(id))` once, keep the photos whose `shows` loses a subject, build a `SightingCorrection`, observe it as an `aggregate`, then `correctTransaction.execute(...)`.
- Tests: `EcologyPhotoCommandImplTest` and `EcologySightingCommandImplTest`.

**Interfaces:**
- Consumes: `SightingPhoto.withShows` (Task 1).
- Produces: `PhotoCommand.tag(...)`, used by Task 5.

- [ ] **Step 1:** Write the failing tests:
  - `add_toASightingWithOneParticipant_tagsThePhotoWithIt`
  - `add_toASightingWithTwoParticipants_leavesThePhotoUntagged`
  - `tag_withParticipantsOfTheSighting_replacesTheTags`
  - `tag_withASubjectThatIsNotAParticipant_isRefusedAndChangesNothing`
  - `tag_aStrangersPhoto_isNotFound`
  - `correct_droppingATaggedParticipant_removesItFromThePhotosTags`
  - `correct_toOneParticipant_doesNotTagUntaggedPhotos`
- [ ] **Step 2:** Run `mvn -pl domains/ecology/ecology-core -am install …`. Expect it to fail.
- [ ] **Step 3:** Implement. In `tag`, observe the arguments (`identifier`, `entityId`, `notNull` plus `noNullElements(shows)`), then `found` / `ownedBy` as `remove` does. Refuse with a state check `isTrue(sighting participants contain every tag, "tagsAreParticipants")`, and observe `namedEntity(retagged)` before `photos.update`.
- [ ] **Step 4:** Run the build, then commit: "Photos are tagged, and correcting a sighting keeps its tags true".

### Task 4: Photos on the new-sighting form

**Files:**
- Modify: `domains/ecology/ecology-console/src/main/jte/ecology/sightingForm.jte`. Add `enctype="multipart/form-data"`. Render the photo input only when the form's new `boolean photos` is true, which it is on the new form and not on edit.
- Modify: `JournalViews.SightingForm`, adding `boolean photos`. Edit passes false; new and form-again pass true.
- Modify: `JournalController`:
  - `recordSighting` gains `@RequestParam(name = "photos", required = false) List<MultipartFile> photos`.
  - It drops empty parts: a file input with nothing chosen posts one empty part.
  - More than 10 photos refuses the form with "Choose at most 10 photos.".
  - It records the sighting, then runs each photo through a new private method, extracted from `addPhoto`'s body: `PhotoOutcome addOne(MethodObserver, NaturalistName, SightingId, MultipartFile)`, where `enum PhotoOutcome { ADDED, UNREADABLE, BUSY }`. `addPhoto` is rewritten on top of it, with its behaviour unchanged.
  - Then it redirects to the sighting page with `?skipped=N&sent=M` when N > 0. `sighting(...)` maps those two params to the note text, with both parsed defensively (a bad number shows no note).
  - A refused form whose request had photos adds "Choose the photos again." to the errors.
- Modify: `apps/management-console/src/main/resources/application.yml`. Set `max-request-size: 100MB`, and update the comment: Cloudflare Free caps the body at 100 MB (ADR-027).
- Tests: `JournalControllerWebMvcTest` (use `multipart(...)`) and `JournalTemplateTest`.

- [ ] **Step 1:** Write the failing tests:
  - `recordSighting_withTwoPhotos_storesBothAndRedirects`
  - `recordSighting_withOneUnreadablePhoto_keepsTheSightingAndSaysSo` (the redirect carries `skipped=1&sent=2`, and the page shows "1 of 2 photos could not be read and were not added.")
  - `recordSighting_withElevenPhotos_isRefusedAndStoresNothing`
  - `recordSighting_refused_withPhotos_asksForThemAgain`
  - `recordSighting_withNoPhotoChosen_recordsAsBefore`
  - `editForm_hasNoPhotoInput`
  - The existing `addPhoto` tests must stay green, unchanged.
- [ ] **Step 2:** Run `mvn -pl domains/ecology/ecology-console -am install …`. Expect it to fail.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run the console build and `-pl apps/management-console`. Expect it to pass. Then commit: "Photos can be added while recording a sighting".

### Task 5: "Who's in it" on the sighting page

**Files:**
- Modify: `JournalViews`.
  - `PhotoTile` gains `String tagAction` and `List<TagChoice> tags`.
  - New `record TagChoice(String value, String label, boolean checked)`, where value is the posted `domain|rank|name` from `encode(...)`.
  - `SightingPage.participants` becomes `List<SightingParticipant>`, with new `record SightingParticipant(ParticipantLine line, List<PhotoTile> photos)`. Leave `ParticipantLine` itself unchanged, because stakeouts use it.
- Modify: `JournalController`:
  - `photoTile(...)` builds the tags from the sighting's participants;
  - `sighting(...)` builds the per-participant photo lists from `photo.shows()`, matching each photo against the participant subjects;
  - a new `@PostMapping("/sightings/{id}/photos/{photoId}/tags")` handler, `tagPhoto(...)`, reads `@RequestParam(name = "shows", required = false) List<String>`, decodes each with `refOf`, and calls `journalCommand.photos().tag(...)`;
  - an undecodable value or an `InvariantViolationException` redirects with `?error=tags`, which reads "Those tags could not be saved: an organism is no longer in this sighting.";
  - `EntryNotFoundException` gives the not-found page.
- Modify: `sighting.jte`. Under each tile, show a `<details><summary>Who's in it</summary>` form with one checkbox per participant and a "Save" button. Show each participant's tagged photos as small tiles in its list item. Use existing `journal-*` CSS. Per the Pico memory, declare `display` and `margin` on any new `details` and `summary`.
- Tests: `JournalControllerWebMvcTest` and `JournalTemplateTest`.

- [ ] **Step 1:** Write the failing tests:
  - `sightingPage_showsWhosInItCheckboxes_checkedForTaggedParticipants`
  - `sightingPage_listsATaggedPhotoUnderItsParticipant`
  - `tagPhoto_savesTheTagsAndRedirects`
  - `tagPhoto_withANonParticipant_redirectsWithTheTagsError`
  - `tagPhoto_aStrangersPhoto_isNotFound`
- [ ] **Step 2:** Run them and watch them fail. Then implement.
- [ ] **Step 3:** Run the console and management-console builds, then commit: "A sighting's photos say who is in them".

### Task 6: Docs and the full gate

- Modify: `domains/ecology/CLAUDE.md`, saying a photo's tags are participants of its sighting, checked by the photo command, and pruned on correct. Modify `domains/ecology/README.md` too, adding `shows` to `SightingPhoto` in "A sighting" diagram.
- [ ] Run `mvn install -DskipTests -Dmaven.repo.local=$PWD/temp/m2 && mvn rewrite:run -Dmaven.repo.local=$PWD/temp/m2`, then `mvn verify -pl <changed modules> -amd` and the credential grep. Fix every marker.
- [ ] Run the observability reviewer with `pin`, as in `CLAUDE.md`, until it reports no findings.
- [ ] Commit: "The ecology docs describe photo tags".
- [ ] Apply the migration to the Docker stack: `docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -f - < deploy/migrations/2026-12-14-add-sighting-photo-tags.sql`. Then rebuild it with `docker compose up --build -d`.
