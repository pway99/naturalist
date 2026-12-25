# Cover Writing in Photos Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Legible writing in an uploaded photo is painted over before the photo is stored, shown or sent to a model.

**Architecture:** `FilesystemImageStore.store` asks a new kernel port, `PhotoTextDetector`, for text regions in the upright kept-size photo and paints them before writing. One adapter, `adapters/photo-text-detection`, holds the native library and its packaged model. Task 1 chooses the library and is a gate.

**Tech Stack:** Java 25, ImageIO, the detector Task 1 picks (OpenCV expected), Maven, Docker.

**Spec:** `docs/plans/2026-12-23-photo-text-masking-design.md`. **Do not start until Pat has approved it.**

## Global Constraints

- Detection runs on the upright photo at `PhotoScaler.PHOTO_EDGE` (1024 px).
- Regions are painted solid black, never blurred. The uncovered photo is written nowhere, temporary files included.
- A detector failure refuses the store. It never stores an uncovered photo.
- A photo with no regions is stored exactly as today, byte for byte when already within 1024 px.
- Nothing is downloaded at run time (ADR-029); the model file ships in the jar with its licence beside it.
- Test photos with real addresses stay in the git-ignored `temp/photo-text/` and are never committed.
- Library versions live only in the root `pom.xml`. No `var`, no star imports. Never edit files outside a task with `git checkout` or `git restore`.
- Form copy, exact: `Writing in a photo, such as a house number or number plate, is covered before we keep it.`

## Review Focus

- Photo with an Exif orientation tag: the box covers the writing after rotation, and the stored copy stands upright (Task 3).
- Small PNG or WebP with writing: stored as a JPEG with a `.jpg` name, not JPEG bytes under `.png` (Task 3).
- Region touching or passing the photo's edge once grown: clipped, no exception (Task 2).
- Two uploads at once: a native detector that is not thread-safe gives neither photo the other's boxes (Task 4).
- Detector fails or times out: no file is left behind and the person sees the busy message (Tasks 3 and 5).

---

### Task 1: Choose the detector (gate, no product code)

**Files:**
- Create: `temp/photo-text/` (harness and photos, never committed)
- Create: `docs/notes/<date>-photo-text-detector-comparison.md`

- [ ] **Step 1:** Ask Pat for 40 or more photos: at least 15 showing an address, street name or plate, at least 25 ordinary organism photos including patterned wings. Do not collect photos from the web.
- [ ] **Step 2:** For OpenCV's Java package, Tesseract's Java binding and ONNX Runtime, record from the artifact itself: latest version, licence, and whether natives for `linux/x86_64`, `linux/arm64` and `macos/arm64` are inside. Drop any that lacks a Linux one.
- [ ] **Step 3:** Write a harness that runs each remaining candidate over the photos at 1024 px and saves a copy with the boxes drawn, plus the time per photo.
- [ ] **Step 4:** Mark each photo by eye against the pass mark: at least 95% of readable addresses and plates covered, organism wrongly covered in at most 5% of ordinary photos, at most 1 s added per photo.
- [ ] **Step 5:** Run the winner inside `eclipse-temurin:25.0.5.1_2-jre-noble`. Expected: it loads and detects. Record any system package it needs.
- [ ] **Step 6:** Write the note with numbers, margin and threshold chosen; describe photos, never show them. **Stop: Pat approves the choice, or the design goes back.**

### Task 2: The port and the painter

**Files:**
- Create: `kernels/observation/src/main/java/com/naturalist/observation/PhotoTextDetector.java`, `TextRegion.java`
- Create: `kernels/image-store-filesystem/src/main/java/com/naturalist/observation/filesystem/TextPainter.java`
- Test: `TextRegionTest`, `TextPainterTest` beside them in `src/test`

**Interfaces:**
- Produces:
  - `public record TextRegion(Integer x, Integer y, Integer width, Integer height) implements ValueObject` (x, y at least 0; width, height at least 1), with `of(...)`
  - `public interface PhotoTextDetector { List<TextRegion> regions(BufferedImage upright); static PhotoTextDetector none(); }`
  - `static BufferedImage TextPainter.cover(BufferedImage upright, List<TextRegion> regions)`: a new image, each region grown by `MARGIN` (Task 1's value) and clipped

- [ ] **Step 1:** Failing tests: `cover_paintsTheRegionSolidBlack` (every pixel in the region is `0xFF000000`, a pixel beyond the margin is unchanged), `cover_regionAtTheEdge_isClipped`, `cover_leavesTheSourceUntouched`, and `TextRegion` refusing negative and zero values.
- [ ] **Step 2:** `mvn -pl kernels/observation,kernels/image-store-filesystem -am test`. Expected: the new tests fail to compile.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Rerun. Expected: PASS.
- [ ] **Step 5:** Commit when Pat has authorised commits for this build.

### Task 3: The store covers writing

**Files:**
- Modify: `FilesystemImageStore.java`, `PhotoScaler.java`, the `ImageStore` Javadoc
- Modify: `kernels/image-store-mock/.../ImageStoreMock.java`
- Modify every caller of the constructor: `git grep -l 'new FilesystemImageStore(' -- '*.java'` (15 files on 2026-12-23)
- Test: `FilesystemImageStoreTest`

**Interfaces:**
- Consumes: `PhotoTextDetector`, `TextPainter.cover`
- Produces: `FilesystemImageStore(Path root, Resilience resilience, PhotoTextDetector textDetector)`. The two-argument constructor is **removed**, so no wiring can leave the detector out unnoticed; tests pass `PhotoTextDetector.none()`. `ImageStoreMock.withText(List<TextRegion>)` makes it cover those regions.

- [ ] **Step 1:** Failing tests, with a stub detector:
  - `store_withWriting_keepsOnlyTheCoveredPhotoAndTile`: both decoded files are black inside the region
  - `store_withWriting_smallPng_isStoredAsJpg`: name ends `.jpg`, content sniffs `image/jpeg`
  - `store_withWriting_orientedPhoto_coversTheUprightRegion`, and the stored copy has no orientation tag
  - `store_withoutWriting_smallPhoto_keepsItsBytes`
  - `store_detectorFails_leavesNoFileAndThrows`: not an `ImageRefusedException`, since it is a fault and not a bad photo
  - `store_detectorGetsTheUprightPhotoWithinTheEdge`: longest edge at most 1024
- [ ] **Step 2:** Run `FilesystemImageStoreTest`. Expected: FAIL.
- [ ] **Step 3:** Implement inside the existing bulkhead and timeout. The file name depends on whether anything was covered, so mint the UUID first and the extension after detection; the `abandoned` clean-up must use the final paths. Count `photoTextFree` with `refused(...).observe(Level.INFO)` when something was covered; notice a detector failure as `textDetect`, `Handling.RETHROWN`.
- [ ] **Step 4:** Confirm `conform` does not call the detector, and say so in its Javadoc.
- [ ] **Step 5:** `mvn verify -pl kernels/image-store-filesystem,kernels/image-store-mock -amd`. Expected: PASS. Commit.

### Task 4: The adapter

**Files:**
- Create: `adapters/photo-text-detection/` (`pom.xml`, `<Library>PhotoTextDetector.java`, model file and its licence under `src/main/resources/photo-text/`)
- Modify: `adapters/pom.xml`, root `pom.xml` (version property, dependency management), root `CLAUDE.md` (layout and DAG: `photo-text-detection → framework, observation, the detector library`)
- Create: `docs/adr/ADR-031-photo-text-detection.md` (context, the comparison note's numbers, decision, consequences), listed in `docs/adr/README.md`
- Test: `<Library>PhotoTextDetectorTest`

**Interfaces:**
- Produces: `public final class <Library>PhotoTextDetector implements PhotoTextDetector`, loading its model once at construction and failing construction if it cannot

- [ ] **Step 1:** Failing tests on images drawn in the test, no photo files: `regions_findsAPaintedHouseNumber` (dark "1482" on a light wall, 40 px high: a region overlaps at least 90% of its bounds), `regions_plainImage_isEmpty`, `regions_twoThreads_eachGetTheirOwn`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement with the threshold from Task 1. Guard the native object if its library does not document thread safety. Free native memory on every path.
- [ ] **Step 4:** Run. Expected: PASS. Commit.

### Task 5: Wire it in and tell people

**Files:**
- Modify: `apps/management-console/pom.xml`, `.../console/images/ImageStoreConfiguration.java`; `apps/test-db-seeder/.../Seeding.java` (passes `PhotoTextDetector.none()`: seed photos are curated)
- Modify: the upload forms: `identification/identify.jte`, `ecology/sightingForm.jte`, and every other template found by `git grep -l 'type="file"' -- '*.jte'`
- Modify: `Dockerfile` (only if Task 1 found a system package), `docs/runbooks/local-stack.md`, `domains/photos/CLAUDE.md`, `domains/identification/CLAUDE.md`
- Test: `PackagedJarIT`, an app-level test, each form's template test

- [ ] **Step 1:** Failing tests: the packaged jar contains the model file and starts with the detector; an uploaded journal photo and a zone photo with a drawn house number are served covered; a waiting identification's photo reaches `VisionServiceMock.requests()` covered; each form contains the exact copy; a detector failure during upload lands on the existing busy message with nothing stored.
- [ ] **Step 2:** Run. Expected: FAIL. Implement. Rerun. Expected: PASS.
- [ ] **Step 3:** Build the image and check it starts on this Mac (arm64) and with `--platform linux/amd64`.
- [ ] **Step 4:** Full gate from the root `CLAUDE.md`: `mvn verify` (kernel change, so the whole reactor), `mvn install -DskipTests && mvn rewrite:run`, the credential and version checks. The observability review runs only if Pat has lifted the hold.
- [ ] **Step 5:** By hand in the running app: upload one of Pat's address photos to a sighting and look at the result. Commit.
