# Cover writing in photos before they are kept

**Status:** draft for Pat's review, written 2026-12-23. Nothing is built. Build this before
[marks on a photo](2026-12-23-photo-marks-design.md).

## Why

A photo can show a house number, a street name or a number plate. Today the vision model flags one
(`revealsAddress`) and the photo is deleted, but:

- the photo has already gone to an outside company by then;
- photos added straight to a sighting or a zone never reach the model, so nobody checks them;
- the naturalist loses the photo.

Pat, 2026-12-15: blurring is a later slice, done by a local text detector, with the model's flag as the backstop,
covering the uploads that never reach the model. This is that slice.

It also narrows prompt injection. Writing in a photo is the one way left to put words in front of the model, and
writing that is covered cannot be read.

## Goals

- Legible writing in an uploaded photo is covered before the photo is stored, shown or sent to a model.
- Every upload path is covered by one piece of code, so a new path cannot forget it.
- It runs on our own server. No photo leaves for this check, and nothing is downloaded while the app runs.

## Not goals

- Faces, people, or recognising a house by its looks.
- Telling an address from other writing. All writing the detector finds is covered, plant labels included.
- Photos already stored, and the catalogue's own seed photos.
- A promise that no address ever gets through. A detector misses some.

## Approaches

| | Good | Bad |
|---|---|---|
| **A. A local detector inside the image store** (chosen) | One place; every upload; no vendor call | A native library in the image; some CPU per upload |
| B. Ask the vision model where the writing is | No new library | The photo has already left; its boxes are approximate; most uploads never reach it |
| C. Detect in the browser | Nothing leaves the device | Easily skipped, so the server must check anyway |

## Design

**Where.** `ImageStore.store` is the one door every upload uses: the journal's photos and waiting identifications,
zone photos (through the photos domain) and the identification staging copy. The identification worker reads its photo
back from the store, so the model gets the covered copy without any change to the worker.

**Steps in `FilesystemImageStore.store`**, inside its existing bulkhead and timeout:

1. Strip the metadata and check the photo, as now.
2. Decode it upright at no more than 1024 px, the size that is kept. Writing that cannot be read at that size cannot be
   read in the kept photo either.
3. Ask the detector for regions.
4. None: carry on exactly as today, so a small photo is still kept byte for byte.
5. Some: paint each region, grown by a margin, solid black, then encode the photo as an upright JPEG and make the tile
   from the painted copy. The unpainted photo is written nowhere.

**Solid, not blurred.** Blurred digits can sometimes be recovered.

**The port** is `PhotoTextDetector` in `kernels/observation`; the native library lives in one adapter,
`adapters/photo-text-detection`, as resilience and mail do. The model file is packaged in that jar.

**When the detector fails, the photo is refused**, not stored uncovered: the naturalist sees the existing "photo store
is busy, try again" message, and the failure is counted at ERROR. *(My call: the promise on the form is worth more than
an upload during a fault.)*

**The model's flag stays** as the backstop, unchanged.

**What people are told.** Every upload form carries: "Writing in a photo, such as a house number or number plate, is
covered before we keep it." There is no undo, because the uncovered photo is not kept.

**Observability.** `photoTextFree` is counted at INFO when something was covered. No text is read or logged, and the
regions are not stored.

## Which library

Two candidates, compared on Pat's photos before any product code:

- **OpenCV** with a text-detection model (the PP-OCRv3 detector from OpenCV's model zoo, Apache 2.0). Expected winner:
  it is made to find text in scenes, and we need where the text is, not what it says.
- **Tesseract**: made for reading documents.

Not yet confirmed: that the packaged Java build of OpenCV has natives for both Linux x86-64 (the server) and arm64
(Docker on this Mac), its licence, and that its version loads that model. If it fails any of these, ONNX Runtime
running the same model is the fallback to test.

**Pass mark (proposed):** covers at least 95% of the addresses and plates a person can read at 1024 px; wrongly covers
part of the organism in at most 5% of ordinary photos; adds at most one second per upload. If no candidate passes, stop
and bring the numbers to Pat.

The photos used stay in the git-ignored `temp/`. They show real addresses and are never committed.

## For Pat to rule

1. Plant labels and garden signs are covered too. Acceptable? (The design assumes yes.)
2. Refuse uploads while the detector is failing? (The design assumes yes.)
3. Is the pass mark right?
