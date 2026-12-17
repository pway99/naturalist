# Asynchronous Identification Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A photo submitted on `/identify` or the journal's identify row is saved and answered at once ("submitted, check
back later"); the vision call runs in a background worker, and its outcome lands in the naturalist's journal.

**Architecture:** Ecology gains a durable `PendingIdentification` entity (table `pending_identification`, photo in image
store space `identification-pending`). Submit inserts it and publishes `IdentificationSubmitted`; an ecology-core worker
claims the row, calls the unchanged `IdentificationCommand.identify(...)`, and turns the outcome into a sighting, a
`NOT_KEPT` row or a `FAILED` row. App jobs resume `WAITING` rows at startup and every 5 minutes, and purge old ones daily.
A vision failure gives the reservation back through a new `IdentificationBudget.release`.

**Tech Stack:** Java 25, Spring Boot 4, Maven, JTE, MyBatis/Postgres, the kernel `DomainEvents`, `Resilience`, `ImageStore`.

**Spec:** [`docs/plans/2026-12-16-async-identification-design.md`](2026-12-16-async-identification-design.md)

## Global Constraints

- Root `CLAUDE.md` and `domains/CLAUDE.md` bind every task: typed ids (UUIDv7 via `PendingIdentificationId.create()`),
  records, no `var`, no star imports, Observer argument checks (no `requireNonNull` but in bean constructors),
  `docs/observability-standards.md` (every caught failure noticed with its `Handling`), the N+1 gate never suppressed.
- Insects is the reference for patterns; `InsectDescriptionWorker` is the reference worker (a `@DomainService` that
  subscribes in its constructor).
- Exact copy:
  - submitted notice: `Submitted. Your photo is being identified — check back in a minute; it will appear in your journal.`
  - cap refusal: `You have 3 identifications in progress — check back when one finishes.`
  - pending rows: `Identifying '<target>' — check back soon`; `<target>: <reason in words>` for `NOT_KEPT`;
    `<target>: could not be identified (<reason in words>)` for `FAILED` (reason words reuse `JournalIdentifyWords`).
- Values: at most **3** `WAITING` rows per naturalist; stale claim **10 minutes**; sweep every **5 minutes**;
  `NOT_KEPT`/`FAILED` rows kept **30 days**; worker concurrency **2** (the `vision.identification` bulkhead size);
  `vision.identification` timeout class **BACKGROUND** (`ResilienceConfig.MAX_BACKGROUND_TIMEOUT`, 60 s).
- Worktree builds pass `-Dmaven.repo.local=<worktree>/temp/m2`. Builders never `git checkout`/`restore` files outside
  their task.

## Deviations from the design (controller's rulings, flagged to Pat)

1. `recordIdentified`/`correctIdentified` return `PendingIdentificationId` and `IdentifiedSighting` is deleted, instead
   of a one-permit sealed `IdentifiedSighting.Submitted` — the same information, without a sealed type of one.
2. A background attempt refused `RATE_LIMITED` or `BUSY` (refused before the reservation, so nothing is charged) does
   not fail the row: the claim is cleared and the row stays `WAITING` for the next sweep. Those refusals are transient
   off the request; failing them would make the naturalist retry by hand for no reason. `BUDGET_EXHAUSTED` still fails.

## Review Focus

1. **App restart mid-call.** A row claimed then orphaned must be resumed by a sweep after the 10-minute bound, and a
   live claim must never be taken twice (Task 3: `claimIsExclusiveUntilStale`).
2. **The photo of a `REVEALS_ADDRESS` answer** must be deleted at once and never served or retried (Task 4:
   `revealsAddressDeletesThePhoto`; Task 5: retry without a new photo is refused).
3. **Another naturalist's request id** in the URL must answer 404 for view, retry and discard (Task 6:
   `otherNaturalistsRequestIsNotFound`).
4. **A kept answer whose zone or corrected sighting has gone** ends `FAILED`/`NOT_RECORDABLE`, writing no sighting
   (Task 4: `keptButNotRecordableFails`).
5. **A fourth submit while 3 are waiting** is refused before the photo is stored (Task 4: `fourthWaitingIsRefused`,
   asserting the image store is empty).

---

### Task 1: Give a failed vision call back to the budget

**Files:**
- Modify: `domains/usage/usage-api/.../IdentificationBudget.java`, `UsageCommand.java`
- Modify: `domains/usage/usage-core/.../IdentificationBudgetImpl.java`, `UsageCommandImpl.java` (+ the event repository
  port and its mock/rdbms if a delete-latest read is needed)
- Modify: `domains/identification/identification-core/.../IdentificationCommandImpl.java` (`storeReserveAndIdentify`)
- Test: `UsageCommandImplTest` (usage-core), `IdentificationCommandImplTest` (identification-core)

**Interfaces:**
- Produces: `void IdentificationBudget.release(NaturalistName naturalist)` (default no-op on `noOp()`);
  `void UsageCommand.release(NaturalistName naturalist)` — removes that naturalist's most recent identification
  `UsageEvent`; a naturalist with none is counted at INFO (`reservationFound`) and nothing changes.

- [ ] **Step 1: Failing tests.** `releaseGivesBackTheLatestReservation` (reserve twice, release, the naturalist's used
  count is 1); `releaseWithNoReservationChangesNothing`; in identification-core `visionFailureReleasesTheReservation`
  (a `@Fake VisionService` that throws: `release` called once, exception rethrown) and
  `notKeptAnswerKeepsTheReservation`.
- [ ] **Step 2: Run** `mvn -pl domains/usage/usage-core,domains/identification/identification-core -am test` → FAIL.
- [ ] **Step 3: Implement.** In `storeReserveAndIdentify`, the existing `decide` catch calls `budget.release(...)`
  before rethrowing; a release failure is noticed (`SWALLOWED`) and added as suppressed. Nothing else in the pipeline
  releases.
- [ ] **Step 4: Run** the same command → PASS.
- [ ] **Step 5: Commit** `Usage: release gives back an identification whose vision call failed.`

### Task 2: The PendingIdentification entity and its persistence

**Files:**
- Create: `domains/identifiers/src/main/java/com/naturalist/ecology/PendingIdentificationId.java`
- Modify: `domains/identifiers-test/.../TestEcologyIdentifiers.java`
- Create: `domains/ecology/ecology-api/.../journal/PendingIdentification.java` (with nested `Status`, `Failure`,
  `Answer` records/enums), `IdentificationSubmitted.java`
- Modify: `JournalRepository.java` (nested `PendingIdentificationRepository`)
- Create (ecology-repository-test): `EcologyPendingIdentificationTestEntitySource`, `pending-identifications.json`,
  `EcologyPendingIdentificationRepositoryMock`, `EcologyPendingIdentificationRepositoryTest` + mock tests
- Create (ecology-repository-rdbms): `EcologyPendingIdentificationDbo`, `…Mapper` (+ XML if the module uses it),
  `EcologyPendingIdentificationEntityRepositoryRdbms`, `…RdbmsIT`; modify `schema/ecology.sql`
- Create: `apps/test-db-seeder/src/test/.../PendingIdentificationMigrationIT.java` (pattern: `AddCladesMigrationIT`)

Use the `test-entity-source` and `entity-repository` skills; `StakeoutFind` is the nearest existing shape.

**Interfaces:**
- Produces:
  - `record PendingIdentification(PendingIdentificationId id, NaturalistName naturalist, List<Participant> searched,
    List<Interaction> interactions, Instant observedOn, @Nullable ZoneId zone, @Nullable SubZoneName subZone,
    @Nullable GridCell area, @Nullable String notes, String target, @Nullable Integer count, @Nullable String stage,
    @Nullable String location, @Nullable SightingId correcting, @Nullable FileName photo, Status status,
    Instant submittedAt, @Nullable Instant attemptedAt, @Nullable Answer answer, @Nullable Failure failure)
    implements Entity<PendingIdentificationId>`
  - `enum Status { WAITING, NOT_KEPT, FAILED }`; `record Failure(Reason reason, @Nullable String limit,
    @Nullable Instant resetAt)` with `enum Reason { TIMED_OUT, VENDOR_ERROR, BUDGET_EXHAUSTED, PHOTO_UNUSABLE,
    NOT_RECORDABLE }`; `record Answer` carrying today's `IdentifiedSighting.NotKept` fields (reason string,
    scientificName, commonName, modelNote, addressSeen, evidence, eolLineage).
  - invariants: `answer` non-null iff `NOT_KEPT`; `failure` non-null iff `FAILED`; `photo` null only when the answer's
    reason is `REVEALS_ADDRESS`; `target` non-blank.
  - `record IdentificationSubmitted(PendingIdentificationId id)` (an event, `ValueObject`).
  - Repository: inherited insert/update/delete/getByName, plus `forNaturalist(NaturalistName, PageRequest)` newest
    first, `countWaiting(NaturalistName)`, `boolean claim(PendingIdentificationId, Instant now, Instant staleBefore)`
    (atomic: sets `attemptedAt` only when `WAITING` and unclaimed or claimed before `staleBefore`),
    `releaseClaim(PendingIdentificationId)`, `claimable(Instant staleBefore, PageRequest)`,
    `settledBefore(Instant, PageRequest)` (`NOT_KEPT`/`FAILED` with `submittedAt` before).

- [ ] **Step 1: Invariant tests** in ecology-api (valid waiting/not-kept/failed shapes; each iff-rule refused).
- [ ] **Step 2: Contract tests** in the repository-test interface, ADR-002 three cases per method, plus
  `claimIsExclusiveUntilStale` (second claim false; claim after `staleBefore` passes true) and
  `claimRefusesASettledRow`.
- [ ] **Step 3: Run** `mvn -pl domains/ecology/ecology-api,domains/ecology/ecology-repository-test -am test` → FAIL, then
  implement the mock and run → PASS.
- [ ] **Step 4: RDBMS.** Table `pending_identification` (participants/interactions/answer as `jsonb`, matching how
  `sighting_*` store what they store), the `claim` as one `UPDATE … WHERE … RETURNING`, the migration IT. Run
  `mvn -pl domains/ecology/ecology-repository-rdbms,apps/test-db-seeder -am verify` against the standing Postgres → PASS.
- [ ] **Step 5: Commit** `Ecology: the pending identification, its repository and table.`

### Task 3: Submit and the queries

**Files:**
- Modify: `JournalCommand.java` (`recordIdentified`/`correctIdentified` return `PendingIdentificationId`; new
  `identifications()` → `PendingIdentificationCommand`), `JournalQuery.java` (`identifications()` →
  `PendingIdentificationQuery`), delete `IdentifiedSighting.java`
- Create: `TooManyPendingIdentificationsException` (ecology-api)
- Modify: `EcologySightingCommandImpl.java`; create `EcologyPendingIdentificationCommandImpl`,
  `EcologyPendingIdentificationQueryImpl` (ecology-core)
- Test: `EcologySightingCommandImplTest`, `EcologyPendingIdentificationCommandImplTest`

**Interfaces:**
- Consumes: Task 2's entity, repository and event.
- Produces:
  - `PendingIdentificationQuery.forNaturalist(NaturalistName, PageRequest)` → `PendingIdentificationCollection`;
    `forNaturalistAndId(NaturalistName, PendingIdentificationId)` → `Optional<PendingIdentification>` (owner-scoped).
  - `PendingIdentificationCommand.retry(NaturalistName, PendingIdentificationId, String target,
    @Nullable ImageUpload newPhoto)` → `PendingIdentificationId`; `discard(NaturalistName, PendingIdentificationId)`;
    `resume()` (publishes `IdentificationSubmitted` for every claimable row, paged); `purgeSettled(Instant before)`.
  - All submits (record, correct, retry) refuse with `TooManyPendingIdentificationsException` when the naturalist
    already has 3 `WAITING`, before anything is stored.

- [ ] **Step 1: Failing tests.** `recordIdentifiedSavesAWaitingRequestAndCallsNoModel` (a `@Fake VisionService` that
  fails if called; row `WAITING`, photo in `identification-pending`, one `IdentificationSubmitted` on
  `DomainEvents.immediate()`-captured events); `fourthWaitingIsRefused` (image store space empty after);
  `correctIdentifiedRefusesAnIdentifiedSighting` (today's `AlreadyIdentifiedException` kept);
  `retryNeedsANewPhotoAfterRevealsAddress`; `retryReusesTheStoredPhoto`; `discardDeletesRowAndPhoto`;
  `otherNaturalistCannotRetryOrDiscard` (not found); `purgeSettledKeepsWaitingRows`.
- [ ] **Step 2: Run** `mvn -pl domains/ecology/ecology-core -am test` → FAIL.
- [ ] **Step 3: Implement.** Submit keeps today's form and recordability checks and `requireStorable`, resolves the
  `GridCell` from the upload, strips metadata, stores the photo, inserts the row, and publishes after the insert.
- [ ] **Step 4: Run** → PASS (consumers of the old return type fail to compile until Task 6; note them in the report,
  do not fix consoles here).
- [ ] **Step 5: Commit** `Ecology: identification requests are saved and queued; the model is not called on submit.`

### Task 4: The background worker

**Files:**
- Create: `domains/ecology/ecology-core/.../journal/EcologyIdentificationWorker.java`
- Modify: `EcologySightingCommandImpl.java` (extract the kept-answer write into a package-private method the worker
  calls: insert or correct the sighting, attach the photo, delete the row, one transaction where today's code has one)
- Modify: `apps/management-console/.../resilience/ResilienceConfiguration.java` (`vision.identification` →
  `MAX_BACKGROUND_TIMEOUT`, `TimeoutClass.BACKGROUND`), `docs/resilience-policy.md`
- Test: `EcologyIdentificationWorkerTest`

**Interfaces:**
- Consumes: Task 3's command internals, `IdentificationCommand.identify(...)` unchanged, `Clock`.
- Produces: `@DomainService class EcologyIdentificationWorker` subscribing to `IdentificationSubmitted`; it runs each
  id on a virtual thread behind a `Semaphore(2)`, so calls queue instead of meeting a full bulkhead.

Outcome mapping (the one table the worker implements):

| `identify` result | Row |
|---|---|
| `Received` | sighting written (inserted, or the `correcting` one corrected), row and pending photo deleted |
| `Received`, but the sighting is not recordable now | `FAILED`/`NOT_RECORDABLE`, photo kept |
| `NotKept` | `NOT_KEPT` with `Answer`; `REVEALS_ADDRESS` deletes the photo and sets `photo` null |
| `IdentificationRefused` `UNPLACEABLE` | `NOT_KEPT`, answer reason `UNPLACEABLE` |
| `IdentificationRefused` `BUDGET_EXHAUSTED` | `FAILED`/`BUDGET_EXHAUSTED` with limit and reset time |
| `IdentificationRefused` `RATE_LIMITED`/`BUSY` | claim released, stays `WAITING` |
| `ResilienceTimeoutException` | `FAILED`/`TIMED_OUT` |
| `ImageRefusedException`/`UnreadableImageException` | `FAILED`/`PHOTO_UNUSABLE` |
| any other `RuntimeException` | `FAILED`/`VENDOR_ERROR` |

Each failure is noticed with `Handling.SWALLOWED` (the row carries it). A row whose claim fails is skipped at INFO.

- [ ] **Step 1: Failing tests,** one per table row, plus `keptButNotRecordableFails` (zone deleted between submit and
  work), `revealsAddressDeletesThePhoto`, `claimedRowIsNotWorkedTwice`.
- [ ] **Step 2: Run** `mvn -pl domains/ecology/ecology-core -am test` → FAIL.
- [ ] **Step 3: Implement** the worker and the timeout change.
- [ ] **Step 4: Run** → PASS; also `mvn -pl apps/management-console -am test -Dtest='Resilience*'`.
- [ ] **Step 5: Commit** `Ecology: a background worker identifies queued requests; vision runs on the background timeout.`

### Task 5: Resume, purge, and the journal form's rate limit (app)

**Files:**
- Create: `apps/management-console/.../journal/PendingIdentificationJobs.java` (pattern: `EolReleaseCheckJob`)
- Modify: `apps/management-console/.../auth/IdentifyRateLimitFilter.java` (also match `POST /journal/sightings/new`,
  `POST /journal/sightings/*/identify` and `POST /journal/identifications/*/retry`; same strategy and redirect target
  per path: the form it came from with `?limit=RATE`)
- Test: `PendingIdentificationJobsTest`, `IdentifyRateLimitFilterTest`

**Interfaces:**
- Consumes: `PendingIdentificationCommand.resume()`, `purgeSettled(Instant)`.
- Produces: `@EventListener(ApplicationReadyEvent)` + `@Scheduled(fixedDelayString = "${naturalist.identification.resume-ms:300000}")`
  calling `resume()`; `@Scheduled(cron = "${naturalist.identification.purge-cron:0 41 3 * * *}")` calling
  `purgeSettled(now - 30 days)`. Each catches, notices `SWALLOWED`, never throws into the scheduler.

- [ ] **Step 1: Failing tests** (`resumeRunsAtStartupAndOnSchedule`, `purgeUsesThirtyDays`, `jobFailureIsNoticed`,
  `journalFormIsRateLimited`).
- [ ] **Step 2: Run** `mvn -pl apps/management-console -am test -Dtest='PendingIdentificationJobsTest,IdentifyRateLimitFilterTest'` → FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** → PASS.
- [ ] **Step 5: Commit** `App: resume queued identifications at startup and every 5 minutes; purge settled ones after 30 days.`

### Task 6: What the naturalist sees

**Files:**
- Modify: `domains/identification/identification-console/.../IdentificationController.java` (POST: redirect to
  `/journal` with flash `submitted`; cap refusal → form with the cap copy; delete the not-kept page
  `identification/not-kept.jte` and its outcome code)
- Modify: `domains/ecology/ecology-console/.../JournalController.java` (new-sighting and correction identify rows
  redirect to `/journal` with flash `submitted`; remove `notKeptAgain`/`refusedAgain`'s synchronous outcome paths;
  list pending rows; new `GET /journal/identifications/{id}`, `POST …/{id}/retry`, `POST …/{id}/discard`; tile route
  for the pending photo, owner-scoped)
- Modify: `JournalViews.java`, `JournalIdentifyWords.java`, `ecology/journal.jte`; create `ecology/identification.jte`
- Test: `JournalControllerTest`, `IdentificationControllerTest` (`@WebMvcTest` slices, `ConsoleSliceTemplates`)

**Interfaces:**
- Consumes: Task 3's query and command.

- [ ] **Step 1: Failing tests.** `identifyRedirectsToJournalWithSubmittedNotice` (exact copy);
  `journalListsPendingAboveTimeline` (waiting, not-kept and failed rows in their exact copy, newest first);
  `requestPageShowsModelWordsAndTryAgain`; `retryRedirectsWithSubmittedNotice`; `discardRedirectsToJournal`;
  `otherNaturalistsRequestIsNotFound` (view, retry, discard, tile → 404); `capRefusalShowsCopy`;
  `revealsAddressAsksForANewPhoto`.
- [ ] **Step 2: Run** `mvn -pl domains/ecology/ecology-console,domains/identification/identification-console -am test` → FAIL.
- [ ] **Step 3: Implement.** Follow the journal's existing styles; declare display/margin on any new nav list (Pico
  leak); templates take only spring-web types.
- [ ] **Step 4: Run** → PASS; then `mvn -pl apps/management-console -am verify` (PackagedJarIT included) → PASS.
- [ ] **Step 5: Commit** `Consoles: identification answers "submitted"; the journal shows each request and its outcome.`

### Task 7: Docs

**Files:** `domains/identification/CLAUDE.md`, `domains/ecology/CLAUDE.md` (pending identification vocabulary), root
`CLAUDE.md` DAG only if a dependency changed.

- [ ] **Step 1:** Describe the submit → worker → journal flow, the table, the jobs and the release, in the style of the
  existing sections.
- [ ] **Step 2: Commit** `Docs: asynchronous identification.`
