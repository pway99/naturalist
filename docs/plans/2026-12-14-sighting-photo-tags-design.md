# Sighting photos: upload while recording, tag who's in them

Pat, 2026-12-14. Short design; extends fix 3 of "Making entries quick to record" in
[2026-12-13-ecology-domain-design.md](2026-12-13-ecology-domain-design.md).

## Why

A naturalist in the garden takes the photos first and writes the entry second. Today a sighting gets photos
only after it is saved, one per submit from the sighting page. And one photo often shows many organisms (a
meadow): the journal should know which of the sighting's participants each photo shows, so a participant, and
later an organism page, can show "my photos of it".

## Goals

- "Record a sighting" takes zero to ten photos in one field. On a phone that field offers the camera, the
  library and files (`accept="image/*" multiple`, no `capture`, which would hide the library).
- Each photo records which participants of its sighting it shows (its tags).
- The sighting page lets the naturalist tick "Who's in it" per photo, and each participant row lists the
  photos it appears in.

## Non-goals

- No regions or boxes: a tag says "in this photo", not where.
- No tagging on the new-sighting form (approach C, parked until tags have been used).
- No photos on stakeouts, finds or the edit form (the sighting page already adds them).
- No vision identification from these photos (photo-first entry stays stage 2).

## Anti-goals

- A bad photo never loses the entry: the sighting is saved, the photo is skipped and named.
- A tag never names something that is not a participant of the photo's own sighting.

## Approaches

- **A. The photo carries its tags (chosen by Pat).** `SightingPhoto` gains the participants it shows.
- B. The participant carries its photos. Rejected: participants are written before any photo exists, and a
  value object would drag photo ids through every edit of the participant list.
- C. A, plus tagging in the form as photos are chosen. Parked: the form's first real script, worth it only
  once A is in use.

## The design

**Model.**
- `SightingPhoto` gains `List<EntityRef> shows` (possibly empty), named by participant subject, the way
  `Interaction` already names its ends (participants are distinct by subject).
- Invariants: no null elements, each a valid `EntityRef`, no duplicates.
- "Each is a participant of the sighting" crosses two entities, so the photo command checks it against the
  stored sighting and refuses otherwise.

**Commands** (`JournalCommand.PhotoCommand`):
- `add` takes the upload as today. When the sighting has exactly one participant the photo is tagged with it;
  otherwise it starts untagged.
- New `tag(viewer, photoId, List<EntityRef> shows)` replaces the photo's tags. Owner only, as `remove`.
- `SightingCommand.correct`: a participant dropped from the sighting is dropped from its photos' tags in the
  same transaction. A sighting corrected down to one participant does not auto-tag existing photos (my call:
  the naturalist may have untagged them on purpose).

**Storage.**
- New table `sighting_photo_subject (photo_id → sighting_photo, subject_domain, subject_rank, subject_name)`,
  primary key on all four, the same subject columns as `sighting_participant`.
- The table goes in the `ecology.sql` schema, with a migration `deploy/migrations/2026-12-14-add-sighting-photo-tags.sql`.
- Deleting a photo or a sighting deletes its tag rows first.
- The mock, the TestEntitySource and its JSON carry the same rows, so the in-memory and Postgres adapters stay in step.

**The new-sighting form.**
- The form becomes `multipart/form-data`, with one `photos` input (`multiple`).
- The controller records the sighting, then adds each photo through `photos().add`.
- A photo the store refuses is skipped and counted, and the redirect to the sighting page carries a note:
  "2 of 5 photos could not be added".
- More than ten photos refuses the form before anything is saved, with the form shown again and a message.
- The request cap (`spring.servlet.multipart.max-request-size`, now 22 MB) rises to 100 MB. That is
  Cloudflare's own limit on a request body under the Free plan (ADR-027), so a higher cap would never be
  reached. Ten typical phone photos (3–8 MB) fit. A request over the cap gets the "too large" page, telling
  the naturalist to send fewer photos at once. The per-file cap is 100 MB, the same as the request cap (Pat, 2026-12-14): one oversized photo reaches the
  upload's own size limit (20 MB), is skipped and counted, and does not lose the new sighting.

**The sighting page.**
- Under each photo tile is a small "Who's in it" form, one checkbox per participant, posting to
  `/journal/sightings/{id}/photos/{photoId}/tags`.
- Each participant row shows tiles of the photos tagged with it.

## Left to the builder

- Wording of the skipped-photo note and of the ten-photo refusal.
- Layout of the checkbox form under a tile, within the existing `journal-*` CSS.
- Whether the tile list per participant links to the photo or scrolls to it on the page.
