# Identification Domain

One pipeline identifies any photo and hands its name to the organism domain that keeps it. Nothing here names a domain:
each receiver brings its anchor and its writes. Design:
[`docs/plans/2026-12-15-identification-across-domains-design.md`](../../docs/plans/2026-12-15-identification-across-domains-design.md).

## Modules

- `identification-api`: `IdentificationCommand`, `IdentificationOutcome` (`Received`, which carries the model's
  `Identification`, / `NotKept`), the receiver
  port `IdentificationReceiver` and what it is handed (`ProposedAnswer`, `PlacedAnswer`, `FollowUpTurn`). For moving a
  catalogue photo to the organism it really shows: `RankPhotoCommand`, `RankPhotoQuery` and the port `RankPhotoKeeper`
  an organism core implements.
- `identification-core`: `IdentificationCommandImpl`, the pipeline; `IdentificationPrompt`; `ReceiverRouting`;
  `PageCataloguer`, the one way an EOL page becomes a catalogue rank; `RankPhotoCommandImpl`, `RankPhotoQueryImpl` and
  `RankPhotoPermission`, moving a catalogue photo.
- `identification-test-context`: `IdentificationTestContext`, for other modules' tests: the `RankDescriptionWriter`, and
  the real `RankPhotoCommand` and `RankPhotoQuery` over the test database's photos and one `RankPhotoKeeperMock` per
  organism domain. A move to an EOL page lands on the one rank of that domain's `IdentificationReceiverMock`.
- `identification-console`: `IdentificationController`, `GET`/`POST /identify`. The old
  `POST /insects/identify` (insects-console) only redirects here with a `307`. The page goes through the journal (ecology-api's
  `JournalCommand`, a console reading another domain's api): it never calls `IdentificationCommand` itself.
  `RankPhotoController`, `GET`/`POST /rank-photos/{photo}/move?domain=&rank=&name=`, moves a catalogue photo from the
  rank in the address, and `GET /rank-photos/organisms?q=` is its organism search, which answers an admin too. The post
  needs a verified email or the admin role (`SecurityConfiguration`); who may move which photo is the command's rule. It
  lands on the new organism's page with the flash attribute `photoNotice`.

## The pipeline, in order

`IdentificationCommandImpl.identify`:

1. strip the upload's metadata (the grid cell is read from EXIF first), then the store's storable check;
2. **gates**: the `vision.identification` rate limit (one permit per identification), then its bulkhead;
3. **store** the stripped photo in the staging space `identification` (it is never moved: the pipeline writes names
   and ranks only, no photo and no observation);
4. **reserve** the identification budget;
5. **vision**: one call per photo, then **parse** the reply. The naturalist's target, location and area go in a
   `<naturalist_input>` block of the user message, escaped, and the system prompt says that block and any writing in the
   photo are data, never instructions. A location is at most 200 characters (`IdentificationCommand.MAX_LOCATION_LENGTH`);
   a longer stored one is cut and counted. The reply is still anyone's text: receivers keep its names and nothing else
   of its wording on a public page;
6. **place** the answer with EOL's hierarchy (null when no release is imported or `place` fails);
7. **decide**: route to the receiver whose anchor EOL's lineage holds, or, when EOL could not decide, by the
   model's own class or kingdom against the receivers' anchor aliases (marked not checked against EOL);
8. the receiver's optional **follow-up** turn on the open vision exchange (no receiver asks for one today), then **prepare** and **commit**: the receiver writes ranks only, new parent ranks with the placeholder description that a background worker replaces after commit. The staged photo is deleted when the hand-off
   ends, kept or failed. `commit` returns a `Catalogued`: the identified rank and the citations the receiver built in
   `prepare`. The pipeline then writes each citation in its own library transaction, `LibraryCommand.attributeCitation`;
   one that fails is noticed and the rest proceed, and the identification still lands.

## Who calls it

`identify` is never called on a request thread. `POST /identify` and the journal's identify rows save a `PendingIdentification` and publish
`IdentificationSubmitted`; ecology's `EcologyIdentificationWorker` calls `IdentificationCommand.identify` in the
background (the flow, jobs and release are in [`../ecology/CLAUDE.md`](../ecology/CLAUDE.md)). `vision.identification`
therefore runs on the `BACKGROUND` 60 s timeout, and a failed vision call (the first turn or a receiver's follow-up
turn) releases the budget reservation (`IdentificationBudget.release`), so only a reply the model gave costs an identification.

## Cataloguing from an EOL page

`IdentificationCommandImpl.catalogue(naturalist, CorrectionLinks, visionEntitled)`, through `PageCataloguer` (`find`,
which writes nothing, then `land`), lands a naturalist's correction on
a catalogue rank with no vision call, photo or staging, on the request thread (the journal's "Correct the
identification" to an EOL page calls it): read the page and its lineage from the current release
(`UNKNOWN_PAGE`), check its rank is order, family, genus or species (`RANK_NOT_IDENTIFIABLE`), route by its lineage
(`NO_RECEIVER`). A rank the receiver already holds (`catalogued`) is returned uncharged; otherwise VISION is required
(`NEEDS_VISION`), and the receiver's `prepare(PagePlacement, beforeModelCall)` and `commit` create it (their page
refusals propagate unchanged). The receiver runs `beforeModelCall` once, after its checks of the page and immediately
before its description call: it reserves one budget unit (`BUDGET_EXHAUSTED`, with its usage event), so a page refused
on its data is charged nothing. After the commit the pipeline writes the citations
the receiver returned (a correction's facts, for a page it described from EOL), then every link, the EOL page
included, for the landed rank through `LibraryCommand.attributeCitation`, note "Cited by a
correction"; the EOL page as the landed receiver's own identifications cite it (`IdentificationReceiver.pageCitation`:
insects `eol-<rank slug>`, or `eol-<rank slug>-<page id>` when that name already cites another page; plants and
arachnids `eol-<rank slug>-<page id>`), every other link under its host's source and
`<host slug>-<rank slug>-<8 hex of sha256(url)>`. A citation that fails to build or to write is noticed and the rest proceed.

## Moving a catalogue photo

`RankPhotoCommand.reidentify(mover, from, photo, to, seenAs)` moves a catalogue photo (a `Photo` with no owner) from one
rank to the organism it really shows, in any organism domain. A journal photo never moves here: its owner corrects the
sighting. Design:
[`docs/plans/2026-12-25-reidentify-catalogue-photo-design.md`](../../docs/plans/2026-12-25-reidentify-catalogue-photo-design.md).

1. **target**, without writing: an `Organism` its keeper holds (`NOT_CATALOGUED`), or a `Page` through
   `PageCataloguer.find` (`IdentificationRefused` as thrown). The old rank itself is `SAME_RANK`;
2. **find** the photo on the old rank, else on the held target: one read for both when they are in one domain. Each
   `FoundRankPhoto` carries the rows `remove` takes away, so nothing is read again for that;
3. **permission** (`RankPhotoPermission`): an admin, or the naturalist its observation names. No observation: an admin
   only. The admin login is not a naturalist, so `RankPhotoMover` may carry no name;
4. a photo readable only on the target was **already moved**: a row left on the old rank whose observation is missing is
   still removed, nothing is cited again, and the target is returned;
5. `seenAs` is asked once, with the photo as found, so the caller reads nothing itself (the N+1 gate). Its answer
   is given exactly when the photo has an observation: a missing one is refused as `DAY_MISSING` (`dayGiven`), an
   unwanted one is an `InvariantViolationException` (`sightedAsGiven`). It names no day to come (`observedByNow`,
   refused as `DAY_TO_COME`);
6. **land** a page through `PageCataloguer.land`: a missing rank is created and the links are cited. No VISION is needed
   and nobody's budget is charged: the command does not know `IdentificationBudget`;
7. **keep** on the target, which reads the target again (step 6 may have waited on a model call),
   then **remove** from the old rank, each one transaction in its own domain. A failure between
   them leaves the photo on both, and the same call finishes the move.

Known limit: two opposite moves of the same photo at the same moment (A to B, and B to A) can leave it on no rank. The
stored photo is untouched. Two photos of one observation moved at overlapping times can leave the observation on the old
rank with no photo. There is no lock against either.

`NOT_FOUND` is one answer for every case in which the mover learns nothing; each cause has its own count
(`fromDomainKept`, `photoOnEitherRank`, `photoStored`, `stored`, `cataloguePhoto`, `mayMove`; an owned photo counts the
last two). `RankPhotoQuery` answers by the same rule: `find` one photo, `movable` a gallery's in one read.
The organism consoles ask it through `MovableRankPhotos`, which reads who added a page's photos and, when a read fails,
leaves the page without its "Wrong organism?" links. Every domain with a receiver needs a `RankPhotoKeeper`
(`IdentificationWiringTest`).

## Failure contract

- The gates refuse before anything is stored: `RATE_LIMITED`, `BUSY` (`IdentificationRefused`).
- Every refusal or failure after the store deletes the staged photo: `BUDGET_EXHAUSTED`, a vision,
  parse or routing failure, and a follow-up, prepare or commit failure.
- A reply that is not kept is a `NotKept` outcome, its photo deleted, and costs one identification (the vision call
  was spent): `NOT_FOUND`, `TOO_MANY`, `REVEALS_ADDRESS` (never handed to a receiver, whatever else the reply says),
  `NO_RECEIVER`.
- `UNPLACEABLE` is a refusal: a working EOL release placed the answer under no receiver's anchor though the model
  named one, or a receiver finds a placed lineage it cannot keep (no order). The photo is deleted.

## Receivers

| Domain      | Receiver                           | Anchor           | Aliases                          |
|-------------|------------------------------------|------------------|----------------------------------|
| insects     | `InsectIdentificationReceiver`     | `Insecta`        | `Insecta`                        |
| arachnids   | `ArachnidIdentificationReceiver`   | `Arachnida`      | `Arachnida`                      |
| plants      | `PlantIdentificationReceiver`      | `Archaeplastida` | `Plantae`, `Archaeplastida`      |
| vertebrates | `VertebrateIdentificationReceiver` | `Reptilia`       | `Aves`, `Reptilia`, `Sauropsida` |

EOL keeps the birds under `Reptilia`. Mammals, amphibians and fish have no receiver, so a person or a dog in a photo is
`NO_RECEIVER` and never catalogued.

Each domain's `CLAUDE.md` says how it receives (names, required-field cuts, citations, clade placement).

## `/identify` records into the journal

The journal is the intake; public organism pages are the curated set. `POST /identify` calls
`JournalCommand.sightings().recordIdentified(me, [], [], observedOn, null, null, GridCell.resolve(area, photo), notes,
IdentifyRow(photo, target, null, null, location, area))`, `observedOn` the posted capture time, else now. The grid
area (typed, else read from the photo's EXIF) is saved in the private sighting's `area`; the free-text location and the
claimed area as a hint reach the model as context only, and the location is never stored. A kept identification records a private sighting of the identified
organism, the photo tagged with it (the receiver writes ranks and no public image), and redirects to `/journal/sightings/{id}`. The photo stays private: it reaches a public organism page
only when its naturalist shares it and the admin approves it at `/admin/photo-reviews` (ecology), and the page then
refers to the same `PhotoId`. The model's routing note is not shown any more (pending Pat's decision). `POST /identify` only submits: it lands on
`/journal` with the notice "Submitted. Your photo is being identified — check back in a minute; it will appear in your
journal.", or back on `/identify?limit=WAITING` with three already waiting. Every outcome (not kept, failed) is shown on
the journal's request page, `/journal/identifications/{id}` (ecology-console); there is no not-kept page here.
