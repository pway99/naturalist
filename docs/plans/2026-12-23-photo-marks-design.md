# Mark the organisms in a photo

**Status:** draft for Pat's review, written 2026-12-23. Nothing is built. Builds on
[covering writing in photos](2026-12-23-photo-text-masking-design.md), which comes first, and on the
[injection hardening](2026-12-23-identification-injection-hardening-design.md).

## Why

- Pat, 2026-12-23: identify the butterfly and the flower together; "they have context and form a relationship in the
  sighting." Today one photo names one organism.
- Pat, 2026-12-15: words first, tapping on the photo later. This is later.
- Typed words go to the model, so they can carry instructions. A tap is two numbers.

## Goals

- A naturalist taps up to three organisms in one photo and gets one private sighting naming them all.
- The app suggests how they relate, and the naturalist decides.
- No free text from the form reaches the model.

## Not goals

- Asking the naturalist whether it is an insect, spider or plant. The app works that out (settled 2026-12-15), so a
  child who thinks a spider is an insect is not stopped.
- Finding every organism in a meadow. Only what is marked is identified.
- Drawing boxes or outlines.
- Changing how a photo reaches a public page: sharing and curator review stay as they are.

## Approaches

| | Good | Bad |
|---|---|---|
| **A. Numbered rings drawn on a temporary copy, one call for all marks** (chosen) | The model sees the organisms together, so it can suggest the relationship; photo and prompt are paid for once | Depends on how well the model follows a ring: tested first |
| B. Send the coordinates as numbers | No drawing | Models place points poorly |
| C. Crop around each mark, one call each | Clear subject | A call per organism, and the context between them is lost |

## What the naturalist sees

```
  [ photo                     ]     Tap what you want identified (up to 3).
  [      (1) butterfly        ]     1  marked   [remove]
  [            (2) flower     ]     2  marked   [remove]
  [                           ]     No marks? We'll identify the main subject.
```

- Tapping places a numbered ring; tapping a ring removes it. Each mark can also be moved with the arrow keys.
- "What should we identify?" and "Where" are removed from `/identify` and from the sighting form. The map area stays.
- Count and life stage stay on the sighting form's row while there is at most one mark. With more, they are set by
  editing the sighting.
- Correcting one participant of a sighting takes at most one mark.

## What happens

1. The marks are saved with the waiting request, as positions in the upright photo. The stored photo is never drawn on.
2. The worker calls `identify` with the photo and its marks. The identification pipeline draws the rings on a copy in
   memory and sends that, with a fixed instruction.
3. The model answers once per mark, and may name relationships between marks, chosen from a list the caller supplies.
4. Each answer is placed by EOL and handed to its own domain, as one is today.
5. The journal records **one sighting**: every kept organism takes part, and the photo is tagged with each.

**Cost.** One identification per photo, whatever the number of marks. New species still cause their own description
calls; three marks is the limit on that.

**An address** the model still sees stops the whole photo, as today.

**Some marks fail.** What was identified is recorded. The sighting page says "We couldn't identify mark 2", with the
reason, until dismissed. If no mark is kept, nothing is recorded and the request page says why for each.

**Two marks, one organism.** It takes part once.

## The suggested relationship

The journal's own list is used (`InteractionKind`: "collecting nectar from", "resting on", "laying eggs in" and so on).
The identification domain knows nothing of ecology, so the journal passes the list in as codes and labels, and the reply
is checked against it: an unknown code, an unknown mark or a mark related to itself is dropped and counted.

A single photo cannot always tell resting from feeding, so a suggestion is **not** recorded as something the naturalist
saw. The sighting page asks: "Was the painted lady collecting nectar from the geranium?" with *Yes*, a list to choose
something else, and *No*. Only then does it become an interaction. Until then no pattern, graph or count includes it.

Suggestions and unidentified marks are kept in a record of their own, one per sighting (`IdentificationReview`), so no
reader of sightings can mistake a guess for an observation.

## What protects against injection

- The form sends numbers only: marks, area and date. Notes are the naturalist's own and are not sent to the model.
- Codes, not words, come back for relationships.
- Unchanged: names only from the photo call reach public pages, descriptions come from EOL's material, links must be on
  the administrator's list.
- Left: writing in the photo the detector misses, and a photo made to get a wrong name.

## Test the rings first

Before any text box is removed, the ring is tried on at least 20 of Pat's photos holding two or more organisms, small
insects included. **Pass mark (proposed):** the answer is about the ringed organism in at least 90% of marks, and no
less accurate than today's typed words on the same photos. If it fails, the text boxes stay and Pat sees the numbers.
This makes real, paid model calls, so it needs Pat's go-ahead.

## Order against other work

[The commands own the identification process](2026-12-19-identification-process-design.md) (tracker row 31) and
[settling a doubtful identification](2026-12-23-also-considered-design.md) (row 33, a draft) change the same command,
worker and sighting page. Whichever is built second is re-planned against the first. Row 33's runners-up would become
per organism.

## For Pat to rule

1. One identification charged per photo, whatever the number of marks?
2. Three marks at most?
3. The suggested relationship waits for the naturalist's yes. Right?
4. Go-ahead for the paid ring test, when the time comes.
