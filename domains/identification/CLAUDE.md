# Identification Domain

One pipeline identifies any photo and hands its name to the organism domain that keeps it. Nothing here names a domain:
each receiver brings its anchor and its writes. Design:
[`docs/plans/2026-12-15-identification-across-domains-design.md`](../../docs/plans/2026-12-15-identification-across-domains-design.md).

## Modules

- `identification-api`: `IdentificationCommand`, `IdentificationOutcome` (`Received`, which carries the model's
  `Identification`, / `NotKept`), the receiver
  port `IdentificationReceiver` and what it is handed (`ProposedAnswer`, `PlacedAnswer`, `FollowUpTurn`).
- `identification-core`: `IdentificationCommandImpl`, the pipeline; `IdentificationPrompt`; `ReceiverRouting`.
- `identification-console`: `IdentificationController`, `GET`/`POST /identify`. The old
  `POST /insects/identify` (insects-console) only redirects here with a `307`. The page goes through the journal (ecology-api's
  `JournalCommand`, a console reading another domain's api): it never calls `IdentificationCommand` itself.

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

`IdentificationCommandImpl.catalogue(naturalist, CorrectionLinks, visionEntitled)` lands a naturalist's correction on
a catalogue rank with no vision call, photo or staging, on the request thread (the journal's "Correct the
identification" to an EOL page calls it): read the page and its lineage from the current release
(`UNKNOWN_PAGE`), check its rank is order, family, genus or species (`RANK_NOT_IDENTIFIABLE`), route by its lineage
(`NO_RECEIVER`). A rank the receiver already holds (`catalogued`) is returned uncharged; otherwise VISION is required
(`NEEDS_VISION`), and the receiver's `prepare(PagePlacement, beforeModelCall)` and `commit` create it (their page
refusals propagate unchanged). The receiver runs `beforeModelCall` once, after its checks of the page and immediately
before its description call: it reserves one budget unit (`BUDGET_EXHAUSTED`, with its usage event), so a page refused
on its data is charged nothing. After the commit the pipeline writes the citations
the receiver returned (a correction's facts, for a page it described from EOL), then every link, the EOL page
included, for the landed rank through `LibraryCommand.attributeCitation`, note "Cited by a naturalist's
correction"; the EOL page as the landed receiver's own identifications cite it (`IdentificationReceiver.pageCitation`:
insects `eol-<rank slug>`, or `eol-<rank slug>-<page id>` when that name already cites another page; plants and
arachnids `eol-<rank slug>-<page id>`), every other link under its host's source and
`<host slug>-<rank slug>-<8 hex of sha256(url)>`. A citation that fails to build or to write is noticed and the rest proceed.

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

| Domain    | Receiver                         | Anchor           | Aliases                     |
|-----------|----------------------------------|------------------|-----------------------------|
| insects   | `InsectIdentificationReceiver`   | `Insecta`        | `Insecta`                   |
| arachnids | `ArachnidIdentificationReceiver` | `Arachnida`      | `Arachnida`                 |
| plants    | `PlantIdentificationReceiver`    | `Archaeplastida` | `Plantae`, `Archaeplastida` |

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
