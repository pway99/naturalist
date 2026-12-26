# Re-identify a catalogue photo from its rank page: design

Status: Approved by Pat, 2026-12-25, with the ruling under "Who may do it".

## Intent

Pat, 2026-12-25: "Image does not belong to its associated rank. We need a process for re-identifying an image defined
within a rank."

The case: `/plants/aristolochia-californica` shows two photos. One is a pipevine. The other is Pat's Rose Marie magnolia.
Both sit under one seeded observation ("pipevine in flower on the east trellis — two photos", "east trellis wall"). Pat:
the two plants "are in completely different zones and not at all related". Sharing an observation was itself a mistake.

## Today

- `SightingCommand.correctIdentification` moves a photo, but only through the journal sighting that holds it.
- A **catalogue photo** has no owner (`Photo` with a null owner, always public) and no sighting. Nothing in the app can
  move one. On the local database, 27 of 41 rank photos are catalogue photos: 22 insect, 4 plant, 1 arachnid. The other 14
  are owned and in a journal. No photo is on two ranks.
- 14 of the 27 sit under an organism observation; 13 have none (`OrganismImage.observationId` null).
- `IdentificationCommand.catalogue(naturalist, links, visionEntitled)` turns an EOL page into a catalogued rank,
  creating it and its missing parents, and cites the links. It needs no sighting, but it does need a naturalist, and VISION
  and budget to create a rank.
- **The admin login is not a naturalist.** It holds `ROLE_ADMIN` only: no `NaturalistName`, VISION or budget. No naturalist
  account holds `ROLE_ADMIN`. So `catalogue` as it stands refuses the admin even for a catalogued page.
- Each organism domain already has `PhotoCommand.share` and `withdraw`, for journal photos. `share` always makes an
  observation and stores no place or notes; `withdraw` never touches an image without an observation.
- The plants catalogue has no magnolia. EOL has the genus *Magnolia* (page 39963034) but no 'Rose Marie'.

## Goals

1. From a rank page, an admin or the naturalist who added the photo moves one catalogue photo to the organism it really shows: any catalogued rank in insects,
   plants or arachnids, or one named by its EOL page.
2. Other photos of the old rank, and the observation they sit under, are untouched.
3. Nothing recorded for the wrong organism follows the photo unless the person moving it chooses it.
4. A move that fails part way is finished by submitting it again. A wrong move is undone by moving the photo back,
   which does not bring back the old observation's text.

## Non-goals

- Journal photos. Their owner corrects the sighting; that stays the only way to move them.
- An owned photo still on a rank page after its sighting was deleted. Nothing can move one today, and this does not either.
  The local database has none.
- Asking the vision model what the photo shows. The person moving it already knows.
- Photos on cultivars, and cultivars that belong to a genus instead of a species.
- Deleting a photo, moving several at once, or letting visitors report a wrong photo.
- Rewriting descriptions or features of either rank, or removing a rank left without photos.

## Anti-goals

- A second way to move a journal photo.
- Copying or re-storing the photo. The same `PhotoId` moves.
- Three copies of the process. The organism domains keep and remove; one command runs the steps.

## Approaches

- **A. Move it on the rank page (Pat's pick, 2026-12-25).** Covers all 27 photos. Costs a small port in each organism
  domain.
- **B. Bring the photo into the journal, then correct the sighting.** One way to move photos, but two steps every time, and
  13 photos have no observation to make a sighting from.
- **C. Fix the magnolia's data only.** Quick, but leaves no process.

## Design

### What they see

Under each catalogue photo in a rank page's gallery, an admin and the naturalist who added that photo see a link, **Wrong
organism?** Nobody else does, and it is not shown under a journal photo. It opens one page shared by every domain:

```
Move this photo
[photo]   Now on: California Pipevine (Aristolochia californica)

What is it?
  [ Search for the organism it is            ]
  or give its EOL page
  [ https://eol.org/pages/39963034           ]   other sources, one per line

About this photo            (only when it has an observation)
  Seen on   [ 2026-05-09 ]
  Where     [            ]   was: east trellis wall
  Notes     [            ]   was: pipevine in flower on the east trellis — two photos

  [Move photo]   Cancel
```

- Exactly one of organism or EOL page is given. Links follow the rules sightings already use (`CorrectionLinks`).
- **Where** and **Notes** start empty, with the old text beside them for reference. **Seen on** starts at the old date and
  can be changed. For the magnolia, Pat gives its own place and "Rose Marie".
- After the move they land on the new rank's page with "Photo moved from Aristolochia californica."
- The page says that the old place and notes are not kept.
- A refusal returns to this page, says why, and keeps what was typed.

### The steps

One command owns the process, in the identification domain: `RankPhotoCommand.reidentify(...)`. Each organism core
implements a small port beside its `IdentificationReceiver`, `RankPhotoKeeper`: find a photo on a rank, keep it on a rank,
remove it from a rank.

1. Look up the target without writing: the chosen organism, or the rank an EOL page is already catalogued as (a new
   read-only lookup beside `catalogue`). Refuse a target equal to the old rank.
2. Find the photo on the old rank. If it is not there but is on the target, the move is already done. If it is on neither,
   refuse.
3. Refuse an owned photo (`cataloguePhoto`, from `PhotoQuery`), and anyone but an admin or the naturalist who added it.
4. If the EOL page has no rank yet, create it. Only here can a rank be written or a model called. Links are cited here
   too, so a refused move cites nothing.
5. **Keep** it on the target: one transaction in the target's domain. A photo already there is left as it is.
6. **Remove** it from the old rank: one transaction in the old domain, taking the image, and its observation only when no
   other image is under it.

The keepers build on the domains' existing share and withdraw transactions rather than copying them.

Keep comes before remove, as in a sighting's correction. A failure between them leaves the photo on both pages, never on
neither, and the same move submitted again finishes it.

### What the moved photo carries

| | |
|---|---|
| Photo, date added | the same |
| Observation | a new one, when the photo had one; none when it had none |
| Observer | the same naturalist |
| Seen on, where, notes | what the admin submitted |
| Grid area, the model's identification | dropped: they were recorded for the old organism |

### Who may do it

Pat, 2026-12-25: "the admin or naturalist who added the photo is able to fully resolve to the correct rank".

- **Who added a catalogue photo** is the naturalist its observation names (`observedBy`). The 13 photos with no observation
  name nobody, so only an admin can move those.
- **Fully resolve** means either of them may create a rank that is missing. It needs no VISION and is charged to nobody's
  budget, as an admin's Redescribe already is. Only catalogue photos open this path, and naturalists cannot add those, so it
  gives nobody new a free model call.
- The command checks this, not only the page. Anyone else gets the same "not found" as for a photo that does not exist.
- A naturalist's email must be verified, as for every other member write. So the page is not under `/admin/`.

### Module changes

- `identification-api` gains the command, the keeper port and a query saying which photos a person may move. The read-only
  page lookup stays inside `identification-core`, shared with `catalogue`.
- The three organism consoles → `identification-api` (which photos get the link).
- `identification-core` → `photos-api` (new; who owns the photo).
- `identification-console` hosts the page and adds what it needs to name ranks and search organisms. The search box today
  lives in `ecology-console`; consoles do not depend on each other, so the builder shares it without copying it.
- `CLAUDE.md`'s module list and DAG are updated with the change.

## The magnolia

- **Local database:** Pat moves it with the new page, to EOL page 39963034. Magnoliales, Magnoliaceae and *Magnolia* are
  created. This is also the acceptance test.
- **Other databases:** none. Nothing is hosted yet, so no migration is needed.
- **Seed files:** they carry the same mistake into every new deployment. The magnolia gets its own observation there, under
  the genus *Magnolia*; the three ranks are copied from what the real move created, once Pat has read them. The
  pipevine's note loses "two photos".

## Testing

- The command: every refusal, a target in the same domain and in another, a failure between keep and remove and its retry,
  and no rank created or budget spent on a refused move.
- Each keeper, the same contract in all three domains: a shared observation survives, an unshared one goes, a photo with
  no observation moves without one.
- The page: open to an admin and to the naturalist who added the photo; not found for another naturalist; login for a
  visitor. The link shows for exactly the same people, and never under a journal photo.

## Left to the builder

Names, the read model's shape, the page's address, how galleries learn which photos are catalogue photos (one batched read,
never one per photo), and the slices.

## Calls made here

1. An admin or the naturalist who added the photo (Pat's ruling).
2. Where and Notes start empty; the date starts at the old one; the observer stays.
3. *Magnolia* at genus, with "Rose Marie" in the notes.
4. The seed files are fixed by adding *Magnolia*, not by dropping the photo.
5. Moving a photo back does not restore the old observation.
6. Owned photos whose sighting was deleted stay out of scope.

## As built (2026-12-25)

- The command asks for the new sighting through a function it calls with the photo it found, after the permission check, so the
  photo is read once per request.
- Two more refusals: the day is missing, and the day is still to come. Both show the date message.
- The page names the organism by its scientific name only.
- Known limits: two opposite moves of one photo at the same moment can leave it on no page (the stored photo is untouched); a retry
  after a half-finished move keeps the details given first.
- One move reads each rank's photos once, before anything is written: `RankPhotoKeeper.find` takes every rank of its domain
  and answers a `FoundRankPhoto`, which carries the rows `remove` takes away. `keep` alone reads the target again, because
  creating a rank waits on a model call and the same move may have been sent twice. The command looks the organism up once;
  `find` and `keep` no longer do (Pat, 2026-12-25). `RankPhotoMoveOverRealKeepersTest` (management-console) runs the whole
  move over the real plant and insect ports under the N+1 gate.
- Open: the page of an insect the catalogue does not hold is not in that test. `InsectCatalogIdentificationTransaction` reads
  each rank again when it saves a new one, on every identification, and the gate reports it.
- Known limit: two photos of one observation moved at overlapping times can leave the observation on the old page with no
  photo, because each move saw the other's photo still under it.
