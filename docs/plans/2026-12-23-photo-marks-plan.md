# Mark the Organisms in a Photo Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A naturalist taps up to three organisms in one photo and gets one private sighting naming them, with a suggested relationship to confirm.

**Architecture:** Marks travel as numbers from the form, through the waiting request, to the identification pipeline, which draws numbered rings on an in-memory copy and makes one model call. The pipeline returns one outcome per mark plus relationship codes checked against a vocabulary the caller passed in. Ecology records one sighting and keeps suggestions in a separate `IdentificationReview`.

**Tech Stack:** Java 25, Spring Boot 4, JTE, plain JavaScript, MyBatis/Postgres.

**Spec:** `docs/plans/2026-12-23-photo-marks-design.md`. **Do not start until Pat has approved it, and `2026-12-23-photo-text-masking-plan.md` is on main.** Re-check every file named here first: tracker rows 31 and 33 change the same ones.

## Global Constraints

- At most 3 marks. No marks means the main subject, one answer.
- One budget unit per photo, released if the vision call fails, as today.
- No text typed by a naturalist reaches the model: target and location are gone, notes are not sent.
- The stored photo is never drawn on; the ringed copy is never written to disk.
- `identification-*` never names ecology. Relationship choices arrive as codes and labels.
- A suggestion is not an `Interaction` until the naturalist confirms it.
- An address flagged by the model stops the whole photo.
- In-memory and rdbms adapters pass the same contract tests. No `var`, no star imports.

## Review Focus

- Phone photo with an orientation tag: the ring lands where the person tapped (Tasks 1 and 5).
- Both marks turn out to be the same organism: it takes part once, and no relationship with itself is offered (Task 4).
- First answer catalogued, second one's hand-off fails: the first is still recorded, once, and nothing is charged twice (Tasks 3 and 4).
- The reply has too few answers, repeats a mark or invents a relationship code: those marks read "couldn't identify", the rest stand (Task 3).
- Requests waiting when this is deployed: they are identified as "main subject", not lost (Task 4).

---

### Task 1: Marks, and rings on a copy

**Files:**
- Create: `kernels/observation/.../PhotoMark.java`, `UprightPhoto.java` (decode, orient, scale and JPEG-encode, extracted from `PhotoScaler`, which then uses it)
- Create: `domains/identification/identification-core/.../MarkedPhoto.java`
- Test: `PhotoMarkTest`, `UprightPhotoTest`, `MarkedPhotoTest`; the existing `PhotoScaler` and store tests stay green unchanged

**Interfaces:**
- Produces:
  - `public record PhotoMark(Integer x, Integer y) implements ValueObject`: thousandths of the upright photo's width and height, each 0 to 1000; `int MAX_MARKS = 3`
  - `public static Optional<BufferedImage> UprightPhoto.decode(ImageUpload upload, Integer longestEdge)`; `public static byte[] UprightPhoto.encodeJpeg(BufferedImage image)`
  - `static ImageUpload MarkedPhoto.ringed(ImageUpload photo, List<PhotoMark> marks)`: returns `photo` itself when there are no marks

- [ ] **Step 1:** Failing tests: `ringed_centresTheRingOnTheMark`, `ringed_orientedPhoto_ringsTheUprightPosition`, `ringed_twoMarks_areNumberedInOrder`, `ringed_markAtTheEdge_isClipped`, `ringed_leavesTheMarkedPixelsVisible` (the centre is not painted over), `ringed_noMarks_isTheSamePhoto`; `PhotoMark` refuses -1 and 1001.
- [ ] **Step 2:** Run. Expected: FAIL. Implement: ring radius 8% of the shorter edge, white line with a dark outline so it shows on any background, number outside the ring.
- [ ] **Step 3:** Run both modules' tests. Expected: PASS. Commit.

### Task 2: Test the rings on real photos (gate)

**Files:**
- Create: harness in `temp/photo-marks/` (never committed); `docs/notes/<date>-photo-marks-trial.md`

- [ ] **Step 1:** Tell Pat how many paid calls it makes, and get a yes.
- [ ] **Step 2:** On at least 20 of Pat's photos holding two or more organisms, compare rings with today's typed words. Pat says which answers are right.
- [ ] **Step 3:** Pass mark: at least 90% of marks answered about the ringed organism, and no less accurate than words. Try one other ring size if it fails.
- [ ] **Step 4:** Write the note. **Stop: go on only on a pass and Pat's yes.**

### Task 3: The pipeline answers per mark

**Files:**
- Modify: `IdentificationCommand`, `IdentificationOutcome`, `PlacedAnswer` (drops `target` and `location`) in identification-api
- Create there: `IdentifiedPhoto`, `RelationshipChoice`, `ProposedRelationship`
- Modify: `IdentificationCommandImpl`, `IdentificationPrompt` in identification-core; `VisionServiceMock` and `WrittenReply` in language-model-mock
- Modify: the three receivers' tests that build a `PlacedAnswer`
- Test: `IdentificationCommandImplTest`, `IdentificationTypesTest`, `VisionServiceMockTest`

**Interfaces:**
- Produces:
  - `IdentifiedPhoto identify(ImageUpload upload, NaturalistName naturalist, Instant observedOn, List<PhotoMark> marks, List<RelationshipChoice> relationships, @Nullable GridCell area)`
  - `record IdentifiedPhoto(List<IdentificationOutcome> outcomes, List<ProposedRelationship> relationships)`: outcomes in mark order, one per mark, or one when unmarked
  - `record RelationshipChoice(String code, String label)`; `record ProposedRelationship(Integer subjectMark, String code, Integer objectMark)`, marks numbered from 1
  - `IdentificationOutcome.Reason` gains `UNPLACEABLE`, `NO_ANSWER` and `NOT_RECORDED`
  - `VisionServiceMock.answerMark(Integer mark, String argumentsJson)`

- [ ] **Step 1:** Failing tests:
  - `identify_twoMarks_makesOneCallAndChargesOnce`, and hands each answer to its own receiver
  - `identify_sendsTheRingedCopyAndStagesTheCleanOne`
  - `identify_promptHoldsNoCallerText`: system and user prompts are the same for any naturalist, apart from the area and mark count
  - `identify_missingOrRepeatedMark_isNoAnswer`
  - `identify_secondCommitFails_firstIsReceived` with the second `NOT_RECORDED`; `identify_everyCommitFails_throws`
  - `identify_unplaceableMark_isAnOutcomeWhenAnotherIsKept`; a lone unplaceable answer still refuses, as today
  - `identify_addressSeen_keepsNoMark`: every outcome is `REVEALS_ADDRESS` and no receiver is called
  - `identify_relationshipOutsideTheChoices_isDropped`; the same for an unknown mark, a mark with itself, and a mark that was not kept
  - `identify_noMarks_asksForTheMainSubject`
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement. The tool's reply holds `revealsAddress`, `addressSeen`, `answers` (today's fields plus `mark`, at most the number of marks) and `relationships` whose `code` is an enum of the given codes. Each dropped item is counted at WARN. A receiver's follow-up turn (none asks for one) is allowed only for a single answer.
- [ ] **Step 4:** Delete `<naturalist_input>`, `MAX_TARGET_LENGTH`, `MAX_LOCATION_LENGTH` and their tests; the area cell stays. Keep the rule that writing in the photo is data.
- [ ] **Step 5:** This breaks ecology-core until Task 4: build the two tasks on one branch and push only after Task 4. Run identification, insects, plants, arachnids and language-model tests. Expected: PASS.

### Task 4: One sighting, and suggestions kept apart

**Files (ecology):**
- Modify: `PendingIdentification` (`target` and `location` out, `List<PhotoMark> marks` in; `Answer` gains `@Nullable Integer mark`; `answer` becomes `List<Answer> answers`), `IdentifyRow` (`photo`, `marks`, `count`, `stage`), `JournalCommand`, `JournalQuery`, `JournalRepository`
- Create: `IdentificationReview.java` with its test entity source, JSON, repository contract, mock, Dbo, mapper and rdbms repository (use `/test-entity-source` and `/entity-repository`)
- Modify: `EcologyIdentificationWorker`, `EcologySightingCommandImpl.recordKept`, `EcologyRecordKeptIdentificationTransaction`, `ecology.sql`
- Create: `deploy/migrations/<date>-photo-marks.sql`
- Test: `EcologyIdentificationWorkerTest`, `EcologyIdentifiedSightingTest`, `EcologyPendingIdentificationCommandImplTest`, the contracts on both adapters, a migration IT

**Interfaces:**
- Consumes: `IdentifiedPhoto` and the types from Task 3
- Produces:
  - `record IdentifyRow(ImageUpload photo, List<PhotoMark> marks, @Nullable Integer count, @Nullable String stage)`; rule `countAndStageNeedOneMark`
  - `record IdentificationReview(SightingId id, List<Interaction> suggested, List<PendingIdentification.Answer> notKept) implements Entity<SightingId>`; rule `somethingToReview`
  - `JournalCommand.reviews()`: `confirm(NaturalistName viewer, SightingId sighting, Interaction suggested, InteractionKind as)`, `dismiss(NaturalistName viewer, SightingId sighting)`
  - `JournalQuery.reviews().forSighting(NaturalistName viewer, SightingId sighting): Optional<IdentificationReview>`

- [ ] **Step 1:** Failing tests:
  - `work_twoKept_recordsOneSightingWithBothAndOnePhotoTaggedWithBoth`
  - `work_sameOrganismTwice_takesPartOnce`
  - `work_oneKeptOneNot_recordsTheSightingAndAReview`; `work_noneKept_settlesNotKeptWithAnAnswerPerMark`
  - `work_suggestion_isNotAnInteraction`: the sighting has none, and patterns and the graph are unchanged
  - `work_passesEveryInteractionKindAsAChoice`
  - `confirm_addsTheInteractionTheNaturalistChose` and removes that suggestion; `confirm_notTheOwner_changesNothing`; a double confirm adds it once
  - `delete_sighting_deletesItsReview`; a correction that removes an organism drops suggestions naming it
  - `correctIdentified_twoMarks_isRefused`
  - migration IT: a waiting row survives with no marks, and a stored `answer` becomes a one-item list
- [ ] **Step 2:** Run. Expected: FAIL. Implement; the review is written in the same transaction as the sighting.
- [ ] **Step 3:** The migration adds `marks JSONB NOT NULL DEFAULT '[]'`, converts `answer` to `answers`, drops `target` and `location`, creates `identification_review` keyed by sighting id. Apply it to the standing test database and reseed only what changed, with Pat's yes.
- [ ] **Step 4:** `mvn verify -pl <changed> -amd`. Expected: PASS. Commit Tasks 3 and 4.

### Task 5: Tapping, and the sighting page

**Files:**
- Create: `apps/management-console/src/main/resources/static/js/photo-marks.js`, its styles
- Modify: `identify.jte`, `ecology/participantRow.jte`, `sightingForm.jte`, `sighting.jte`, `identification.jte`; `IdentificationController`, `JournalController`, `JournalForms`, `JournalIdentifyWords`
- Test: the controllers' `@WebMvcTest` slices and template tests

**Interfaces:**
- Consumes: `IdentifyRow`, `JournalCommand.reviews()`, `JournalQuery.reviews()`
- Produces: form field `marks`, text `x,y;x,y` in thousandths; anything malformed or over three returns the form with an error and spends nothing

- [ ] **Step 1:** Failing tests: `marks=412,630;700,220` reaches the command as two marks; `1001,5`, `abc` and four marks are refused; no marks is accepted; neither form has a `target` or `location` field; the sighting page asks each suggested question with *Yes*, a kind list and *No*, and shows "We couldn't identify mark 2" with its reason, to the owner only; confirming posts with a CSRF token.
- [ ] **Step 2:** Run. Expected: FAIL. Implement. The script uses the preview's displayed box, which the browser already draws upright, and clears the marks when another photo is chosen. Rings are focusable buttons moved by arrow keys and removed by Delete. The count and stage fields are off while there are two or more marks.
- [ ] **Step 3:** Run. Expected: PASS.
- [ ] **Step 4:** In the browser at desktop and phone width: tap two, move one, remove one, submit; use a portrait phone photo; repeat with the keyboard only.
- [ ] **Step 5:** Update the ecology, identification and language-model docs, the runbook (the migration) and the root `CLAUDE.md` where it describes these types. Run the full gate from the root `CLAUDE.md`. The observability review runs only if Pat has lifted the hold. Commit.
