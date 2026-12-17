# Asynchronous identification — design

Status: approved by Pat, 2026-12-16.

## Why

An identification is one vision call that writes the lineage, four Durrell descriptions, field marks, evidence and a
receiver's extras. It often takes 25–45 s. On the request thread it is bounded by the 30 s `vision.identification`
timeout, so a slow reply is abandoned: the naturalist sees a 500, one identification is charged, and the model call
runs on and is billed for an answer nobody reads (seen live 2026-12-16, `POST /journal/sightings/new`, 31.1 s).

Pat's ruling: identification is asynchronous. The app takes the request, tells the naturalist it was submitted and to
check back later, and does the work in the background, so no tokens are spent on an answer that is thrown away.

## Goals

- `POST /identify` and the journal's identify row answer at once: the request is saved, the naturalist is told it was
  submitted and where to look ("your journal").
- The vision call and everything after it run off the request thread, with no request timeout over them.
- A submitted request survives an app restart: it is either finished or resumed, never silently lost.
- Every outcome lands where the naturalist looks: a kept answer becomes the sighting as today; a not-kept answer
  (not found, too many, no receiver, address in photo, unplaceable) and a failure (timeout, vendor error, budget
  exhausted) stay visible with the model's words and a way to try again.
- Trying again after a failure or a not-found reuses the stored photo: no second upload.

## Non-goals

- No push notification, email or live page refresh: the naturalist checks back.
- No change to what the vision call asks for, to routing, or to the receivers.
- No multi-instance coordination beyond what one app instance needs (one worker claims a request at a time).
- No automatic retry: a failure waits for the naturalist, so a vendor outage never burns budget in a loop.

## Anti-goals

- A request that disappears (lost on restart, or failed with no trace) — the reason this is durable.
- Paying for a model answer that is then discarded because something gave up waiting.

## Approaches considered

1. **A durable pending-request table, worked by a background worker (chosen).** Submit stores the photo in the image
   store and inserts a `PendingIdentification` row; publishing an event starts the worker at once, and a startup
   sweep resumes rows left mid-flight by a restart. Durable, uses the patterns the app already has (`DomainEvents`
   lanes, `ApplicationReadyEvent` jobs like `EolReleaseCheckJob`), one new entity.
2. **In-memory only (`DomainEvents` or `@Async`).** Smallest, but a restart loses every queued request and its charge:
   rejected by the anti-goal.
3. **A scheduled poller alone (like `AlertDispatchJob`).** Durable and simple, but adds up to a poll interval of
   latency to every identification and wakes up when there is nothing to do. Kept only as the startup sweep.

## The design

### The pending request (ecology)

Ecology owns it, because both entry points already go through `JournalCommand.sightings().recordIdentified` and the
request carries the journal form's fields. New `Entity` `PendingIdentification` (`PendingIdentificationId`, UUIDv7, in
`domains/identifiers`), table `pending_identification` in `ecology.sql`:

- who and what: `naturalist`, the form's searched participants and interactions, `observedOn`, `zone`, `subZone`,
  `area` (the `GridCell`, resolved at submit — the stored photo has no EXIF), `notes`, and the identify row's
  `target`, `count`, `stage`, `location`;
- `correcting`: the `SightingId` when the request corrects an existing sighting (`correctIdentified`), else null;
- `photo`: the `FileName` of the stored photo in the image store space `identification-pending`;
- `status`: `WAITING` (submitted or being worked), `NOT_KEPT`, `FAILED`;
- `submittedAt`, `attemptedAt` (null until the worker claims it);
- the answer, for `NOT_KEPT`: the fields of today's `IdentifiedSighting.NotKept` (reason, scientific and common name,
  model note, address seen, evidence, EOL lineage);
- the failure, for `FAILED`: a reason the page can word (`TIMED_OUT`, `VENDOR_ERROR`, `BUDGET_EXHAUSTED` with its limit
  and reset time, `RATE_LIMITED`, `BUSY`, `PHOTO_UNUSABLE`).

A kept answer turns the row into the sighting (inserted, or corrected, as today, with the photo attached) and deletes
the row, in one transaction.

### Submit

`recordIdentified` and `correctIdentified` keep their checks (form, recordability, `requireStorable`), then store the
stripped photo in `identification-pending`, insert the row as `WAITING`, publish `IdentificationSubmitted(id)` after
commit, and return a new `IdentifiedSighting.Submitted(PendingIdentificationId)`. Nothing is charged at submit; the
per-client rate filter on `POST /identify` and the form's own checks still run before anything is saved.

### The worker (ecology-core)

`PendingIdentificationWorker` subscribes to `IdentificationSubmitted` and, for one id: claims the row (`WAITING` with
`attemptedAt` null or older than a stale bound → sets `attemptedAt`; a row another claim holds is skipped), reads the
photo back as an `ImageUpload`, and calls `identificationCommand.identify(...)` exactly as `recordIdentified` does
today. Then:

- `Received` → the sighting is inserted (or corrected) with the identified participant and the photo, the row deleted;
- `NotKept` → the row becomes `NOT_KEPT` with the answer; the photo is kept for a retry, except `REVEALS_ADDRESS`, whose
  photo is deleted at once and whose retry needs a new photo;
- `IdentificationRefused` / a vision failure / an unusable photo → `FAILED` with its reason; the photo is kept.

Failures are noticed (`Handling.SWALLOWED`, the row carries the outcome). The worker never retries on its own.

**Startup sweep.** An `ApplicationReadyEvent` job in the app publishes `IdentificationSubmitted` for every `WAITING`
row, so a restart resumes them. The claim's stale bound keeps a row a dead worker held from being stuck.

### The timeout and the charge

- The vision call now runs only in the worker. `vision.identification` moves from the UPLOAD class (30 s) to the
  BACKGROUND class (60 s), recorded in `docs/resilience-policy.md`. Nothing waits on the request thread.
- The budget is reserved where it is today, inside `identify`, just before the vision call.
- **Give back on failure.** When the vision call itself fails (timeout or vendor error) the reservation is given back,
  so a naturalist is never charged for an answer they did not get. `IdentificationBudget` gains `release(naturalist)`;
  how usage records it (a compensating usage event) is the builder's to settle in `domains/usage`. A not-kept answer
  stays charged, as today: the model did answer.

### What the naturalist sees

- `POST /identify` and the journal's new-sighting form redirect to `/journal` with the notice: "Submitted. Your photo
  is being identified — check back in a minute; it will appear in your journal."
- `/journal` lists pending requests above the timeline, newest first:
  - `WAITING`: "Identifying '<target>' — check back soon";
  - `NOT_KEPT`: "<target>: not found" (or too many, no receiver, address, unplaceable) — links to the request;
  - `FAILED`: "<target>: could not be identified (<reason in words>)" — links to the request.
- `/journal/identifications/{id}` shows one request: its status, the photo tile, the model's words (today's
  `JournalIdentifyWords` sentences, reused), and two actions:
  - **Try again** — a target field prefilled with the old target; submitting sets the row back to `WAITING` with the
    new words and publishes again, reusing the stored photo (a new photo is required after `REVEALS_ADDRESS`);
  - **Discard** — deletes the row and its photo.
- `/identify`'s not-kept page and `JournalController.notKeptAgain`'s synchronous paths go away: every outcome is shown
  on the request page.

Only the owner sees their requests (owner-scoped queries, as sightings are).

### Clean-up

The stored photo lives exactly as long as the row: attached to the sighting on a kept answer, deleted on discard and on
`REVEALS_ADDRESS`. The old `identification` staging space keeps its current in-process use inside `identify`.

### Calls made after the builder check (Claude's, for Pat to check)

1. **Frozen at submit.** Every form field, `observedOn` and the resolved `area` are stored at submit and used as is by
   the worker; nothing is derived from the time the worker runs.
2. **A kept answer that can no longer be recorded** (its zone, sub-zone or the sighting being corrected is gone, or
   that sighting has been identified since) → `FAILED` with reason `NOT_RECORDABLE`, worded on the request page. The
   identification stays charged (the model answered); Try again re-identifies.
3. **The public api.** `recordIdentified` and `correctIdentified` return only `IdentifiedSighting.Submitted`.
   `Recorded` and `NotKept` leave the api: the worker uses `IdentificationOutcome` directly, and the journal reads the
   request row. `IdentificationController`'s not-kept page and `JournalController`'s `notKeptAgain`/`refusedAgain`
   synchronous paths are removed; refusals still raised at submit (form, photo) keep their current pages.
4. **Correcting.** Try again on a `correcting` request corrects the same sighting if it still exists and is still
   unidentified, else ends `NOT_RECORDABLE`. Discard never touches the sighting.
5. **Limits.** At most 3 `WAITING` requests per naturalist: a fourth submit is refused at once with "You have 3
   identifications in progress — check back when one finishes." `NOT_KEPT` and `FAILED` rows (and their photos) are
   kept until discarded or for 30 days, removed by a daily job. Try again counts as a submit for the cap.
6. **The sweep.** The startup sweep also runs every 5 minutes, republishing `WAITING` rows whose claim is unset or
   stale (10 min), so a worker that died without a restart is picked up.
7. **A crash between reserve and the vision call** can charge twice when the row is resumed. Accepted: rare, and the
   charge is one identification. Not keyed to the request id.
8. **Concurrency.** The worker hands each claimed id to its own small executor sized to the `vision.identification`
   bulkhead, so one slow call never queues every other naturalist behind it; the `DomainEvents` lane only dispatches.
9. **Disk use before a charge.** Bounded by the per-naturalist cap (3) and the existing per-client rate filter on
   `POST /identify`; the journal's new-sighting form gains the same per-client filter.

## What is left to the builder

- The usage event shape for `release`, and its tests.
- The stale-claim bound (proposal: 10 minutes, comfortably above the 60 s call plus routing).
- Whether `IdentificationSubmitted` lives in ecology-api (proposal: yes, next to the entity).
- The schema change for an existing deployment (`DeploymentDbInitializer` has no migrations: follow the existing
  `*MigrationIT` pattern for one added table).
- Template layout of the pending rows and the request page, following the journal's existing styles.
