# Zone console, ownership and photos (step 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A signed-in naturalist adds a zone (name, type, dated photos) from a new `/zones` console, owns it, renames it,
shares it with everyone or keeps it private, and records sightings in it at once.

**Architecture:** The zone domain gains an owner and a sharing level on `ZoneInfo`, a write port (`ZoneCommand`) and a
photo gallery (`ZonePhoto`), all in the existing zone modules. A new `domains/zone/zone-console` module serves the pages,
wired into management-console like `garden-console`. Ecology's zone picker and zone check move from "every zone" to
"zones visible to me". One hand-run migration gives existing zones their owner.

**Tech Stack:** Java 25 records, Spring Boot 4 MVC + JTE, MyBatis + Postgres 16, `ImageStore` (`kernels/observation`).

**Spec:** [2026-12-14-zone-ownership-design.md](2026-12-14-zone-ownership-design.md), sections "Ownership, sharing and
photos", "Storage", "Ecology", "Pages" and "Delivery" step 1. Step 0 (zone ids) is on main. Step 2 (`NATURALISTS`
sharing with named naturalists) is **not** in this plan.

## Global Constraints

- House rules in the root and `domains/` `CLAUDE.md`: no `var`, no star imports, Observer not `requireNonNull`, one
  constraint per line, never weaken a test or gate. Insects/ecology are the reference patterns.
- Worktree builds: every Maven call takes `-Dmaven.repo.local=<worktree>/temp/m2`; never install into `~/.m2` from the
  worktree. Never run the Kaname engine while Maven runs. Prefer `kecli apply` for renames and signature changes.
- `ZoneSharing` in this step has exactly `PRIVATE` and `EVERYONE`. A new zone starts `PRIVATE`.
- `visibleTo(n)` is true for the owner, and for anyone when the sharing is `EVERYONE`.
- A zone a naturalist cannot see answers **404**, never 403, on every page and photo URL; ecology refuses it with the
  existing `UnknownZoneException` and the existing message (`JournalForms.UNKNOWN_ZONE_REFUSAL`).
- A name is unique per owner whatever its case ("Meadow" and "meadow" are one name; Pat, 2026-12-15) and is kept as
  typed; two owners may share a name. Postgres holds it as a unique index on `(owner_name, lower(name))`.
- Photos: at most **10** per upload (`MAX_PHOTOS`, as journal), stored in image space **`"zone"`**, stripped of metadata,
  file stored before the row and deleted if the row is refused (as `EcologyPhotoCommandImpl`). `takenOn` defaults to
  today in `America/Los_Angeles`; a date after today is refused at the form.
- Mind the name clash: `com.naturalist.zone.ZoneId` vs `java.time.ZoneId`. Spell the time-zone one fully qualified.
- `/zones/**` POSTs join `ObservedAccessDeniedHandler.MEMBER_WRITES` (verified email); `/zones/**` GETs stay under
  `anyRequest().authenticated()`.
- `then` on `/zones/new` accepts only `sighting` or `stakeout`; anything else is ignored (no open redirect).
- Seed data: `backyard` and `box-1` get owner `patrick-way`, sharing `EVERYONE`. A new fixture zone
  `TestZoneIdentifiers.Zone.DeliaPond` (id `019b1beb-d903-7c4a-9f21-6b0e3d5a7c12`, name "Pond", type `BORDER`, owner
  `delia-durrell`, `PRIVATE`) proves privacy. Adding it changes counts in existing zone tests: update them, do not
  loosen them.
- No migration tool: the migration is `deploy/migrations/2026-12-15-zone-ownership.sql`, one `DO` block that adds
  everything or nothing and refuses when already applied.
- Every task ends green: `mvn -Dmaven.repo.local=... -pl <changed> -amd verify`. A schema change reseeds the standing
  test database (`apps/test-db-seeder`) before rdbms ITs.

## Review Focus

1. **Another naturalist's private zone by URL** — `/zones/{id}`, `/zones/{id}/photos/{p}`, `.../tile` and every POST for
   Delia's pond answer 404 to Patrick (Tasks 5, 6).
2. **A crafted journal post naming a private zone** is refused exactly like an unknown zone (Task 4).
3. **A share taken back** — Patrick's sighting in a zone Delia made private keeps its zone, shows "A zone no longer
   shared with you", and its edit still saves (Task 4).
4. **Renaming to a name the owner already uses** is refused with a form error, not a 500, in mock and rdbms alike
   (Tasks 2, 5).
5. **Adding a zone whose photos all fail** keeps the zone and reports "N of M photos could not be added" (Task 6).

---

### Task 1: A zone has an owner and a sharing level

**Files:**
- Create: `domains/zone/zone-api/src/main/java/com/naturalist/zone/ZoneSharing.java`
- Modify: `ZoneInfo.java`, `ZoneQuery.java` (InfoQuery), `ZoneRepository.java` (InfoRepository) in zone-api;
  `ZoneInfoQueryImpl` (zone-core); `ZoneInfoRepositoryMock`, `ZoneInfoTestEntitySource`, `ZoneInfoRepositoryTest`,
  `zone/zone-info.json` (zone-repository-test); `ZoneInfoDbo`, `ZoneInfoMapper`, `ZoneInfoEntityRepositoryRdbms`,
  `schema/zone.sql` (zone-repository-rdbms); `TestZoneIdentifiers` (identifiers-test); `domains/zone/CLAUDE.md`.
- Test: `ZoneInfoTest` (zone-api, create if absent), `ZoneInfoRepositoryTest`, `ZoneInfoQueryImplTest`.

**Interfaces:**
- Produces: `enum ZoneSharing { PRIVATE, EVERYONE }`;
  `record ZoneInfo(ZoneId id, ZoneName name, ZoneType type, NaturalistName owner, ZoneSharing sharing) implements Entity<ZoneId>`
  with `boolean visibleTo(NaturalistName naturalist)`, `ZoneInfo withName(ZoneName)`, `withType(ZoneType)`,
  `withSharing(ZoneSharing)`; `ZoneQuery.InfoQuery.visibleTo(NaturalistName) → ZoneInfoCollection` (not paged: input-bounded);
  `InfoRepository.getVisibleTo(NaturalistName) → List<ZoneInfo>`.

- [ ] **Step 1: Failing tests.** `ZoneInfoTest`: `visibleTo_owner_isTrue`, `visibleTo_otherNaturalist_privateZone_isFalse`,
  `visibleTo_otherNaturalist_everyone_isTrue`, and `invariants_requireOwnerSharingAndType` (null owner, null sharing,
  null type each a violation; this also settles the open J5 row on `type`). `ZoneInfoRepositoryTest`:
  `getVisibleTo_patrick_returnsBackyardAndBox1_notDeliasPond`, `getVisibleTo_delia_returnsAllThree`,
  `getVisibleTo_rejectsNull` (observer refusal, per the mock-validation rule), and `insert_sameOwnerSameName_isRefused`
  (unique `(owner, name)`), `insert_otherOwnerSameName_isAccepted`.
- [ ] **Step 2: Run** `mvn ... -pl domains/zone/zone-api,domains/zone/zone-repository-test -am test` — expect compile
  failures / FAIL.
- [ ] **Step 3: Implement.** Components appended after `type` (record arity ripples repo-wide: grep every
  `new ZoneInfo(`). Invariants: `entityName(owner)`, `notNull(sharing)`, `notNull(type)`. The mock filters
  `visibleTo`; `ZoneInfoTestEntitySource.uniqueConstraints()` adds `(owner, name)`. Schema: `owner_name VARCHAR(64) NOT NULL`,
  `sharing VARCHAR(16) NOT NULL`, `UNIQUE (owner_name, name)`, plus the tables step 2 will use so no second migration is
  needed: `zone_share (zone_id BIGINT NOT NULL REFERENCES zone_info (id), naturalist_name VARCHAR(64) NOT NULL,
  UNIQUE (zone_id, naturalist_name))`. `selectVisibleTo` is one select: `owner_name = #{n} OR sharing = 'EVERYONE'`
  (step 2 adds the share join), ordered `name, zone_id`. A unique violation on insert or update becomes the kernel's
  unique-constraint exception the mock throws (check `AbstractEntityRepository` for the existing mapping).
- [ ] **Step 4: Reseed** the standing test DB (zone) and run
  `mvn ... -pl domains/zone/zone-api,domains/zone/zone-core,domains/zone/zone-repository-test,domains/zone/zone-repository-rdbms -amd verify` — PASS.
- [ ] **Step 5: Stage** (controller commits on Pat's word).

### Task 2: ZoneCommand adds, renames, retypes and shares

**Files:**
- Create (zone-api): `ZoneCommand.java`, `NotZoneOwnerException.java`, `ZoneNameTakenException.java`.
- Create (zone-core): `ZoneCommandImpl.java`; test `ZoneCommandImplTest.java`.
- Modify: `zone-test-context` `ZoneTestContext` (expose `zoneCommand()`), `domains/zone/CLAUDE.md`.

**Interfaces:**
- Consumes: Task 1 `ZoneInfo`, `ZoneSharing`, `getVisibleTo`.
- Produces:
  ```java
  public interface ZoneCommand {
      ZoneId add(NaturalistName owner, ZoneName name, ZoneType type);
      void rename(NaturalistName owner, ZoneId zone, ZoneName name);
      void changeType(NaturalistName owner, ZoneId zone, ZoneType type);
      void share(NaturalistName owner, ZoneId zone, ZoneSharing sharing);
      PhotoCommand photos();            // Task 3
  }
  ```
  `NotZoneOwnerException` and `ZoneNameTakenException` extend `InvariantViolationException` (as `UnknownZoneException`).
  A zone the caller cannot see, or that does not exist, is `NotZoneOwnerException` too (no probing).

- [ ] **Step 1: Failing tests** in `ZoneCommandImplTest` (built from `ZoneTestContext`):
  `add_startsPrivate_ownedByCaller_andIsVisibleOnlyToThem`, `add_nameTheOwnerUses_isRefused`
  (`ZoneNameTakenException`), `add_nameAnotherOwnerUses_isAccepted`, `rename_byOwner_changesNameKeepsId`,
  `rename_toOwnName_isRefused`, `rename_toItsOwnCurrentName_isANoOp`, `rename_byOtherNaturalist_isRefused`
  (`NotZoneOwnerException`), `changeType_byOwner`, `share_everyone_thenPrivate`, `share_byOther_isRefused`, and
  null-argument refusals counted through the observer.
- [ ] **Step 2: Run** `mvn ... -pl domains/zone/zone-core -am test` — FAIL.
- [ ] **Step 3: Implement** `@DomainService class ZoneCommandImpl implements ZoneCommand` over `InfoRepository`.
  The name check reads `getVisibleTo(owner)` filtered to the owner's zones (one read). `photos()` returns Task 3's
  implementation; until then leave `photos()` off the interface and add it in Task 3.
- [ ] **Step 4: Run** `mvn ... -pl domains/zone/zone-core,domains/zone/zone-test-context -amd verify` — PASS.
- [ ] **Step 5: Stage.**

### Task 3: A zone has a dated photo gallery

**Files:**
- Create: `domains/identifiers/src/main/java/com/naturalist/zone/ZonePhotoId.java`; zone-api `ZonePhoto.java`,
  `ZoneSettings.java` (`IMAGE_SPACE = "zone"`); zone-core `ZonePhotoCommandImpl.java`, `ZonePhotoQueryImpl.java`;
  zone-repository-test `ZonePhotoRepositoryMock`, `ZonePhotoTestEntitySource` + `zone/zone-photos.json` (empty `[]`),
  `ZonePhotoRepositoryTest`, `ZonePhotoRepositoryMockTest`; zone-repository-rdbms `ZonePhotoDbo`, `ZonePhotoMapper`,
  `ZonePhotoEntityRepositoryRdbms`, `ZonePhotoEntityRepositoryRdbmsIT`.
- Modify: `ZoneQuery` (`photos()`), `ZoneRepository` (`PhotoRepository`), `ZoneEntityCollections`
  (`ZonePhotoCollection`), `ZoneCommand` (`photos()`), `schema/zone.sql`, zone-core pom (+ `observation`), root
  `CLAUDE.md` rule 1 (`observation` users gain zone), `ZoneTestContext` (takes an `ImageStore`, as
  `EcologyTestContext.create(db, imageStore, …)` does).

**Interfaces:**
- Produces: `record ZonePhoto(ZonePhotoId id, ZoneId zone, LocalDate takenOn, Instant dateAdded, FileName resourceName) implements Entity<ZonePhotoId>`;
  `ZoneQuery.PhotoQuery extends EntityQuery<ZonePhotoId, ZonePhoto, ZonePhotoCollection> { ZonePhotoCollection forZone(ZoneId zone); }`
  (newest `takenOn` first, then newest `dateAdded`; input-bounded by one zone);
  `ZoneCommand.PhotoCommand { List<ZonePhotoId> addAll(NaturalistName owner, ZoneId zone, LocalDate takenOn, List<ImageUpload> uploads); void remove(NaturalistName owner, ZoneId zone, ZonePhotoId photo); }`
  — `addAll` returns the ids stored; a refused or busy upload is skipped and counted, never thrown (as
  `EcologyPhotoCommandImpl.addAll`).

- [ ] **Step 1: Failing tests.** Repository contract: `getByZone_newestTakenOnFirst`, `delete_removesThePhoto`,
  `insert_unknownZone_isRefused` (FK parity), null rejections. `ZonePhotoCommandImplTest` with an in-memory
  `ImageStore` fake (reuse the one ecology tests use): `addAll_byOwner_storesEachAndReturnsIds`,
  `addAll_byOther_isRefused_andStoresNoFile`, `addAll_refusedUpload_isSkipped_othersStored`,
  `remove_deletesRowThenFile`, `remove_byOther_isRefused`, `remove_photoOfAnotherZone_isRefused`.
- [ ] **Step 2: Run** — FAIL.
- [ ] **Step 3: Implement.** Table: `zone_photo (id UUID PRIMARY KEY, zone_id BIGINT NOT NULL REFERENCES zone_info (id),
  taken_on DATE NOT NULL, date_added TIMESTAMPTZ NOT NULL, resource_name VARCHAR(255) NOT NULL)` with
  `zone_photo_zone_idx (zone_id)`; the mapper resolves `zone_id` by subselect on `zone_info.zone_id`, as `SubZoneMapper`
  does for `parent_zone_id`. Ownership check before any file is stored.
- [ ] **Step 4: Reseed** (zone) and run `mvn ... -pl domains/identifiers,domains/zone -amd verify` — PASS.
- [ ] **Step 5: Stage.**

### Task 4: Ecology sees only the zones a naturalist can see

**Files:**
- Modify: `EcologyZones` (+ callers `EcologySightingCommandImpl`, `EcologyStakeoutCommandImpl`) in ecology-core;
  `JournalController` (`places`, `zoneNames`, `namedPlace`, the new-sighting and new-stakeout GETs),
  `sightingForm.jte`, `stakeoutForm.jte`, their tests.
- Test: `EcologySightingCommandImplTest`, `EcologyStakeoutCommandImplTest`, `JournalControllerWebMvcTest`.

**Interfaces:**
- Consumes: `ZoneQuery.info().visibleTo(NaturalistName)`, `ZoneInfo.visibleTo`.
- Produces: `EcologyZones.require(MethodObserver, NaturalistName viewer, @Nullable ZoneId zone, @Nullable SubZoneName subZone, @Nullable ZoneId keptZone)`
  — `keptZone` is the entry's stored zone on an update (null on a new entry); a zone equal to it needs only to exist.

- [ ] **Step 1: Failing tests.** Commands: `record_inAnotherNaturalistsPrivateZone_isRefusedAsUnknown`,
  `record_inAZoneSharedWithEveryone_isAccepted`, `update_keepingAZoneNoLongerShared_saves`,
  `update_movingToAPrivateZone_isRefused`. WebMvc (Patrick signed in):
  `newSightingForm_listsOnlyVisibleZones` (no "Pond"), `newSightingForm_preselectsAVisibleZoneFromTheQuery`
  (`?zone=<backyard id>`), `newSightingForm_ignoresAnInvisibleZoneInTheQuery`,
  `sightingInAZoneNoLongerShared_showsNoName` (shows "A zone no longer shared with you", never "Pond"),
  `newSightingForm_linksToAddAZone` (`href="/zones/new?then=sighting"`), and the same three for stakeouts.
- [ ] **Step 2: Run** `mvn ... -pl domains/ecology/ecology-core,domains/ecology/ecology-console -am test` — FAIL.
- [ ] **Step 3: Implement.** `places` takes the viewer and reads `visibleTo(me)` (one read); the edit form adds the
  entry's own zone as a choice labelled "A zone no longer shared with you" when it is not visible. `zoneNames` keeps
  only zones visible to the viewer; others map to that label (counted as today's `zoneListed`). The new forms read an
  optional `zone` request param and preselect it only when visible.
- [ ] **Step 4: Run** `mvn ... -pl domains/ecology -amd verify` — PASS.
- [ ] **Step 5: Stage.**

### Task 5: The zone console — list, add, rename, retype, share

**Files:**
- Create module `domains/zone/zone-console` (copy `garden-console`'s pom shape; deps: zone-api, zone-core,
  naturalists-api, spring-web, spring-context, jakarta.servlet-api provided; test: zone-test-context,
  spring-console-test, framework-test). Package `com.naturalist.zone.console`: `ZonesController`, `ZoneForms`,
  `ZoneViews`; JTE `src/main/jte/zone/list.jte`, `new.jte`, `zone.jte`, `not-found.jte`; tests
  `ZonesControllerTestConfig`, `ZonesControllerWebMvcTest`, `ZoneConsoleTemplateTest`.
- Modify: `domains/zone/pom.xml` (module), root `pom.xml` dependencyManagement (`zone-console`),
  `apps/management-console/pom.xml` (dependency + `gather-templates` resource line + comment count "twelve modules" +
  remove "zones … have no console" comment), `layout/page.jte` (signed-in nav "Zones" beside "My journal"),
  `ObservedAccessDeniedHandler.MEMBER_WRITES` (`"/zones/**"`).

**Interfaces:**
- Consumes: `ZoneCommand` (Task 2), `ZoneQuery.info().visibleTo`, `NaturalistQuery.findByNameSet` for owners' handles.
- Produces routes: `GET /zones`; `GET /zones/new[?then=sighting|stakeout]`; `POST /zones/new`; `GET /zones/{id}`;
  `POST /zones/{id}/name`; `POST /zones/{id}/type`; `POST /zones/{id}/sharing`. Signed-in naturalist from request
  attribute `naturalist.currentNaturalistName` (as `JournalController.currentNaturalist`).

- [ ] **Step 1: Failing WebMvc tests** (Patrick signed in, CSRF attrs as journal tests set them):
  `list_showsYourZones_andZonesSharedWithEveryone_neverDeliasPond`, `add_createsAPrivateZone_andRedirectsToIt`,
  `add_thenSighting_redirectsToNewSightingWithTheZone` (`/journal/sightings/new?zone=<id>`),
  `add_thenSomewhereElse_redirectsToTheZone`, `add_blankName_showsFormError_422`,
  `add_nameYouUse_showsFormError_422`, `zonePage_ofDeliasPond_is404`, `zonePage_malformedId_is404`,
  `rename_byOwner_redirects_newNameShows`, `rename_toNameYouUse_showsFormError`,
  `rename_ofSharedZoneYouDoNotOwn_is404` (Delia first shares her pond with everyone through `ZoneCommand`; Patrick
  then sees it but cannot change it),
  `sharing_everyone_thenJustMe`, `ownerControls_hiddenFromNonOwner`. Template test: list and zone page render names,
  type labels and "Just me" / "Everyone".
- [ ] **Step 2: Run** `mvn ... -pl domains/zone/zone-console -am test` — FAIL.
- [ ] **Step 3: Implement** to the design's page sketch. Refusals from `ZoneCommand` become 422 form errors
  (`ZoneNameTakenException`) or 404 (`NotZoneOwnerException`); every fallback counted.
- [ ] **Step 4: Run** `mvn ... -pl domains/zone/zone-console,apps/management-console -amd verify` (includes
  `PackagedJarIT`) — PASS.
- [ ] **Step 5: Stage.**

### Task 6: The zone gallery on the pages

**Files:**
- Modify: `ZonesController`, `ZoneForms`, `ZoneViews`, `new.jte`, `zone.jte`; create `ZoneUploadAdvice`
  (413 + `zone/too-large.jte` for `/zones` paths, as `JournalUploadAdvice`); tests in `ZonesControllerWebMvcTest`.

**Interfaces:**
- Consumes: `ZoneCommand.photos()`, `ZoneQuery.photos().forZone`, `ImageStore.read(ZoneSettings.IMAGE_SPACE, name, variant)`.
- Produces routes: `POST /zones/new` and `POST /zones/{id}/photos` take `photos` (multipart, ≤ 10) and `takenOn`;
  `POST /zones/{id}/photos/{photoId}/delete`; `GET /zones/{id}/photos/{photoId}` and `.../tile`.

- [ ] **Step 1: Failing tests:** `add_withPhotos_storesThem_galleryShowsThemUnderTakenOn`,
  `add_withPhotosThatAllFail_keepsTheZone_andReportsSkipped` ("2 of 2 photos could not be added"),
  `add_moreThanTenPhotos_showsFormError`, `takenOn_inTheFuture_showsFormError`, `takenOn_blank_meansToday`,
  `photo_ofVisibleZone_servesJpegPrivateNoCache`, `photo_ofDeliasPond_is404`, `photo_ofAnotherZonesId_is404`,
  `removePhoto_byOwner`, `removePhoto_byNonOwner_is404`, `tooLargeUpload_is413`.
- [ ] **Step 2: Run** — FAIL.
- [ ] **Step 3: Implement** after `JournalController`: the `ready()` / `PhotoOutcome` handling, `skipped`/`sent`
  query params and note, `servePhoto` order (invalid id → 404, zone not visible → 404, photo not in zone → 404, busy →
  503 `Retry-After: 1`). The gallery groups by `takenOn`, newest first; a tile opens the photo with
  `data-photo-view`.
- [ ] **Step 4: Run** `mvn ... -pl domains/zone/zone-console,apps/management-console -amd verify` — PASS.
- [ ] **Step 5: Stage.**

### Task 7: The ownership migration

**Files:**
- Create: `deploy/migrations/2026-12-15-zone-ownership.sql`; `apps/test-db-seeder/src/test/java/com/naturalist/seeder/ZoneOwnershipMigrationIT.java`
  + resource `zone-ownership-before.sql` (the step-0 `zone.sql` plus a `naturalist` table).
- Modify: `docs/runbooks/local-stack.md` — new section "Giving zones an owner (one-off)".

**Interfaces:**
- The script's first statement is `SELECT set_config('naturalist.zone_owner', :'owner', false);` (psql does not
  substitute inside a `DO` body); the `DO $owner$ … $owner$` block reads `current_setting('naturalist.zone_owner', true)`.
  It refuses, changing nothing, when the setting is empty, names no `naturalist.name`, or `zone_info.owner_name` already
  exists. It adds `owner_name`, `sharing`, the unique, `zone_share` and `zone_photo` exactly as the schema files, and sets
  every existing zone to the owner and `EVERYONE`. Notice: `gave N zones an owner`.

- [ ] **Step 1: Failing IT** (as `ZoneIdsMigrationIT`; the test replaces `:'owner'` with a quoted literal before
  executing): `givesEveryZoneTheOwner_sharedWithEveryone`, `refusesWithoutAnOwner`, `refusesAnOwnerWhoIsNotANaturalist`,
  `refusesWhenRunTwice`, `passesTheDriftCheck`, `isOneDoBlock_andDropsNoTable`.
- [ ] **Step 2: Run** `mvn ... -pl apps/test-db-seeder verify` — FAIL.
- [ ] **Step 3: Write the script and runbook.** Runbook steps: `docker compose stop app`; `docker compose up -d db`;
  `docker compose exec -T db psql -U naturalist -d naturalist -v ON_ERROR_STOP=1 -v owner=<your naturalist name> -f - < deploy/migrations/2026-12-15-zone-ownership.sql`;
  `docker compose up --build -d`. Do not write any real naturalist name into the repo.
- [ ] **Step 4: Run** — PASS.
- [ ] **Step 5: Stage.**

### Task 8: Gate

- [ ] `mvn -Dmaven.repo.local=... install -DskipTests` then full `mvn -Dmaven.repo.local=... verify` — BUILD SUCCESS.
- [ ] `mvn -Dmaven.repo.local=... rewrite:run` (no `-q`); keep its fixes, fix every marker; credential grep empty.
- [ ] Observability review with a fresh pin until only findings needing Pat remain.
- [ ] Stop for Pat. After merge: run the migration on the Docker DB with `-v owner=` set to Pat's Docker naturalist name (see the design)
  (Pat's yes first), then `docker compose up --build -d`.
