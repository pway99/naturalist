# Identify while adding a sighting — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A naturalist recording a sighting can identify one participant from a photo; the photo stays private to the
journal, tagged with the organism; rank pages show the naturalist their own journal privately; a tagged photo can be
submitted for review and, once Pat approves it, copied to the organism's public page.

**Architecture:** The journal is the intake and public organism pages are the curated set (Pat's rulings, appended to
the design). The identification pipeline names organisms and writes ranks only; ecology-core runs identify-then-record
behind a journal command, and `/identify` and the species pages' Observe / Add photo all record into the journal. Rank
pages render a private "Your journal" section and My collection counts journal sightings. Every photo moves into one
`photos` domain served from `/photos/{id}` with an owner check. Sharing is a status on the sighting photo, a review queue
under `/admin/photo-reviews`, and an ecology port (`SharedPhotoReceiver`) through which an approved photo is listed on
the organism page by reference to the same stored photo.

**Tech Stack:** Java 25 records, Spring Boot 4 / Spring MVC, JTE, MyBatis + Postgres (rdbms adapters), JUnit 5,
OpenRewrite gates.

**Spec:** `docs/plans/2026-12-15-identify-while-adding-a-sighting-design.md` (approved by Pat 2026-12-15).
Background: `domains/identification/CLAUDE.md`, `domains/ecology/CLAUDE.md`, and the plan
`docs/plans/2026-12-14-sighting-photo-tags-plan.md` (how a sighting-photo column/table was added end to end).

## Global Constraints

- Root `CLAUDE.md` non-negotiables: typed ids, UUIDv7 via `*Id.create()`, no raw `UUID` across a boundary, records,
  no `var`, no star imports, IntelliJ format, versions only in the root pom, never name a credential, no "Service" suffix.
- DAG: api modules never depend on another domain's api. `ecology-core → identification-api` is a new core-to-api edge
  (rule 2); organism consoles and identification-console gain `ecology-api` (console reads another domain's api, as
  `eol-console → library-api`). Record every new edge in the root `CLAUDE.md` DAG and the domain CLAUDE.md files.
- One stored file per photo: never copy photo bytes between domains; reference the `PhotoId`.
- `docs/observability-standards.md`: argument checks through the Observer; a not-kept identification is an outcome
  (counted at INFO), never an error; every caught exception noticed.
- The N+1 gates: one batched read per page; no select in a loop. New read ports take `PageRequest` (paged-queries rule).
- Mock/RDBMS parity: every new column is in `ecology.sql` (with its DROP order), a dated migration in
  `deploy/migrations/`, the DBO + mapper, the mock repository, the TestEntitySource JSON, and `EcologySchemaDriftIT`.
- Record arity changes ripple repo-wide (every `new Foo(...)`, JSON, JTE): grep the whole repo, not only this plan's files.
- The model call costs money: one identification per save at most; the form never retries one.
- Copy (verbatim):
  - Toggle labels: `Search` / `Identify from a photo`.
  - Section heading: `Your journal (only you see this)`.
  - Share button: `Share on this page`; statuses shown: `Submitted for review`, `Shared`, `Returned: <note>`.
  - No VISION: `Identifying from a photo needs identification access.`
  - Second identify row: `Identify one organism per save. Add the others by editing the sighting.`
- Maven in this worktree always with `-Dmaven.repo.local=$PWD/temp/m2`. Never write the shared standing test DB.
- Gate per PR: scoped `verify -pl <changed> -amd`, `install -DskipTests`, `rewrite:run` (no `-q`), the credential grep,
  then the observability reviewer.

## Review Focus

1. A hand-made POST with an identify row from a naturalist **without VISION** → refused with the copy above, no model
   call, nothing saved. (Task 7: `recordSighting_identifyRowWithoutVision_refusedWithoutCall`.)
2. A save whose other fields are invalid (unknown search organism, bad zone, bad date) → errors shown and **no
   identification spent**. (Task 6: `recordIdentified_invalidSearchRow_neverIdentifies`.)
3. The identified organism equals a Search row → one participant, not a `participantsDistinct` refusal after paying.
   (Task 6: `recordIdentified_sameAsSearchRow_mergesIntoOne`.)
4. Another naturalist or anonymous asking for a private photo (`/photos/{id}`) or viewing a rank page → never sees
   someone else's journal. (Task 14: `photo_private_otherNaturalist404`; Task 12:
   `rankPage_otherNaturalistsSightings_neverShown`.)
5. The shared listing never carries zone, sub-zone, grid cell or notes. (Task 20:
   `approve_sharedObservation_carriesNoPlace`.)

---

## PR 1 — Name-only identification and arachnid participants

### Task 1: Arachnids can be journal participants

**Files:**
- Create: `domains/arachnids/arachnids-core/src/main/java/com/naturalist/arachnids/ArachnidsEntityRefResolver.java`
  (copy `PlantsEntityRefResolver`).
- Modify: `apps/management-console/.../console/ecology/EcologyConfiguration.java` (add `new ArachnidsDomain().value()` to
  the codec's domain set), `domains/ecology/ecology-repository-test/.../EcologyParticipantRefCodecMock.java` (same),
  and the composite resolver wiring if it lists resolvers explicitly.
- Test: `ArachnidsEntityRefResolverTest` (arachnids-core); `EcologyParticipantRefCodecTest`-style case in
  management-console.

**Interfaces:** Produces: arachnid `EntityRef`s resolve and encode as participants (`arachnids|species|misumena-vatia`).

- [ ] **Step 1:** Write `resolve_arachnidSpecies_answersItsRank` and `codec_arachnidRef_supported` (rank stored as the
  resolver answers, `supports` true).
- [ ] **Step 2:** Run; expected FAIL (no resolver, unsupported domain).
- [ ] **Step 3:** Implement; also make `/journal/participants?q=` find arachnids (whatever the picker search reads).
- [ ] **Step 4:** Run arachnids-core, ecology-repository-test, management-console tests; PASS.
- [ ] **Step 5:** Commit.

### Task 2: The pipeline takes a keep mode and reports the machine identification

**Files:**
- Modify: `domains/identification/identification-api/.../IdentificationCommand.java`,
  `IdentificationOutcome.java`, `PlacedAnswer.java`; `identification-core/.../IdentificationCommandImpl.java`;
  `identification-console` test double `ScriptedIdentificationCommand`; `domains/identification/CLAUDE.md`.
- Test: `IdentificationCommandImplTest`, `IdentificationTypesTest`.

**Interfaces:**
- Produces:
  - `enum IdentificationCommand.Keep { PHOTO, NAME_ONLY }`.
  - `IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist,
    String target, @Nullable String notes, @Nullable GridCell area, Keep keep)`; the existing six-argument method
    becomes a `default` calling it with `Keep.PHOTO`.
  - `IdentificationOutcome.Received(EntityRef landing, @Nullable String routingNote, Boolean checkedAgainstEol,
    Identification identification)` — the model's `proposed.toIdentification()`, for both modes.
  - `PlacedAnswer.storedFile` becomes `@Nullable FileName`; null means name only.
- NAME_ONLY in `handOff`: no `imageStore.move`; `PlacedAnswer` gets `storedFile = null`; the staged photo is deleted
  from `STAGING_SPACE` when the hand-off ends, kept or failed (`discardStored`). PHOTO is unchanged.

- [ ] **Step 1:** Tests: `identify_nameOnly_movesNothingAndDeletesStaged` (fake receiver sees `storedFile == null`,
  staging empty after, receiver space empty), `identify_nameOnly_receiverFails_stagedDeleted`,
  `identify_received_carriesTheModelsIdentification` (confidence, evidence, alternatives equal the reply's),
  `identify_sixArguments_keepsThePhoto` (move happens as today).
- [ ] **Step 2:** Run; FAIL.
- [ ] **Step 3:** Implement. Count the mode as a tag on the existing outcome observation only if the standards'
  existing tag set allows; otherwise no new metric.
- [ ] **Step 4:** Run identification-api/core/console tests and `IdentificationWiringTest`; PASS.
- [ ] **Step 5:** Commit.

### Task 3: The insects receiver writes ranks only when the photo is not kept

**Files:** `insects-api/.../CatalogIdentification.java` (image and observation `@Nullable`, rule
`observationAndImageTogether`: both null or both present), `insects-core/.../InsectIdentificationReceiver.java`
(`prepare` builds no observation or image when `storedFile == null`), `InsectCatalogIdentificationTransaction.java`
(skip the two inserts when null). Ripple: every `new CatalogIdentification(` in the repo.

**Interfaces:** Consumes Task 2's nullable `storedFile`. Produces: `commit` returns the identified rank's `EntityRef` in
both modes.

- [ ] **Step 1:** Tests: `prepare_nameOnly_buildsNoObservationOrImage`, `commit_nameOnly_newSpecies_rankWrittenNoPhoto`
  (species readable, no observation, no image), `aggregate_imageWithoutObservation_isInvalid`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** insects-core + insects-console tests PASS. **Step 5:** Commit.

### Task 4: The arachnid and plant receivers do the same

**Files:** `ArachnidCatalogIdentification`, `ArachnidIdentificationReceiver`,
`ArachnidCatalogIdentificationTransaction`, and the three `Plant*` twins. Same rule name
`observationAndImageTogether`.

- [ ] **Step 1:** Tests in each core: `prepare_nameOnly_buildsNoObservationOrImage`,
  `commit_nameOnly_newFamilyAndSpecies_ranksWrittenNoPhoto`, `aggregate_imageWithoutObservation_isInvalid`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** arachnids-core, plants-core PASS. **Step 5:** Commit.

### Task 5: Consoles can see VISION

**Files:** `apps/management-console/.../auth/NaturalistHeaderInterceptor.java` (request attribute
`naturalist.hasVision`, `Boolean`, true when the principal carries the `VISION` authority); its test.

- [ ] **Step 1:** Test `preHandle_naturalistWithVision_setsHasVision`, `..._withoutVision_false`, `..._anonymous_false`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit; PR 1 gate.

---

## PR 2 — The journal is the intake

### Task 6: The journal records a sighting with one identified participant

**Files:**
- Modify: `domains/ecology/ecology-api/.../JournalCommand.java` (new method on `SightingCommand`), new api types below;
  `ecology-core/pom.xml` (+ `identification-api`); `EcologySightingCommandImpl.java` (or a new package-private
  `EcologyIdentifiedSightingCommand` it delegates to); `ecology-test-context` (fake `IdentificationCommand`);
  root `CLAUDE.md` DAG; `domains/ecology/CLAUDE.md`.
- Test: `EcologyIdentifiedSightingTest` (ecology-core).

**Interfaces:**
- Produces (ecology-api, package `com.naturalist.ecology.journal`):
  - `record IdentifyRow(ImageUpload photo, String target, @Nullable Integer count, @Nullable String stage)
    implements ValueObject` (`target` notBlank, at most 200; `stage` at most 40).
  - `sealed interface IdentifiedSighting` with `record Recorded(SightingId id, EntityRef identified,
    @Nullable String routingNote)` and `record NotKept(String reason, @Nullable String scientificName,
    @Nullable String commonName, @Nullable String modelNote, @Nullable String addressSeen)` (reason = the pipeline's
    `NotKept.Reason` name; ecology-api must not import identification-api).
  - `IdentifiedSighting SightingCommand.recordIdentified(NaturalistName naturalist, List<Participant> searched,
    List<Interaction> interactions, Instant observedOn, @Nullable ZoneId zone, @Nullable SubZoneName subZone,
    @Nullable String notes, IdentifyRow row)`; throws what `record` throws, plus `IdentificationRefused` (kernel) as is.
  - `IdentifiedSighting SightingCommand.correctIdentified(NaturalistName viewer, SightingId id,
    UnaryOperator<Sighting> change, IdentifyRow row)` for the edit form, same order of steps.
- Behaviour, in order: (1) the same checks `record` runs today — known participants, known zone, the would-be
  sighting's invariants except `participantsNotEmpty` — and none of them spends an identification; (2)
  `identificationCommand.identify(row.photo(), new ImageMetadata(null, null), naturalist, row.target(), null, null,
  Keep.NAME_ONLY)`; (3) `NotKept` → return `IdentifiedSighting.NotKept`, nothing written; (4) `Received` → the landing
  becomes a participant with the row's count and stage, merged into an equal search participant (the search row's count
  and stage win when set); the sighting is recorded with `identification = received.identification()`; the photo is
  added through `PhotoCommand.add` and tagged `shows = [landing]`.
- Interactions may not name the identified participant (they are checked in step 1 against the search rows only).

- [ ] **Step 1:** Tests: `recordIdentified_received_participantPhotoAndIdentificationSaved`,
  `recordIdentified_notKept_nothingSaved`, `recordIdentified_invalidSearchRow_neverIdentifies` (fake counts zero
  calls), `recordIdentified_sameAsSearchRow_mergesIntoOne`, `recordIdentified_refused_propagatesNothingSaved`,
  `recordIdentified_onlyTheIdentifyRow_isEnough` (no search rows), `correctIdentified_addsTheIdentifiedParticipant`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** ecology modules PASS. **Step 5:** Commit.

### Task 7: The sighting form's toggle

**Files:** `ecology-console`: `participantRow.jte` (toggle; identify fields), `sightingForm.jte`, `pickerScript.jte`
(toggle hides the search box and shows the photo and target fields; only one row may be in identify mode at a time),
`JournalForms.java` (parse), `JournalViews.java` (`SightingForm.canIdentify`, `ParticipantRow.mode`),
`JournalController.java` (`recordSighting` and `correctSighting`), `JournalControllerTestConfig`.
Field names: a parallel `participantMode` list (`search` | `identify`) aligned with `participantRef`,
`participantCount`, `participantStage`; single fields `identifyPhoto` (file) and `identifyTarget`.
`GET /journal/sightings/new?organism=<encoded ref>` pre-fills one Search row (used by Task 9).

**Interfaces:** Consumes Task 5's `naturalist.hasVision`, Task 6's `recordIdentified` / `correctIdentified`.
- One identify row → `recordIdentified`; `Recorded` → redirect to the sighting, the routing note as a flash attribute
  `routed` rendered on the sighting page; `NotKept` → the form again (422) with the reason's sentence, the model's
  answer and every other input, the row switched to Search.
- Edit form: the toggle shows while the sighting has no identification yet.
- Refusals map as `IdentificationController` maps them (rate, budget, busy, unplaceable, unreadable, image refused).

- [ ] **Step 1:** WebMvc tests: `newSighting_withVision_showsToggle`, `newSighting_withoutVision_noToggle`,
  `newSighting_organismParam_prefillsRow`, `recordSighting_identifyRow_redirectsToSighting`,
  `recordSighting_notKept_formAgainWithModelsAnswer`, `recordSighting_identifyRowWithoutVision_refusedWithoutCall`,
  `recordSighting_twoIdentifyRows_refused`, `recordSighting_budgetExhausted_formAgain`,
  `editSighting_alreadyIdentified_noToggle`, `editSighting_identifyRow_addsParticipant`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** ecology-console PASS. **Step 5:** Commit.

### Task 8: `/identify` records into the journal

**Files:** `identification-console` (`IdentificationController`, its templates, pom + `ecology-api`: a console may
read another domain's api, as `eol-console → library-api`), `IdentificationControllerTestConfig`; per-domain
`routed.jte` banners move to the sighting page (Task 7's `routed` flash).

**Interfaces:** Consumes `JournalCommand.sightings().recordIdentified(me, List.of(), List.of(), observedOn, null, null,
notes, new IdentifyRow(photo, target, null, null))` with `observedOn` = the photo's capture time, else now.
- `Recorded` → redirect to `/journal/sightings/{id}` (the Share button arrives in PR 5). `NotKept` → the page as today.
  Nothing reaches a public page.

- [ ] **Step 1:** Tests: `identify_kept_redirectsToNewSighting`, `identify_kept_noPublicImage`,
  `identify_notKept_pageAsToday`; update `IdentifyRoutingTest` (management-console) so each target lands as a journal
  participant in the right domain (insect, spider, geranium).
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 9: Observe and Add photo on species pages open the journal

**Files:** insects-console and plants-console species templates and controllers (the `/{name}/observe`,
`/{name}/images`, `/{name}/notes` handlers and their forms), arachnids species template (new links);
`ObservedAccessDeniedHandler.MEMBER_WRITES` (drop the removed paths); insects-api/plants-api commands left without
callers are deleted (`InsectCommand.PhotoCommand.add`, `SightingCommand.record`, and the plant twins) unless another
caller remains.

**Interfaces:** Observe and Add photo become links to `/journal/sightings/new?organism=<ref>` (the photo input is on that
form). Signed out, they lead to login as today.

- [ ] **Step 1:** Tests per console: `speciesPage_observeLinksToJournal`, `speciesPage_addPhotoLinksToJournal`; the
  removed POSTs answer 404/405; app security tests updated for `MEMBER_WRITES`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 10: The pipeline keeps names only

With Tasks 8 and 9 nothing asks for `Keep.PHOTO`. Remove it: `Keep`, the seven-argument overload and `storedFile` go;
the receivers never build an observation or image; `CatalogIdentification` and the two twins lose `image` and
`observation`; the transactions lose their two inserts; `domains/identification/CLAUDE.md` says the pipeline writes
names and ranks only.

- [ ] **Step 1:** Adjust Tasks 2–4's tests to the one mode; delete PHOTO-only tests.
- [ ] **Step 2:** Implement. **Step 3:** identification, insects, arachnids, plants, management-console PASS.
- [ ] **Step 4:** Commit; PR 2 gate.

---

## PR 3 — Your journal on rank pages, and My collection

### Task 11: Sightings of one organism, paged

**Files:** `JournalQuery.SightingQuery` + `JournalRepository.SightingRepository`
(`Page<Sighting> forNaturalistAndParticipant(NaturalistName observedBy, EntityRef participant, PageRequest page)`,
newest first by `observed_on`, then id), and `Set<EntityRef> SightingQuery.participantsOf(NaturalistName observedBy,
DomainId domain)` (input-bounded by one naturalist's journal; one select); the mock, the rdbms repository and mapper
(`LIMIT n+1`, `sighting_participant_subject_idx`), the contract tests in `ecology-repository-test`.

- [ ] **Step 1:** Contract tests: `forNaturalistAndParticipant_onlyOwnersSightingsOfThatRef_newestFirst`,
  `..._pages`, `..._nullArguments_refused`, `participantsOf_distinctRefsOfThatDomain`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement mock + rdbms. **Step 4:** PASS (rdbms IT only where the standing DB
  has the schema; otherwise note it for Pat, never reseed). **Step 5:** Commit.

### Task 12: The private section on every rank page

**Files:** insects-console, arachnids-console, plants-console: pom + `ecology-api`; each controller's four rank
handlers take the request and read `naturalist.currentNaturalistName` (arachnids and plants gain the helper insects
has); one template per console, `yourJournal.jte`, included in the order, family, genus and species templates.
Heading `Your journal (only you see this)`; each sighting's date and link; its photos tagged with this ref, as tiles;
pager `?journalPage=`. Rendered only for a signed-in naturalist and only from that naturalist's sightings.

- [ ] **Step 1:** Per console WebMvc: `rankPage_signedIn_showsOwnSightings` (four ranks),
  `rankPage_anonymous_noJournalSection`, `rankPage_otherNaturalistsSightings_neverShown`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 13: My collection counts the journal

**Files:** `InsectsController` lens paths (`collectionLensOn` users, lines ~541 and ~861), insects collection views.
**Interfaces:** with the lens on, a rank counts as collected when the naturalist has an insect observation of it (as
today) **or** a journal sighting with it as participant (`participantsOf(me, insects)`), including ranks below it.
- [ ] **Step 1:** Tests: `lens_journalSightingOnly_countsAsCollected`, `lens_observationOnly_stillCounts`,
  `lens_otherNaturalistsJournal_notCounted`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit; PR 3 gate.

---

## PR 4 — One photo store

Every photo (journal, zone, organism) is stored once in a `photos` domain and served from one address that checks who
may see it. This is the one seam for later compression and an external image host.

### Task 14: The photos domain

**Files:** new `domains/photos/{photos-api, photos-core, photos-repository-test, photos-repository-rdbms,
photos-console}` (follow `domains/CLAUDE.md` new-module scaffolding; add the console's jte line to
management-console's `gather-templates`); `PhotoId` in `domains/identifiers` (any domain may hold it, as `ZoneId`);
schema `photos.sql` + migration `deploy/migrations/2026-12-16-photos.sql`.

**Interfaces:**
- `record Photo(PhotoId id, @Nullable NaturalistName owner, Instant addedOn, FileName file, Visibility visibility)
  implements Entity<PhotoId>`; `enum Visibility { PRIVATE, PUBLIC }` (owner null only for PUBLIC catalogue photos).
- `PhotoCommand`: `PhotoId store(@Nullable NaturalistName owner, ImageUpload upload, Visibility visibility)` (strips
  metadata, `ImageStore` space `photos`), `void publish(PhotoId id)`, `void release(PhotoId id)` (deletes row and file
  when nothing references it — callers say so; no reference counting in this PR).
- `PhotoQuery`: `Optional<Photo> byId(PhotoId)`, `PhotoCollection byIds(Set<PhotoId>)`.
- `GET /photos/{id}` and `/photos/{id}/tile`: PUBLIC to anyone; PRIVATE only to its owner (else 404, never 403, so a
  private photo's existence is not revealed). Security: `GET /photos/**` permitAll, the check is in the controller.

- [ ] **Step 1:** Tests: entity invariants; contract tests; `photo_private_ownerSeesIt`,
  `photo_private_otherNaturalist404`, `photo_private_anonymous404`, `photo_public_anyoneSeesIt`, tile variant.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 15: Journal and zone photos live in the photo store

**Files:** `SightingPhoto.resourceName: FileName` → `photo: PhotoId`; `ZonePhoto` likewise; their commands store
through `PhotoCommand` (PRIVATE, owner = the naturalist); journal and zone photo routes and templates use
`/photos/{id}`; schema, DBO, mapper, mock, JSON, migration (rename columns to `photo_id UUID`), drift ITs. Ripple:
every `new SightingPhoto(` / `new ZonePhoto(`.

- [ ] **Step 1:** Update tests to the new component; add `journalPhoto_servedFromPhotos_ownerOnly`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** ecology, zone, management-console PASS. **Step 5:** Commit.

### Task 16: Organism images reference the photo store

**Files:** `kernels/observation` `OrganismImage.resourceName: FileName` → `photo: PhotoId` (kernel may hold an
identifiers id); insects, arachnids, plants images: schema, DBOs, mappers, mocks, JSON, migrations; the six
`/images/{filename}` and `/images/tile/{filename}` routes removed, templates use `/photos/{id}`; seed catalogue photos
become PUBLIC photos with no owner.

- [ ] **Step 1:** Update tests; add `speciesPage_imagesServedFromPhotos`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** organism domains + management-console + PackagedJarIT PASS.
  **Step 5:** Commit.

### Task 17: Existing photos move

**Files:** `apps/test-db-seeder` and the TestEntitySource JSON (photos seeded into the photos space with ids); a runbook
section in `docs/runbooks/local-stack.md`: the SQL migrations plus a one-off `PhotoMigration` main in
`apps/test-db-seeder` (or a new small app) that moves every existing file from the `insects`, `plants`, `arachnids`,
`ecology`, `zones` spaces into `photos` and writes the rows. Pat runs it against the standing DB and deployment; the
builder never does.

- [ ] **Step 1:** Test the migration main against scratch directories and a scratch schema: every old reference
  resolves to a photo, no file lost, idempotent on a second run.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit; PR 4 gate.

---

## PR 5 — Submit, review, share

### Task 18: A sighting photo carries its share status

**Files:** `ecology-api`: `record PhotoShare(EntityRef subject, ShareStatus status, Instant submittedOn,
@Nullable Instant reviewedOn, @Nullable String note) implements ValueObject` (`enum ShareStatus { SUBMITTED, SHARED,
RETURNED }`; rule `noteWhenReturned`); `SightingPhoto` gains `@Nullable PhotoShare share` (ripple). Storage: columns
`share_subject_domain`, `share_subject_rank`, `share_subject_name`, `share_status`, `share_submitted_on`,
`share_reviewed_on`, `share_note` on `sighting_photo`; `ecology.sql`, migration
`deploy/migrations/2026-12-17-sighting-photo-share.sql`, DBO, mapper, mock, JSON, `EcologySchemaDriftIT`.
`PhotoCommand.submit(NaturalistName viewer, SightingPhotoId photo, EntityRef subject)`: owner only; `subject` must be
in `shows` (`subjectShown`); allowed when `share` is null or RETURNED (`notAlreadySubmitted`).

- [ ] **Step 1:** Tests: `submit_taggedPhoto_isSubmitted`, `submit_untaggedSubject_refused`,
  `submit_alreadySubmitted_refused`, `submit_returned_canResubmit`, `submit_otherNaturalistsPhoto_notFound`, and the
  repository round trip of every share field.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 19: Each organism domain can take a shared photo

**Files:** `ecology-api`: `interface SharedPhotoReceiver { DomainId domain(); void share(EntityRef subject, PhotoId
photo, NaturalistName naturalist, Instant observedOn); }`. Organism commands: `InsectCommand.photos().share(InsectRankName
subject, PhotoId photo, NaturalistName naturalist, Instant observedOn)` and the arachnid and plant twins, each one
transaction inserting an observation (that date; `notes`, `location`, `area`, `identification` null) then an image
referencing the same `PhotoId`. App adapters `apps/management-console/.../console/ecology/{Insect,Arachnid,Plant}SharedPhotoReceiver.java`.

- [ ] **Step 1:** Tests per domain: `share_imageAndObservationReferenceTheSamePhoto`, `share_unknownRank_refused`;
  app: `sharedPhotoReceivers_oneDomainEach`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 20: The review queue

**Files:** `ecology-api`: `PhotoReviewQuery.pending(PageRequest) → Page<PhotoReview>` (oldest submitted first; across
naturalists; carries photo id, subject, submitted on, the naturalist, and the sighting's `Identification` when it has
one — never zone, sub-zone, area or notes); `PhotoReviewCommand.approve(SightingPhotoId)` /
`returnWithNote(SightingPhotoId, String note)`. Approve: the `SharedPhotoReceiver` for `subject.domain()` with the
sighting's `observedOn`, then `photos.publish(photoId)`, then status SHARED (failures after the receiver noticed and
rethrown). ecology-console: `/admin/photo-reviews` + `ecology/photoReviews.jte` (the photo via `/photos/{id}` — the
admin is not the owner, so the review page serves it through `/admin/photo-reviews/{id}/image`; the identification;
links `https://eol.org/search?q=<name>`, `https://www.inaturalist.org/search?q=<name>`, and for insects and arachnids
`https://bugguide.net/index.php?q=search&keys=<name>`; approve and return forms with CSRF). `Photo reviews` link in
`admin/nav.jte` and the layout's Admin menu.

- [ ] **Step 1:** Tests: `pending_oldestFirst_acrossNaturalists`, `approve_publishesAndListsOnTheRankPage`,
  `approve_sharedObservation_carriesNoPlace`, `returnWithNote_noteShownToOwner`, `approve_notSubmitted_refused`,
  `pending_deletedSighting_leavesTheQueue`, `deleteSighting_sharedPhotoStaysPublic`, app-level
  `photoReviews_nonAdmin_forbidden`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 21: Share from the journal and the rank page

**Files:** `POST /journal/photos/{id}/share` (form field `subject`, the encoded ref) in `JournalController`; the
button and statuses in each console's `yourJournal.jte` (Task 12) and the sighting page's photo list. Deleting a
sighting releases its photos except those SHARED (they stay public).

- [ ] **Step 1:** Tests: `share_taggedPhoto_showsSubmitted`, `share_returned_showsNoteAndButtonAgain`,
  `share_shared_showsShared`, `share_otherNaturalistsPhoto_404`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit.

### Task 22: End to end and docs

**Files:** `apps/management-console` `@SpringBootTest` (mock data, fake vision, like `IdentifyRoutingTest`):
`identify_spider_landsInJournalPrivately` (sighting saved with the arachnid participant; the public species page shows
no new photo; `/photos/{id}` 404 for anyone else), `share_approved_photoOnSpeciesPage` (same `PhotoId` on both).
Docs: `domains/ecology/CLAUDE.md`, `domains/photos/CLAUDE.md`, `domains/identification/CLAUDE.md`, root `CLAUDE.md`
module layout and DAG.

- [ ] **Step 1:** Write both tests; FAIL. **Step 2:** Wire what is missing. **Step 3:** PASS. **Step 4:** PR 5 gate.
  **Step 5:** Commit.

### Task 23: Correcting an identification moves the photo with it

Pat, 2026-12-15, replacing the lock rule of Task 18's fixes (edf7a726). In his words: "it should move to the rank to
which it was corrected to. If the image is also a sighting within a zone then that sighting should reflect the change.
The photo is an organism that has been associated with a place or rank its references should still use the photo",
"it moves straight there and stays public", and "an edit would move an organism to a rank and not leave it with out a
rank at all. Perhaps the rank moves up the linnean tree from species to genera or family."

**Files:** `ecology-api`: `SightingCommand.correctIdentification(NaturalistName viewer, SightingId id, EntityRef from,
EntityRef to)`; `SharedPhotoReceiver.withdraw(EntityRef subject, PhotoId photo)` (removes the observation and image
that reference the photo from that rank; idempotent). Each organism domain's share command gains the matching
`withdraw`, one transaction (image, then observation); the three app adapters delegate. ecology-console: a "Correct
the identification" action per participant on the sighting page (organism picker; the participant's own ancestors —
genus, family, order — offered first when the catalogue can list them), `POST /journal/sightings/{id}/correct`.

**Behaviour:** one correction replaces `from` with `to` everywhere in the sighting, in one journal transaction:
- the participant (merged into `to` if `to` is already a participant: count and stage of the existing one win), every
  interaction end, every photo's `shows`;
- every photo shared for `from`: SUBMITTED and RETURNED → subject becomes `to`, status unchanged; SHARED → the
  public listing moves, before the journal writes, in this order: `receiverFor(to).share(to, photo, naturalist,
  observedOn)` (idempotent, Task 19 follow-up), then `receiverFor(from).withdraw(from, photo)`; it stays public, with
  no second review; the same `PhotoId` throughout (no copy). `to` may be in another domain (insects → arachnids) and at
  any rank (species → genus or family is the expected "less sure" case).
- A failure after the share is noticed and rethrown; a retry finishes the move (share and withdraw are idempotent).
- The general edit form and re-tagging still refuse to drop a subject a submitted or shared photo is shared for; the
  refusal now says `Use "Correct the identification" to move it to another organism.` An organism is never left
  without one: removing it outright stays refused.

- [ ] **Step 1:** Tests: `correctIdentification_sharedPhoto_movesToTheNewRankSamePhoto`,
  `correctIdentification_toGenus_movesUpTheTree`, `correctIdentification_acrossDomains_insectToArachnid`,
  `correctIdentification_submitted_subjectFollows`, `correctIdentification_toExistingParticipant_merges`,
  `correctIdentification_retryAfterWithdrawFails_finishesTheMove`, `correctIdentification_otherNaturalists_notFound`,
  `withdraw_twice_noError` per domain; console `correct_showsAncestorsFirst`, `editForm_dropSharedSubject_pointsToCorrect`.
- [ ] **Step 2:** FAIL. **Step 3:** Implement. **Step 4:** PASS. **Step 5:** Commit with the plan and design updates;
  rerun PR 5's gate for the modules it touches.

### Task 24: A wrong tag is corrected to a coarse rank, or the photo becomes a zone photo

**Follow-on work, not built on this branch** (Pat, 2026-12-15: "after the branch merges"). This branch ends with
Task 23; Task 24 is planned and built separately once the branch is on main.

Pat, 2026-12-15: "but an organism is still in the photo, we should be able to assign that to a rank, perhaps its just
an insect or arachnid. If the image does not have any organisms then its just a zone image".

- A wrong tag with some organism in the photo is a Task 23 correction to whatever rank fits, as coarse as "an insect"
  or "an arachnid" (class level).
- A photo showing no organism stops being an organism photo: its tags are cleared, a shared listing is withdrawn from
  the organism page, and, when its sighting is in a zone, it joins that zone's gallery as a zone photo referencing the
  same `PhotoId`.

Class level (Pat): a class rank above order in each organism domain, assignable as a correction target: Insecta for
insects, Arachnida for arachnids, and for plants their real classes (Magnoliopsida, Liliopsida, Pinopsida,
Polypodiopsida, ...; Pat: "Real classes"), not one Plantae level. This reverses `domains/plants/CLAUDE.md`'s "deliberately
no `PlantClass` rank"; update that file and the organism blueprint with the ruling.

Gap, not built: "just a plant" with no class. The existing Plantae fallback does not cover it: `PLANTAE` in
`PlantIdentificationReceiver` is a `CladeName`, the clade a new order is placed in when EOL's lineage meets no clade.
It is not a rank, and sightings, photo tags and shares attach to a `PlantRankName` (order, family, genus, species, and
now class), so nothing can be tagged "Plantae". A plant correction names a class or below until Pat decides otherwise.

Visibility (Pat): a public photo stays public when it becomes a zone photo, even in an unshared zone, and unsharing
that zone later leaves it public (this narrows Task 15's rule: unsharing makes private only the zone photos that were
made public by sharing the zone); a private photo stays private. No zone: the photo stays on its sighting with the
organism tag dropped, visibility unchanged.

**Specified at a design level; files, interfaces and tests to be written before it is built.** It is the largest
change on the branch: a new rank entity per organism domain, with its identifier, `<Domain>RankName` permit, JSON,
repository, rdbms table, receivers placing orders under a class, and rank pages.

## Later (not in this plan)

- Compression and an external image host (e.g. Cloudinary) behind the photos domain's `ImageStore`.
- My collection on plants and arachnids pages (the lens exists on insects only today).
- Un-share (withdrawing a shared photo for no reason); a curator role for approved naturalists.
