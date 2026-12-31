# Ecology Domain

A naturalist's private journal of what they saw. Design:
[`docs/plans/2026-12-13-ecology-domain-design.md`](../../docs/plans/2026-12-13-ecology-domain-design.md).
Sub-context `journal` (package `com.naturalist.ecology.journal`) is the only one so far.

## Vocabulary

**Sighting** — `Entity`. What a naturalist saw at one time: one or more participants and the interactions
among them (none for one organism), with optional zone, sub-zone, grid cell, notes and vision identification.
**Stakeout** — `Aggregate` `(StakeoutInfo info, List<StakeoutFind> finds)`. A timed watch (1 minute to 4 hours) of
one target, an organism or a zone, and what came to the organism or was spotted in the zone, recorded, revised and
deleted as a unit. No finds means "watched, saw nothing", and that is data.
**StakeoutInfo** — `Entity<StakeoutId>`, the `@AggregateRoot`: who watched what, when, for how long, and where
(zone, sub-zone, grid cell), with notes. `of` builds an organism's, `ofZone` a zone's (which takes no grid cell).
**StakeoutTarget** — sealed `ValueObject`: `OfOrganism(Participant)` or `OfZone()`. The watched zone is
`StakeoutInfo.zone`, held once.
**StakeoutFind** — `Entity<StakeoutFindId>` `(id, stakeoutId, Found found)`.
**Found** — sealed `ValueObject`: `Visitor(subject, InteractionKind, count)`, one kind of visitor to a watched
organism (count at least 1), or `Spotted(subject?, words?, LookedWhere?, count?)`, something seen in a watched zone:
named from the catalogue, described in the naturalist's own words (at most 200 characters, never blank), or both.
"How many" may be left out, and naming it later keeps the words.
**LookedWhere** — closed enum: `UNDER_A_LEAF`, `ON_A_PLANT`, `IN_THE_SOIL`, `ON_THE_GROUND`, `IN_A_TREE`,
`IN_THE_AIR`; `label()` for display. A spotted find records where they looked, not an interaction.
**Story** — `Entity`. The naturalist's own plain-text account (title, body), linked to their sightings and stakeouts.
**Participant** — `ValueObject`. A catalogue entry at any rank as an `EntityRef`, with optional count and stage.
**Interaction** — `ValueObject`. `(subject, InteractionKind, object)` between two participants of one sighting.
**InteractionKind** — closed enum; `label()` for display, `ontologyTerm()` the matching TraitBank predicate
where one clearly means the same (none yet).
**Condition** — never stored on an entry; looked up when read (sensor readings, precipitation, soil profile),
so data recorded later still counts. **Pattern** — computed on demand over one naturalist's own journal; sightings
say "where you saw it", never "prefers"; only stakeout rates may be called a preference.

## Rules

- **Owner-only.** Every entry belongs to `observedBy` / `writtenBy`; every query and command is scoped to the
  signed-in naturalist, and nothing here is visible to anyone else, but the review queue below: the admin sees a
  submitted photo with its subject, naturalist and identification.
- **Copy rules.** An entry copies nothing from the catalogue or from conditions: participants are `EntityRef`s,
  and zone, soil and weather are read at display time, never snapshotted onto the entry.
- `Entity` ids are UUIDv7 (`SightingId`, `StakeoutId`, `StakeoutFindId`, `StoryId`, `SightingPhotoId`, in
  `domains/identifiers`) and never cross a domain boundary by value.
- Invariants are named for the rule they state (`participantsDistinct`, `targetNotFound`, ...), so a refusal
  is countable by name. A `Stakeout` holds its finds to `findsBelongToStakeout`, `findsMatchTarget` (an organism's
  holds only `Visitor`s, a zone's only `Spotted`s), `targetNotFound` (the watched organism is not among them) and
  `findsDistinct` (one visitor per subject and kind; one spotted find per subject, words and place). A zone's
  `StakeoutInfo` needs its zone (`watchedZoneGiven`; the sub-zone stays optional), and a `Spotted` needs an organism
  or words (`namedOrDescribed`). `StakeoutCommand.correct` refuses to turn an organism's stakeout into a zone's or the
  reverse (`targetKindUnchanged`).
- **A stakeout is one aggregate.** `StakeoutCommand.record` and `correct` each run one `Transaction<Stakeout>` over the
  info and find repositories (`JournalRepository.StakeoutInfoRepository`, `StakeoutFindRepository`): record inserts the
  info and its finds, and a correction updates the info and replaces the finds. `delete` runs a
  `Transaction<StakeoutRemoval>` (core, package-private), which holds only what a delete needs, so a stored stakeout
  that breaks a rule of the whole can still be deleted: it removes the finds, then the info (whose story links go
  with it). The info repository refuses to delete an info while a find
  still belongs to it. `JournalQuery.stakeouts()` answers whole `Stakeout`s, which `EcologyStakeoutFactory` (core,
  package-private) assembles from one read of infos and one batched read of their finds (`getByStakeouts`), never
  one read per stakeout. Finds read back in id order, the order they were recorded in.
  `record` and `correct` ask the catalogue about the watched organism and every named find, and the zone must be one
  the naturalist may use; a correction may keep the stored zone after it stops being shared with them.
- **The stakeout pages.** `/journal/stakeouts/new` records an organism's stakeout and `GET` / `POST`
  `/journal/stakeouts/zone/new` (`?zone=` chooses the zone) a zone's ("Watch a place" on `/journal`, "Watch this zone"
  on a zone page). Both kinds are read, edited and deleted at `/journal/stakeouts/{id}` (`/edit`, `/delete`), and the
  edit page shows that kind's form; the zone form posts `watch=zone`, which picks its handler. The zone form
  (`ZoneStakeoutForm`) is built from the raw posted `MultiValueMap`: its rows are aligned lists of free text, and a
  lone value bound to a `List` would be split at its commas (the other journal forms prevent that with `keepCommas`).
  A row with nothing said is ignored. With no zone to choose, the new form asks the naturalist to add one
  (`/zones/new?then=zone-stakeout`); when the zones cannot be read it says that instead. A watched zone is named in
  titles only to someone who can see it (else "a zone no longer shared with you" or "an unknown zone"), from one read
  of the names per page.
- **A sighting photo lives in the one photo store.** `SightingPhoto.photo` is the `PhotoId` of the photo, stored once
  through the photos domain's `PhotoCommand` (private, owned by the sighting's naturalist); the journal keeps no file
  and copies no bytes (`ecology-core → photos-api`). `add` / `addAll` (and an identify row's photo) store the photo,
  then write the row; a refused or failed row releases the photo again. `remove` deletes the row, then releases the
  photo; a sighting's `delete` releases all its photos from one read (`releaseAll`) after the rows are committed. A
  SHARED photo is never released by either: its organism's public page refers to the same photo, which stays stored
  and public after its journal row is gone. A failed release after the row is gone is counted (`photoRelease`), never
  thrown. Pages show a photo as `<img src="/photos/{photo}/tile">`; the journal serves no photo of its own but the
  review queue's admin image route below.
- **A photo's tags are participants.** `SightingPhoto.shows` holds `EntityRef`s that must be participants of the
  photo's sighting; the photo command checks it (`tag`, `tagsAreParticipants`). A photo of a one-participant sighting
  is auto-tagged on `add` / `addAll`. Correcting a sighting drops removed participants from its photos' tags, in one
  `Transaction<SightingCorrection>`. Tag rows are deleted before photo rows.
- **A photo may be submitted for sharing.** `SightingPhoto.share` is a `PhotoShare` (subject, `ShareStatus`
  `SUBMITTED` | `SHARED` | `RETURNED`, submitted and reviewed instants, the reviewer's note, required when returned:
  `noteWhenReturned`; `reviewedOn` null while submitted, set once decided and never before `submittedOn`), null while
  the photo is private, stored flat in the `share_*` columns of `sighting_photo` (all null without a status). The
  photo keeps showing its share's subject (`shareSubjectShown`): `tag` and a sighting correction refuse to drop the
  organism of a SUBMITTED or SHARED share (`shareSubjectKept`, `ShareSubjectRemovedException`, checked before anything
  is written or an identification spent) and clear a RETURNED share whose organism they drop.
  `PhotoCommand.submit(viewer, photo, subject)` is owner-only (another's photo is not found), needs `subject` among
  `shows` (`subjectShown`), and takes a photo with no share or a returned one (`notAlreadySubmitted`). Submitting
  publishes nothing; review and approval reference the same `PhotoId`, never a copy.
- **Sharing from the console.** `POST /journal/photos/{id}/share` (ecology-console) takes `subject`, the posted
  `domain|rank|name` of an organism the photo shows, and `back`, the page the form was on (anything that is not a
  local path goes to `/journal`). It calls `PhotoCommand.submit` and redirects back; a missing photo and another
  naturalist's are the same 404, and a refused share comes back to the sighting page as `?error=share`. The sighting
  page offers a "Share on the <organism> page" form per tagged organism, and each rank page's journal section offers
  "Share on this page" for that rank, while the photo has no share or a returned one. Both show the status:
  `Submitted for review` or `Shared` (the sighting page adds the organism; a rank page shows them only for its own
  rank) and `Returned: <note>`.
- **An approved photo reaches its organism domain through `SharedPhotoReceiver`.** The port (ecology-api) has one
  implementation per organism domain, answering for its `domain()`; `share(subject, photo, naturalist, observedOn)` has
  that domain record an observation and an image under it with the same `PhotoId`. The organism domains never read
  ecology: the implementations are app adapters (`apps/management-console/.../console/ecology/`
  `{Insect,Plant,Arachnid,Vertebrate}SharedPhotoReceiver`) that turn the `EntityRef` into the domain's rank name, refuse a
  reference from another domain (counted), and call the domain's `photos().share`.
- **The review queue.** `PhotoReviewQuery.pending(page)` is one paged read across naturalists of the SUBMITTED photos,
  oldest submitted first then by id (`SightingPhotoRepository.getByShareStatus`, `LIMIT n+1`, index
  `sighting_photo_share_status_idx`), plus one batched read of their sightings. A `PhotoReview` (`ReadModel`) carries the
  photo, subject, submitted instant, naturalist and the sighting's `Identification` when it has one, never its zone,
  sub-zone, area or notes. A deleted sighting's photo rows go with it, so they leave the queue. `pending(id)` answers one
  photo only while it waits. `PhotoReviewCommand.approve(id)` refuses anything not SUBMITTED (`submitted`), then, in order: the `SharedPhotoReceiver` of the subject's domain with the sighting's naturalist and
  `observedOn` (`receiverForSubject` when none), `PhotoCommand.publish`, and the share SHARED. A failure after the
  receiver is noticed (`photoPublish`, `photoUpdate`) and rethrown and leaves the share SUBMITTED, so **a retry
  repairs itself: the organism domain's share is idempotent on the PhotoId**. `returnWithNote(id,
  note)` sets RETURNED with the note (the owner sees it on the photo) and publishes nothing. The command reads the
  receivers through `EcologySharedPhotoReceivers` (core, package-private), over the `List<SharedPhotoReceiver>` the app
  gathers (one per domain, `oneReceiverPerDomain`), which the test graph builds by hand: `EcologyTestContextInternal`
  provides it over `EcologyRecordingSharedPhotoReceivers`, which `EcologyTestContext.sharedPhotoReceivers()` hands out. ecology-console's `PhotoReviewController` serves
  `/admin/photo-reviews` (`ecology/photoReviews.jte`: the photo, the identification, EOL and iNaturalist search links,
  BugGuide for insects and arachnids, approve and return forms with the request-attribute CSRF), its POSTs `/{id}/approve`
  and `/{id}/return`, and `/{id}/image`, which streams a photo while it waits for review (`private, no-store`, else an
  uncached 404) from the photo store through photos-api (`ecology-console → photos-api`) and never makes it public. The
  console checks no role: the app's `/admin/**` rule admits the admin alone.
- **Correcting an identification moves the photo with it.** `SightingCommand.correctIdentification(viewer, id, from,
  to)` replaces `from` with `to` everywhere in one `Transaction<SightingCorrection>`: the participant (merged into `to`
  when it already takes part, whose count and stage win), every interaction end (one naming `to` at both ends, or
  repeating another, goes), every photo's `shows`, and the subject of every share for `from` (status, instants and note
  unchanged: no second review). `from` must take part (`fromIsParticipant`) and differ from `to` (`toDiffers`); `to`
  may be in another domain and at any rank, and only it is asked of the catalogue. A photo SHARED for `from` moves
  before the journal is written: `SharedPhotoReceiver.share(to, ...)`, then `withdraw(from, photo, naturalist)` (both
  idempotent, same `PhotoId`; withdraw touches only the naturalist's own images, never a catalogue image or another
  naturalist's), so a failure, noticed and rethrown with the journal unchanged, is finished by the same correction
  again. When the journal write itself fails after the moves, each photo is moved back, best effort: shared with
  `from` again and, only once that holds, withdrawn from `to` (each failure noticed as swallowed, the write's failure
  rethrown). A failed share back leaves the photo listed on `to`, the correction's planned state, and a retry finishes
  it; a failed withdraw back leaves it on both. The photo is never left off every page. Removing a shared or
  submitted organism stays refused; the refusals say `Use "Correct the identification" to move it to another
  organism.` The sighting page offers "Correct the identification" per participant (`POST
  /journal/sightings/{id}/correct`, `from` and `to` as `domain|rank|name`): the participant's catalogued ancestors
  first, from one `ParticipantQuery.ancestors(participants)` per page (one `SharedPhotoReceiver.ancestors` per domain,
  at most four batched reads each in the app adapters), then the organism picker.
- **A participant can be identified from a photo, asynchronously.** `SightingCommand.recordIdentified` and
  `correctIdentified` take the form's searched participants plus one `IdentifyRow` (photo, target, count, stage) and
  only submit: every check `record` (or `correct`) runs comes first, but `participantsNotEmpty`
  (`Sighting.invariantsAwaitingIdentified()`), so a mistake never spends an identification; interactions may name only
  searched participants. Then they save a `PendingIdentification` (ecology-api; table `pending_identification`, a
  `NOT_KEPT`/`FAILED` row kept until discarded or purged) holding the whole request (sighting fields, row, `correcting`
  for a correction), store the stripped photo in the image-store space `identification-pending`
  (`JournalSettings.PENDING_PHOTO_SPACE`), publish `IdentificationSubmitted` and answer its `PendingIdentificationId`.
  The model is never called on the request. A naturalist has at most `MAX_WAITING` (3) `WAITING` requests; a fourth is
  `TooManyPendingIdentificationsException`. `PendingIdentification.Status` is `WAITING`, `NOT_KEPT` (carries the model's
  `Answer`: evidence and EOL's lineage, root first, null when unplaced) or `FAILED` (carries a `Failure.Reason`:
  `TIMED_OUT`, `VENDOR_ERROR`, `BUDGET_EXHAUSTED`, `PHOTO_UNUSABLE`, `NOT_RECORDABLE`). A request that is kept has no
  row: it becomes the sighting.
- **The worker settles it.** `EcologyIdentificationWorker` (ecology-core, `@DomainService`) listens for
  `IdentificationSubmitted`, runs each request on a virtual thread behind a semaphore of 2 (the `vision.identification`
  bulkhead's size), claims the row (a claim older than 10 minutes is stale and may be taken again), reads the photo back
  and calls `IdentificationCommand.identify` once (`vision.identification` is the `BACKGROUND` 60 s timeout:
  `docs/resilience-policy.md`). A kept answer is written by `EcologyRecordKeptIdentificationTransaction` (`deleteWaiting`
  plus the sighting write, in one transaction), then the photo is added; a name that is a participant merges into a
  searched one as before, the sighting carries the model's `Identification`, and a photo that cannot be kept is counted
  and left out. A reply not kept (or `UNPLACEABLE`) settles `NOT_KEPT` with the model's words, and a photo that
  `REVEALS_ADDRESS` is deleted at once; a budget refusal, a timeout, an unusable photo, a vendor error or a sighting
  that can no longer be recorded (or whose write fails) settles `FAILED`. Once the model has answered the identification
  is charged, so any later failure settles the request `FAILED` rather than leave it claimed for the sweep to identify
  and charge again. `RATE_LIMITED` and `BUSY` are refused before anything is charged:
  the worker releases the claim and the request waits for the sweep. A correction's refusal (`UNKNOWN_PAGE`,
  `RANK_NOT_IDENTIFIABLE`, `NO_RECEIVER`, `NEEDS_VISION`), which `identify` never raises, is noticed as a fault and
  settles `FAILED` (`VENDOR_ERROR`). Every settling write (`settle`, `deleteWaiting`)
  is conditional on the row still `WAITING`, so a request discarded while the model worked is not resurrected
  (counted at INFO, nothing written; the kept-answer transaction's own throw is counted at ERROR, since
  `Transaction.execute` cannot answer "not written"). A retry's write (`resubmit`) is conditional on the row not
  `WAITING`, so of two retries at once one wins and the other's new photo is deleted. Nothing retries on its own. A sighting carries one identification:
  `correctIdentified` refuses one that already has it (`notYetIdentified`, `AlreadyIdentifiedException`) before a
  request is saved. A correction asks the catalogue only about the participants it adds. Tests script the identification
  with `EcologyScriptedIdentificationCommand`, which `EcologyTestContextInternal` provides unscripted and
  `EcologyTestContext.identificationCommand()` hands out.
- **The release.** An identification whose vision call fails is given back: `IdentificationBudget.release` (usage)
  returns the reserved identification, so a vendor error or timeout costs the naturalist nothing; a reply that is not
  kept still costs one (the call was spent).
- **The jobs.** `PendingIdentificationJobs` (management-console) calls `PendingIdentificationCommand.resume()` at
  `ApplicationReadyEvent` and every 5 minutes (`naturalist.identification.resume-ms`, first run one interval after
  startup), which hands every claimable `WAITING` request (left by a restart, a released claim or a stale claim) back
  to the worker, and `purgeSettled` daily (`naturalist.identification.purge-cron`, 03:41) for `NOT_KEPT`/`FAILED` rows
  submitted over 30 days ago, with their photos; each row is deleted only while still settled (`deleteSettled`), so
  one retried since the purge read it stays, with its photo. A failure in either is noticed and swallowed. `IdentifyRateLimitFilter`
  limits the journal's identify submits and retries as it does `/identify`. A hosted database needs
  `deploy/migrations/2026-12-17-add-pending-identification.sql` run before this ships.
- **The sighting form's toggle.** Each "Who took part" row posts a `participantMode` (`search` | `identify`) aligned
  with `participantRef`, `participantCount` and `participantStage`; the one identify row's photo and target are the
  single fields `identifyPhoto` and `identifyTarget`. The console offers the toggle only when the
  `naturalist.hasVision` request attribute is true (and, on the edit form, the sighting has no identification yet),
  and checks it again on the POST before any call: a second identify row or a missing VISION refuses the form with
  nothing spent. A save with an identify row submits a request and lands on `/journal` with the flash `submitted`;
  three already waiting refuses the form (`422`) with "You have 3 identifications in progress — check back when one
  finishes.". A photo store that is full or times out refuses the form too (`notBusy` at WARN), with "The photo
  store is busy. Wait a moment and try again."; `/identify` redirects with `?limit=BUSY` for the same. The sentences are the identify page's (`JournalIdentifyWords`, duplicated there because the console
  cannot depend on identification-console). `GET /journal/sightings/new?organism=<domain|rank|name>` starts with that organism's Search row.
- **`/identify` records here.** identification-console reads ecology-api (a console reading another domain's api):
  `POST /identify` is `recordIdentified` with no searched participants, and lands on `/journal` with the flash
  `submitted`.
  `IdentifyRow`'s `location` (the naturalist's words for where, at most 200 characters) and `area` (the typed cell, the model's hint) and the
  sighting's `observedOn` are context for the model only, never stored through the row. The sighting's own grid
  area is `recordIdentified`'s separate `area` argument, stored on `Sighting.area` (private to the owner like the
  rest of the sighting): `/identify` passes the typed cell, else the one read from the photo's EXIF
  (`GridCell.resolve`); the sighting form has no area input and passes null (`IdentifyRow.of`). A not-kept request keeps the model's
  evidence and EOL's lineage (root first, null when unplaced) in its `Answer`. The journal is the intake;
  nothing it records reaches a public page until its naturalist shares a photo and the admin approves it.
- **What the naturalist sees of a request.** `/journal` shows the submitted notice once (flash `submitted`), then one
  page of `PendingIdentificationQuery.forNaturalist(owner, PageRequest.console(0))`, newest first, above the
  timeline: `Identifying '<target>' — check back soon`, `<target>: <why, in a few words>` (not kept) or `<target>:
  could not be identified (<why>)` (failed), each linking `/journal/identifications/{id}`. That page (owner-scoped:
  another naturalist's is the journal's 404) shows the status, the photo's tile, the longer sentence and the model's
  words (not its routing note), Try again (`POST …/{id}/retry`: `target`, prefilled, and `photo`, required only when
  the photo was deleted for showing an address) for a settled request, and Discard (`POST …/{id}/discard`). A refused
  Try again comes back to the page as `?error=<target|unusable|waiting|busy|photo|refused>`, so it reads the request
  once; the rate filter's `?limit=RATE` shows the rate notice. `GET …/{id}/tile` streams the TILE variant from
  `JournalSettings.PENDING_PHOTO_SPACE` to the owner alone (`private, no-store`; else an uncached 404).
- **Rank pages read the journal.** insects-console, plants-console, arachnids-console and vertebrates-console read
  ecology-api (a console reading another domain's api): every order, family, genus and species page shows the signed-in naturalist a section,
  "Your journal (only you see this)", from `SightingQuery.forNaturalistAndParticipant(owner, ref, page)` (their own
  sightings with exactly that rank as a participant, no roll-up, newest first, paged by `?journalPage=`) and one
  `photos().forSightings(ids)` read, keeping the photos tagged with that rank. Signed out, nothing is read. Photos link
  to `/photos/{photo}` and its tile, which the photos domain serves to their owner alone while the photo is private.
- **One zone's reads.** `SightingRepository.summaryOfZone(owner, zone)` answers a `ZoneSightings` (`ReadModel`): each
  `ParticipantSeen` with the owner's sightings in that zone it took part in, and each `PairSeen` (unordered: `first`
  sorts before `second` by `PairSeen.REF_ORDER`, domain then rank then name, the invariant `pairOrdered`) with the
  sightings that recorded any interaction between the two and, per kind, the sightings that recorded that kind. Both
  adapters build per-sighting participants and interactions and call the one fold, `ZoneSightings.fold`; a stored
  sighting that fails its rules is skipped and counted at WARN. `getByNaturalistZoneAndPair` pages the sightings behind
  one pair, either direction, newest first. Another naturalist's sightings never count, on any zone. The rdbms
  zone reads drop a participant whose stored ref no longer resolves (counted at WARN), while the mock stores refs and
  never drops one; this difference is intended.
- **Patterns of one participant.** For `Of(X)` a stakeout is in the pattern when X is its target or among its
  finds; X counts as seen on a stakeout that targeted it (even an empty one) and on a stakeout that found it, a
  zone's included (a find with no count stands for one). Only stakeouts that targeted X give rates ("visitors per 10
  minutes"), so a zone's never gives one. `Between` counts only stakeouts of the object, and a zone's records no
  interaction, so it is never in one. A find in words only is in no pattern.
- **The journal is one list.** `/journal` pages newest first across sightings, stakeouts and stories with a keyset cursor
  (`JournalCursor`: instant, then id); each kind answers `olderThan(owner, cursor, limit)`. The merge lives in core:
  `JournalQuery.timeline().page(owner, cursor, size)` (`EcologyTimelineQueryImpl`) answers a `JournalTimeline` of
  `JournalEntry`s (`OfSighting` / `OfStakeout` / `OfStory`) in `JournalEntry.NEWEST_FIRST` order and the `older` cursor, from
  one read per kind. The console only words and renders it.
- **Behaviour lives in core, the console only renders.** A pattern carries the entries behind its counts
  (`Pattern.entries()`, newest first, from the pattern's own reads). The participant picker's search, the codec's
  `supports` filter and the cap are `ParticipantQuery.search(term, limit)` (`EcologyParticipantQueryImpl`), which
  answers `ParticipantCandidate`s (reference and stored rank). Which entries can be recorded as a sighting is
  `ParticipantQuery.canBeSighted(ref)`: an organism at any rank, catalogued or not. `JournalSightingLinker` (the catalog's
  `SightingLinker`) builds the form's address from it for the relationship graph, the console's and the app's.
- **Zone stakeouts in a hosted database.** A hosted database needs
  `deploy/migrations/2026-12-29-zone-stakeouts.sql` run before this ships.
