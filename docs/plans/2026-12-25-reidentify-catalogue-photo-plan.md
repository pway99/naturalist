# Re-identify a Catalogue Photo Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** From a rank page, an admin or the naturalist who added a catalogue photo moves it to the organism it really
shows, creating that rank from its EOL page when the catalogue lacks it.

**Architecture:** `identification-api` gains `RankPhotoCommand` (the process), `RankPhotoQuery` (who may move what) and
`RankPhotoKeeper` (a port each organism core implements beside its `IdentificationReceiver`). `identification-core` runs the
steps and shares one EOL-page cataloguer with `IdentificationCommand.catalogue`. `identification-console` hosts the one page;
the three organism consoles only link to it.

**Tech Stack:** Java 25 records, Spring MVC + JTE, JUnit 5, the repo's `Observer`, `TestContext` graphs, OpenRewrite.

**Spec:** [2026-12-25-reidentify-catalogue-photo-design.md](2026-12-25-reidentify-catalogue-photo-design.md)

## Global Constraints

- Work on `feature/reidentify-catalogue-photo`, cut from `main`. In a worktree pass
  `-Dmaven.repo.local=<worktree>/temp/m2` to every install.
- **Commit steps mean stage and stop.** Commit only when Pat says so.
- Only a photo with no owner (`Photo.owner() == null`) may move. A journal photo never does.
- Who may move it: an admin, or the naturalist its observation names (`observedBy`). A photo with no observation: admin only.
- Creating a rank here needs no VISION and never calls `IdentificationBudget`. `IdentificationCommand.catalogue` keeps both.
- Keep on the target before removing from the old rank. The same `PhotoId` and `dateAdded` throughout.
- Grid area and model identification are never carried. Place and notes are carried only as submitted.
- Refusals and argument checks go through the `Observer`, counted where thrown; repositories stay unchanged and simple.
- No `var`, no star imports, typed ids only, no `*Service` names, no select in a loop.
- A `mvn` run and a Kaname engine call never overlap.

## Review Focus

1. A photo moved from a stale page (someone moved it a minute ago): already on the target is success, anywhere else is "not
   found", and no rank is created. (Task 3)
2. A naturalist edits the address to someone else's photo: the same "not found" as a missing photo. (Tasks 3, 4)
3. An organism page listing photos of the ranks under it: the link names the photo's own rank, not the page's. (Task 5)
4. The admin login has no naturalist and no `VERIFIED`: search, page and submit all work for it. (Task 4)
5. A target organism that already shows the same photo: one image there afterwards, not two. (Task 2)

## File Structure

| File | Responsibility |
|---|---|
| `identification-api/.../RankPhoto.java`, `RankPhotoMover.java`, `RankPhotoTarget.java`, `SightedAs.java`, `RankPhotoRefused.java` | the vocabulary |
| `identification-api/.../RankPhotoCommand.java`, `RankPhotoQuery.java`, `RankPhotoKeeper.java` | the ports |
| `identification-core/.../PageCataloguer.java` | EOL page → rank: find, then create and cite. Extracted from `IdentificationCommandImpl` |
| `identification-core/.../RankPhotoCommandImpl.java`, `RankPhotoQueryImpl.java`, `RankPhotoPermission.java` | the steps; the read; the one rule for who may move what |
| `<organism>-core/.../<Organism>RankPhotoKeeper.java` | find, keep, remove in one domain |
| `identification-console/.../RankPhotoController.java`, `jte/identification/movePhoto.jte` | the page |
| `management-console/.../jte/components/wrongOrganism.jte` | the link under a photo |

`...` is `src/main/java/com/naturalist/identification` (console: `.../identification/console`).

---

### Task 1: The vocabulary, the ports and one shared page cataloguer

**Files:**
- Create: the eight `identification-api` files above; `identification-core/.../PageCataloguer.java`
- Modify: `IdentificationCommandImpl.java` (`catalogue` and its helpers `pagePlacement`, `isIdentifiableRank`, `create`,
  `observed`, `linkCitations`, `linkCitation`, `attribute` move out), `PagePlacement.java`
- Test: `identification-api/src/test/.../RankPhotoTypesTest.java`, existing `IdentificationCommandImplTest.java`

**Interfaces:**
- Produces:

```java
record RankPhoto(EntityRef subject, PhotoId photo, Instant dateAdded, @Nullable Sighted sighted) implements ReadModel {
    record Sighted(NaturalistName observedBy, Instant observedOn, @Nullable String location, @Nullable String notes)
            implements ValueObject {}
}
record RankPhotoMover(Boolean admin, @Nullable NaturalistName naturalist) implements ValueObject  // "adminOrNaturalist"
sealed interface RankPhotoTarget extends ValueObject {
    record Organism(EntityRef ref) implements RankPhotoTarget {}
    record Page(CorrectionLinks links) implements RankPhotoTarget {}
}
record SightedAs(Instant observedOn, @Nullable String location, @Nullable String notes) implements ValueObject
final class RankPhotoRefused extends RuntimeException { enum Reason { NOT_FOUND, SAME_RANK, NOT_CATALOGUED } Reason reason(); }

interface RankPhotoCommand {
    EntityRef reidentify(RankPhotoMover mover, EntityRef from, PhotoId photo, RankPhotoTarget to, @Nullable SightedAs as);
}
interface RankPhotoQuery {
    Optional<RankPhoto> find(RankPhotoMover mover, EntityRef subject, PhotoId photo);   // empty unless mover may move it
    Set<PhotoId> movable(RankPhotoMover mover, Map<PhotoId, Optional<NaturalistName>> addedBy);   // one PhotoQuery.byIds
}
interface RankPhotoKeeper {
    DomainId domain();
    boolean holds(EntityRef rank);
    Optional<RankPhoto> find(EntityRef subject, PhotoId photo);
    void keep(RankPhoto photo);
    void remove(EntityRef subject, PhotoId photo);
}

/** Package-private in identification-core; both commands build one from their own eol, receivers and libraryCommand. */
final class PageCataloguer {
    record Landing(EolPlacement placement, IdentificationReceiver<?> receiver, @Nullable EntityRef held) {}
    Landing find(MethodObserver counted, CorrectionLinks links);      // writes nothing; throws IdentificationRefused
    EntityRef land(Landing landing, CorrectionLinks links, @Nullable NaturalistName naturalist, Runnable beforeModelCall);
}
```

- `PagePlacement.naturalist` becomes `@Nullable` (`entityNameOrNull`): an admin is not a naturalist, and no receiver reads it.
- `SightedAs` limits: notes `OrganismObservation.MAX_NOTES_LENGTH`; location `IdentificationCommand.MAX_LOCATION_LENGTH`.
  The record reads no clock: a day to come is refused by the command (Task 3).

- [ ] **Step 1: Write the failing tests** in `RankPhotoTypesTest`: `mover_neitherAdminNorNaturalist_isInvalid`,
  `sightedAs_withoutADay_isInvalid`, `sightedAs_notesOver2000_isInvalid`, `sightedAs_noPlaceNoNotes_isValid`,
  `pagePlacement_withoutNaturalist_isValid`; each asserts `isValid()`.
- [ ] **Step 2: Run** `mvn -pl domains/identification/identification-api -am test -Dtest=RankPhotoTypesTest -Dsurefire.failIfNoSpecifiedTests=false`. Expected: does not compile.
- [ ] **Step 3: Create the types and ports.**
- [ ] **Step 4: Run it again.** Expected: PASS.
- [ ] **Step 5: Extract `PageCataloguer`.** Behaviour unchanged: `catalogue` calls `find`, refuses `NEEDS_VISION` when `held`
  is null and the naturalist is not entitled, then `land` with its budget reservation as `beforeModelCall`. `counted` keeps
  the refusals under `IdentificationCommandImpl.catalogue.*`.
- [ ] **Step 6: Run** `mvn -pl domains/identification/identification-core -am test`. Expected: PASS. An assertion may change
  only where it names the count of a helper that moved class.
- [ ] **Step 7: Stage.**

---

### Task 2: Each organism domain keeps and removes a photo

**Files:**
- Create: `PlantRankPhotoKeeper.java`, `InsectRankPhotoKeeper.java`, `ArachnidRankPhotoKeeper.java`, each a package-private
  `@DomainService` in its `-core`
- Test: `PlantRankPhotoKeeperTest.java`, `InsectRankPhotoKeeperTest.java`, `ArachnidRankPhotoKeeperTest.java`

**Interfaces:**
- Consumes: `RankPhotoKeeper`, `RankPhoto` (Task 1); the domain's `*SharePhotoTransaction`, `*Query`, `*EntityCommands` and
  repositories.
- Produces: three `RankPhotoKeeper` beans.

`keep` with a `sighted` builds an `ObservedPhoto` and runs the existing share transaction. With none it inserts the image alone,
through `*EntityCommands.images()`. `remove` deletes the image, then its observation only when no other image of the rank is
under it. `WithdrawnPhoto` requires a naturalist and an observation, so `remove` needs its own small transaction:
`*RemoveRankPhotoTransaction` over a new kernel aggregate `RemovedPhoto(images, observations)` in `kernels/observation`, invariant
`observationsUnderImages`. A subject from another domain is refused, counted as `plantDomain`, `insectDomain` or `arachnidDomain`.

- [ ] **Step 1: Write the failing tests**, the same names in all three classes. Plants, on the seeded pipevine pair:

```java
@Test
void remove_keepsAnObservationAnotherPhotoIsUnder() {
    keeper.remove(PIPEVINE, WIDE_5905_PHOTO);

    assertThat(keeper.find(PIPEVINE, WIDE_5905_PHOTO)).isEmpty();
    assertThat(keeper.find(PIPEVINE, WIDE_C072_PHOTO)).get()
            .extracting(photo -> photo.sighted().notes())
            .isEqualTo("pipevine in flower on the east trellis — two photos");
}
```

  - `remove_takesAnObservationNothingElseIsUnder`: observation gone.
  - `remove_photoWithoutObservation`: image gone, observation count unchanged.
  - `remove_twice_isQuiet`: no throw; counted at INFO as `photoOnRank`.
  - `keep_withSighted_makesItsOwnObservation`: new observation id; `observedBy`, `observedOn`, `location` and `notes` as given;
    `area` and `identification` null; `dateAdded` as given.
  - `keep_withoutSighted_makesNoObservation`: image `observationId` null.
  - `keep_photoAlreadyThere_isLeftAsItIs`: one image of the photo, its first observation unchanged.
  - `keep_rankNotCatalogued_isRefused`: `InvariantViolationException`, count `subjectCatalogued`, nothing written.
  - `find_andHolds_answerEmptyAndFalse_forARankNotCatalogued`.
- [ ] **Step 2: Run** `mvn -pl domains/plants/plants-core,domains/insects/insects-core,domains/arachnids/arachnids-core -am test -Dtest='*RankPhotoKeeperTest' -Dsurefire.failIfNoSpecifiedTests=false`. Expected: does not compile.
- [ ] **Step 3: Implement** `RemovedPhoto`, plants, then insects and arachnids the same way.
- [ ] **Step 4: Run it again.** Expected: PASS, with no `RepeatedSelectException`.
- [ ] **Step 5: Stage.**

---

### Task 3: The command and the query

**Files:**
- Create: `RankPhotoCommandImpl.java`, `RankPhotoQueryImpl.java`, `RankPhotoPermission.java` in `identification-core`;
  `RankPhotoKeeperMock.java` in its tests (in memory, one per domain, can fail on `remove`)
- Modify: `identification-core/pom.xml` (+ `photos-api`; test scope + `photos-test-context`, `photos-repository-test`),
  `IdentificationTestContextInternal.java` (provide both, with `keepers(List<RankPhotoKeeper>)`), root `CLAUDE.md` DAG
- Test: `RankPhotoCommandImplTest.java`, `RankPhotoQueryImplTest.java`; `apps/management-console/.../IdentificationWiringTest.java`

**Interfaces:**
- Consumes: Tasks 1 and 2; `PhotoQuery.byId`, `PhotoQuery.byIds`.
- Produces: `RankPhotoCommand` and `RankPhotoQuery` beans; `RankPhotoPermission.allows(RankPhotoMover, Photo, @Nullable NaturalistName addedBy)`.

The order inside `reidentify`, which the tests pin:

1. Resolve the target without writing: an `Organism` must be held by its keeper, else `NOT_CATALOGUED`; a `Page` goes through
   `PageCataloguer.find`. A held target equal to `from` is `SAME_RANK`.
2. Find the photo on `from`, else on the held target (then return the target, done), else `NOT_FOUND`.
3. `RankPhotoPermission`, on whichever was found; refused is `NOT_FOUND`, counted as `cataloguePhoto` or `mayMove`.
4. For a `Page`, `PageCataloguer.land(landing, links, mover.naturalist(), () -> {})`.
5. `keep` on the target's keeper, then `remove` on the old one.

`as` is required exactly when the photo has a `sighted` (`sightedAsGiven`), and its `observedOn` may not be after now
(`observedByNow`); both are checked before step 4. The kept `Sighted` takes `observedBy` from the photo
and the rest from `as`.

- [ ] **Step 1: Write the failing tests** in `RankPhotoCommandImplTest`:
  - `admin_movesToACataloguedOrganism`, `admin_movesAcrossDomains`: gone from the old rank, on the new one, new sighted values.
  - `naturalistWhoAddedIt_movesIt`.
  - `anotherNaturalist_isNotFound`, `naturalist_photoWithoutObservation_isNotFound`, `ownedPhoto_isNotFound_evenForAnAdmin`:
    `Reason.NOT_FOUND`, nothing kept or removed.
  - `missingRank_isCreated_withoutVisionOrBudget`: for an admin and for the naturalist; the receiver committed once and no usage
    event was written.
  - `refusedMove_createsNoRankAndCitesNothing`: photo on neither rank, uncatalogued page; the receiver was never prepared.
  - `sameRank_isRefused_andCitesNothing`, `organismNotCatalogued_isRefused`.
  - `removeFails_photoIsOnBoth_andTheSameMoveFinishesIt`: first call throws; the second leaves it only on the target, one image.
  - `alreadyMoved_isDone`: returns the target; no keep, no remove.
  - `photoWithSighted_needsSightedAs`: `InvariantViolationException`, count `sightedAsGiven`.
  - `seenOnADayToCome_isRefused`: count `observedByNow`; no rank created.

  In `RankPhotoQueryImplTest`: `movable_admin_everyCataloguePhoto`, `movable_naturalist_onlyTheirOwn`,
  `movable_leavesOutOwnedPhotos`, `movable_readsPhotosOnce`, `find_isEmptyForAnotherNaturalist`.
  In `IdentificationWiringTest`: `everyReceiverHasAKeeper` (the two bean lists cover the same domains).
- [ ] **Step 2: Run** `mvn -pl domains/identification/identification-core -am test -Dtest='RankPhoto*Test' -Dsurefire.failIfNoSpecifiedTests=false`. Expected: does not compile.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run it again**, then `mvn install -DskipTests` and
  `mvn -pl apps/management-console test -Dtest=IdentificationWiringTest`. Expected: PASS.
- [ ] **Step 5: Stage.**

---

### Task 4: The page

**Files:**
- Create: `RankPhotoController.java`, `jte/identification/movePhoto.jte`, `static/js/organism-search.js` (beside `photo-view.js`)
- Modify: `identification-console/pom.xml` (+ `catalog`); `SecurityConfiguration.java`; `ObservedAccessDeniedHandler.java`;
  `naturalist.css`; root `CLAUDE.md` DAG
- Test: `RankPhotoControllerWebMvcTest.java`, `AccessDeniedObservabilityWebMvcTest.java`

**Interfaces:**
- Consumes: `RankPhotoCommand`, `RankPhotoQuery`, `CorrectionLinks.brokenRules/parse`; `ParticipantQuery.search` and
  `ParticipantRefCodec` (ecology-api); `EntityRefLinker`; request attributes `naturalistAdmin` and
  `naturalist.currentNaturalistName`.
- Produces: `GET` and `POST /rank-photos/{photo}/move?domain=plants&rank=SPECIES&name=aristolochia-californica`;
  `GET /rank-photos/organisms?q=`; flash attribute `photoNotice`.

- POST fields: `to` (`domain|rank|name`), `links`, `seenOn` (`yyyy-MM-dd`), `where`, `notes`.
- `/rank-photos/organisms` answers the JSON shape of `/journal/participants`, but accepts an admin: that endpoint refuses one
  for having no naturalist. `organism-search.js` wires one search box to it; `pickerScript.jte` is left alone.
- An unchanged `seenOn` keeps the original instant; a changed one is the start of that day in `JournalSettings.GARDEN`.
- A refusal re-renders the form with what was typed (status 200); `NOT_FOUND` answers 404.
- Security: `POST /rank-photos/**` needs `VERIFIED` **or** `ROLE_ADMIN`, since the admin login has no `VERIFIED`. The
  denied-handler counts it as `emailVerified`. `GET` falls under `anyRequest().authenticated()`.

Exact copy:

| When | Text |
|---|---|
| heading, button | `Move this photo`, `Move photo` |
| beside Where and Notes | `was: <old text>`; under them `The old place and notes are not kept.` |
| neither or both targets | `Choose an organism or give its EOL page, not both.` |
| `SAME_RANK` | `The photo is already on that page.` |
| `NOT_CATALOGUED` | `That organism is not in the catalogue. Give its EOL page instead.` |
| `UNKNOWN_PAGE` | `EOL has no such page.` |
| `RANK_NOT_IDENTIFIABLE` | `That EOL page must be an order, family, genus or species.` |
| `NO_RECEIVER` | `That EOL page is not an insect, arachnid or plant.` |
| links malformed | `Give exactly one EOL page, and at most ten links in all.` |
| date missing, unreadable or in the future | `Give the day it was seen, not a day to come.` |
| receiver or model failed | `The photo was not moved. Try again.` |
| after the move | `Photo moved from Aristolochia californica.` |

- [ ] **Step 1: Write the failing tests:** `form_showsOldPlaceAndNotesBesideEmptyFields`, `form_photoWithoutObservation_hasNoSightingFields`,
  `form_anotherNaturalist_is404`, `move_toOrganism_landsOnItsPageWithNotice`, `move_toEolPage`, `move_unchangedDay_keepsTheInstant`,
  `move_bothTargets_keepsWhatWasTyped`, one parameterized test over the refusal copy above, `organisms_answersAnAdmin`,
  `organisms_anonymous_is401`. In `AccessDeniedObservabilityWebMvcTest`: `movePhoto_adminAllowed`,
  `movePhoto_unverified_is403_countedAsEmailVerified`.
- [ ] **Step 2: Run** `mvn -pl domains/identification/identification-console -am test -Dtest=RankPhotoControllerWebMvcTest -Dsurefire.failIfNoSpecifiedTests=false`. Expected: does not compile.
- [ ] **Step 3: Implement.** Declare `display` and `margin` on new lists, links and form markup (Pico's defaults leak).
- [ ] **Step 4: Run it again**, then `mvn install -DskipTests` and
  `mvn -pl apps/management-console test -Dtest=AccessDeniedObservabilityWebMvcTest`. Expected: PASS.
- [ ] **Step 5: Stage.**

---

### Task 5: "Wrong organism?" on every rank page

**Files:**
- Create: `apps/management-console/src/main/jte/components/wrongOrganism.jte` (`Boolean movable`, `String photo`, `String domain`,
  `String rank`, `String name`)
- Modify: `plants/gallery.jte`, `arachnids/gallery.jte`, `insects/observationGallery.jte`; the four rank `detail` templates in each
  domain (pass `movable` and `photoNotice`); `PlantsController.java`, `ArachnidsController.java`, `InsectsController.java`; the
  three console poms (+ `identification-api`); root `CLAUDE.md` DAG
- Test: `PlantsImagesWebMvcTest.java`, `ArachnidsImagesWebMvcTest.java`; create `InsectsImagesWebMvcTest.java`

**Interfaces:**
- Consumes: `RankPhotoQuery.movable`; the address and `photoNotice` from Task 4.
- Produces: model attribute `movable` (`Set<PhotoId>`), empty for a visitor without any read.

`rank` and `name` come from the image's own `parentName()`. Observers are read in one `observations().findByNameSet`. If
`movable` fails, the page still shows, without links, counted at WARN.

- [ ] **Step 1: Write the failing tests** in each domain: `admin_seesWrongOrganismUnderACataloguePhoto` (exact href for the
  seeded photo), `naturalistWhoAddedIt_seesIt`, `anotherNaturalist_doesNot`, `visitor_doesNot`, `journalPhoto_neverHasIt`,
  `photoOfALowerRank_linksWithItsOwnRank` (insects), `movableFails_pageStillShows`, `photoNotice_isShown`.
- [ ] **Step 2: Run** `mvn -pl domains/plants/plants-console,domains/insects/insects-console,domains/arachnids/arachnids-console -am test -Dtest='*Images*WebMvcTest' -Dsurefire.failIfNoSpecifiedTests=false`. Expected: FAIL, no link.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run it again.** Expected: PASS.
- [ ] **Step 5: Stage.**

---

### Task 6: Gates, then the magnolia

- [ ] **Step 1:** `mvn install -DskipTests`, then `mvn verify` from the root (`kernels/observation` changed). Expected: BUILD SUCCESS,
  `PackagedJarIT` and `RestApiBoundaryComplianceTest` included.
- [ ] **Step 2:** `mvn rewrite:run`, without `-q`. Review `git diff`, fix every marker by hand, and run it again only if you did.
- [ ] **Step 3:** the credential grep from `CLAUDE.md`. Expected: no output.
- [ ] **Step 4:** the observability review is on hold (Pat). Ask before dispatching it.
- [ ] **Step 5: Pat's move, on the local app.** It changes real data and makes a model call, so Pat does it: open
  `/plants/aristolochia-californica`, "Wrong organism?" under the tree, EOL page `39963034`, its own place, notes "Rose Marie".
  Expected: the tree is on `/plants/genera/magnolia` with the notice, its EOL page is cited, the pipevine photo and its note are
  unchanged, and `/admin/usage` shows no unit charged to a naturalist.

---

### Task 7: The seed files

Starts once Pat has done Task 6 Step 5 and read the three new descriptions.

**Files:**
- Modify: in `plants-repository-test/src/main/resources/plants/`: the order, family, genus, `field-observations.json` and
  `plant-images.json` files; `TestPlantsIdentifiers.java` (`Wide5905` moves to a new `PlantGenus.Magnolia.Images`); every test
  that counts the pipevine's two photos

- [ ] **Step 1: Write the failing test** `magnolia_hasItsOwnObservation` in `PlantImageTestEntitySourceTest`: image
  `026bb000-0000-7000-8000-000000000001` is on genus `magnolia`, under a different observation from
  `026bb000-0000-7000-8000-000000000002`, which is still on `aristolochia-californica`.
- [ ] **Step 2: Run it.** Expected: FAIL.
- [ ] **Step 3: Copy** Magnoliales, Magnoliaceae, *Magnolia* and the new observation from the local database as the move wrote
  them (UTF-8 kept as is). The pipevine's note becomes `pipevine in flower on the east trellis`.
- [ ] **Step 4: Run** `mvn verify -pl domains/plants,domains/identifiers-test,apps/test-db-seeder -amd`. Expected: BUILD SUCCESS. The
  standing test database is reseeded by `apps/test-db-seeder`.
- [ ] **Step 5: Stage.**
