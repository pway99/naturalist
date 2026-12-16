# Identify an organism while adding a sighting — design

Status: draft for Pat's approval (2026-12-15).

## Intent

Pat, 2026-12-15: "it should be part of the sighting process. I'd like to add a sighting and have it identify the
organism in the process." Recording a sighting in the journal today means first finding the organism in the catalogue
picker. When the naturalist does not know what they saw, that is the wrong order: they have a photo, not a name.

## Goals

- On the sighting form, each "Who took part" row can **search** the catalogue (today) or **identify from a photo**
  (new). It is a per-row choice, so a naturalist never pays for an identification of an organism the catalogue has.
- An identified row ends as an ordinary participant: the catalogue entry the identification found or created.
- The photo is **private to the journal** by default. It belongs to the sighting and is tagged with the identified
  organism, so it is associated with the journal and the organism at the same time.
- On the organism's own page, the naturalist sees **their own journal sightings and photos of it, visible only to
  them**. Everyone else sees only what has been shared.
- The naturalist may **share** a journal photo on the species page later. It goes public only after a reviewer
  approves it; that approval is the one place where a journal photo becomes public.

## Non-goals

- Identifying from a stakeout's finds (stakeouts keep the picker; a later slice may reuse this).
- Several organisms in one photo, tapping the subject, blurring addresses (the identification design's later slices).
- Changing `/identify` itself: its photo stays public as today.
- Un-sharing a shared photo (a later slice; the private copy is never touched by sharing). Deleting the sighting
  or its photo leaves an already-shared public copy in place until that slice (my call); a submitted, not yet
  reviewed photo leaves the queue with it.
- Integrating EOL, iNaturalist or BugGuide into the review beyond outbound links.

## Anti-goals

- A journal photo, or the place it was taken, reaching a public page without the naturalist pressing Share.
- A second identification path beside the shared pipeline (no ecology-side vision call).

## Approaches

- **A. A "name only" mode in the identification pipeline (chosen).** Everything runs as today (gates, budget, vision,
  EOL placement, routing, the privacy refusals) and the receiver creates any missing ranks, but stops before the
  observation and the photo. The journal keeps the photo as a sighting photo. Sharing copies it into the organism's
  domain later. Private by construction; one public door.
- **B. Keep the photo in the organism domain, marked private.** Every public page in insects, arachnids and plants that
  lists observations or photos must filter on the mark; one miss leaks a private photo; the photo is stored twice.
  Rejected.
- **C. The journal calls the vision model itself.** Loses EOL placement, routing, the budget and the refusals; a second
  identification path. Rejected.

Pat chose A (2026-12-15) and added: the photo must be associated with the organism and the journal at once, and the
species page shows the naturalist their own journal entries privately.

## The design

### 1. The pipeline learns "name only"

- `IdentificationCommand.identify` takes what to keep: `KEEP_PHOTO` (today's `/identify`) or `NAME_ONLY`.
- `NAME_ONLY` runs the same steps up to and including the receiver, which creates the missing ranks (C4 cut, required
  fields, citations, placement) but no observation and no image. The staged photo is deleted from the `identification`
  space when the run ends, kept or not; the journal stores its own copy.
- The outcome for a kept name carries the identified rank's `EntityRef` and the machine identification
  (`observation.Identification`: confidence, evidence, runner-ups), plus the routing note. A not-kept outcome is as today.
- Each receiver (insects, arachnids, plants) splits its catalogue transaction so the ranks can be written without the
  observation and image.

### 2. The sighting form

- Each participant row has a toggle: **Search** (today's picker) or **Identify from a photo** (a file and an optional
  "what to look at" target, the same target `/identify` takes). **One identify row per save** (my call, following
  Pat's "single subject first"); the other rows search. To identify a second organism, edit the sighting: the edit
  form has the toggle too.
- **The journal runs it, in ecology-core** (my call: behaviour lives in core, the console renders). A journal command
  takes the sighting form's fields plus the one identify row, through an `ecology-core` → `identification-api` edge.
- **The rest of the form is checked first** (my call), so a mistake never costs an identification. Then
  `IdentificationCommand.identify(..., NAME_ONLY)` runs. A kept name becomes the row's participant; if a Search row
  already names the same entry, the two merge into one participant. The photo is added as a sighting photo whose
  `shows` tag is that participant, and the sighting carries the `Identification` in its existing slot.
- **No interactions with the identify row in the same save** (my call): it has no name until the model answers. Add
  them by editing the sighting.
- Not kept (not an insect, arachnid or plant; unplaceable; refused for privacy): nothing is saved, and the form comes
  back with the model's answer for that row and the other inputs intact (the photo must be chosen again, as the form
  already says for photos). The naturalist can switch the row to Search.
- Gates as `/identify`: identifying needs the VISION permission and counts against the budget and rate limit. The
  journal checks VISION itself (my call), since `/journal/**` needs only a verified member; a naturalist without it
  sees only Search.

### 3. The species page shows the naturalist's own journal

- Insects, arachnids and plants rank pages (order, family, genus, species) get a private section, "Your journal (only
  you see this)", for the signed-in naturalist: their sightings with exactly this rank as a participant, newest first,
  with their photos tagged with it (my call: exact rank, no roll-up of a genus's species).
- It reads through an ecology api query scoped to the owner (one batched read per page, paged). The journal's
  owner-only rule holds: no other naturalist ever sees it.

```
Misumena vatia — goldenrod crab spider
  [public photos …]
  ── Your journal (only you see this) ──
  14 Dec · front-yard meadow · 1 photo   [Share on this page]
```

### 4. Sharing, after review

Pat, 2026-12-15: sharing goes through review, as the journal design decided ("private by default; shared with
everyone after review"). There are no qualified curators yet, so Pat is the reviewer (`ROLE_ADMIN`), and he
double-checks with EOL, iNaturalist, BugGuide and his own Claude Code and chat sessions.

- **Share on this page**, on a journal photo tagged with an organism (in the species-page section and on the sighting
  page), **submits** it. Its status goes private → submitted → shared, or returned with the reviewer's note. The
  naturalist sees the status on the photo.
- **Review queue** under `/admin/` for `ROLE_ADMIN`, oldest first. Each item shows the photo, the organism it is tagged
  with, the machine identification when there is one (confidence, evidence, runner-ups), and links that help the
  double check: the organism's EOL page, an iNaturalist search for the name and, for insects and arachnids, a BugGuide
  search (my call: plain outbound links, no integration). Approve or return with a note.
- **Approve** copies the photo into the organism's domain as a new observation of that rank with that image. The shared
  copy carries the date and the naturalist, **not** the zone, sub-zone or grid cell. The journal side keeps the link to
  the shared copy.
- Each organism domain offers a "share a photo of this rank" command for the copy (insects has photo commands;
  arachnids and plants got write ports in the identification work).
- Any photo tagged with an organism may be submitted, identified or not: review is the check a photo that never went
  through identification gets.

## Constraints

- The repo's rules: typed ids, UUIDv7, the Observer, the N+1 gates, paged queries, no `var`, the DAG.
  `ecology-core` → `identification-api` is a core-to-api edge (rule 2). Consoles stay adapters.
- `docs/observability-standards.md`: a not-kept identification is an outcome, not an error.
- The model call costs money: one call per identified row, never retried by the form.

## Left to the builder

- Exact names of the mode, outcome fields, statuses and commands; the storage of the share status and the link to the
  shared copy (journal side; an organism's `EntityId` may be held by ecology, ADR-022 as amended).
- The rank-page section's paging and its include shape in each console.
- Slicing: a sensible order is (1) name-only mode, (2) identify on the sighting form, (3) the private rank-page
  section, (4) submit, review queue and approve.

## Rulings settled before PR 3 (Pat, 2026-12-15)

- **The journal is the intake; public organism pages are the curated set.** Every photo a naturalist takes lives in
  their journal. A photo reaches a public page only when its owner shares it and a reviewer approves it.
- **Observe and Add photo on species pages become journal shortcuts** (insects and plants; arachnids gain them): they
  open a new sighting with the organism filled in (and the photo attached), saved privately.
- **`/identify` goes through the journal.** A kept identification records a private sighting of the identified organism
  with the photo tagged, and lands the naturalist on that sighting with a Share button. Nothing is published directly.
- **Reviewer:** Pat, under the admin login, for now. A curator role for approved naturalists may come later.
- **One stored file.** Approving a share does not copy the bytes: the public page references the same stored photo
  through one shared photo store with an access check (Pat: all photo handling in one place, the seam for compression and an external image host).
- **Correcting an identification moves the photo** (Pat, later on 2026-12-15, replacing the build's lock rule).
  Replacing organism A with B on a sighting moves everything with it: the sighting (in its zone) names B, the photos'
  tags name B, and a shared photo's public listing moves from A's page to B's page, the same stored photo, staying
  public without a second review. B may be in another domain and at any rank; moving up the tree (species to genus or
  family) is the expected "less sure" correction. An organism is never left without one: removing it outright while a
  photo is shared for it is refused.
- **A wrong tag** (Pat, 2026-12-15): if some organism is in the photo, the naturalist corrects it to whatever rank fits,
  as coarse as "an insect" or "an arachnid". If the photo shows no organism, it is just a zone photo: it leaves the
  organism pages and joins its sighting's zone gallery. Class level (Pat: "we should be able to assign a 'class'"): a class rank above
  order, Insecta for insects and Arachnida for arachnids, assignable as a correction target. Visibility (Pat: "if a photo is public then its public lets not revoke
  permissions"): a public photo stays public when it becomes a zone photo, even in an unshared zone, and unsharing
  that zone later does not make it private; a private one stays private. No zone (Pat: "its still a sighting that
  gets updated"): the photo stays on its sighting, the organism tag is dropped, and its visibility is unchanged.
  Plants get their real classes (Pat: "Real classes"), not one Plantae
  level. Gap: "just a plant" with no class has no rank to name; the Plantae clade the plants receiver falls back to is a
  clade, not a rank, so it does not cover it.
