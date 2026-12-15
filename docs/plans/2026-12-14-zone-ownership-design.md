# Zones with an id, an owner, a gallery and a page to add them

**Date:** 2026-12-14
**Status:** Design, awaiting Pat's approval

## Intent

Pat wants to record sightings in his front-yard meadow, a place that is not a zone yet. His plan: start a
zone for the meadow with a picture, then add sightings as they happen. The app has no way to add a zone:
the zone domain is read-only, zones are shared reference data that every signed-in naturalist sees, a
zone's name is its key, and the only zones (`backyard`, `box-1`) came from seed data.

Pat's rulings (2026-12-14):

- **Any naturalist may add a zone**, and a zone need not be in the garden: it is any place a naturalist
  watches.
- **A zone is private to the naturalist who adds it**, unless they choose to share it. One zone, many
  naturalists: the owner, plus everyone it is shared with.
- **`backyard` and `box-1` become Pat's, shared with everyone.** Pat is `nat-01a2323dc2e47dc4885790b40da25a31`
  (handle `pat-way`) in the Docker stack's database, and `patrick-way` in the test seed data.
- **Ownership and sharing live in the zone domain.**
- **A zone has a dated photo gallery**, not one cover photo, to show the place changing over time.
- **A naturalist can rename a zone, so its key is not its name.** A zone becomes `Entity<ZoneId>`
  (`ZoneId extends EntityId`, in `domains/identifiers`), and `ZoneName` becomes a `NamedValue<String>`:
  the zone's name. Other domains reference a zone by its `ZoneId`. This is a refactoring effort across the
  domains that name zones, and Pat accepts it.

This supersedes the ecology design's "zones stay unowned shared reference data"
([2026-12-13-ecology-domain-design.md](2026-12-13-ecology-domain-design.md)). It is the first, small piece of
the Property memo's idea (a place has an owner), without the Property aggregate.

## Goals

1. **Re-key zones.** Every zone has a `ZoneId` that never changes, and a name (`ZoneName`) that its owner
   can change. Ecology, garden, sensors and soil hold a `ZoneId` where they hold a `ZoneName` today.
2. A signed-in, verified naturalist can add a zone (a name, a type and, optionally, photos) from a page,
   and pick it at once when recording a sighting or a stakeout.
3. A zone keeps a dated gallery of photos. Its owner adds to it over time, and anyone who can see the zone
   sees the gallery.
4. A naturalist's zone picker shows only the zones they can see: their own, those shared with them, and
   those shared with everyone.
5. Recording or editing an entry refuses a zone the naturalist cannot see, as it refuses an unknown zone
   today.
6. The owner can rename a zone, change its type, share it with named naturalists or with everyone, and
   take a share back.

## Non-goals

- Adding, editing, renaming or deleting **sub-zones** from a page. Sub-zones still come from seed data and
  keep their `SubZoneName` key. A sub-zone is visible exactly when its zone is.
- **Deleting** a zone.
- **The Property aggregate**, a zone's boundary, sun exposure or substrate on the page, and the geo layer.
- A **migration tool**. The project still has none (`DeploymentDbInitializer`); it has hand-run migration
  scripts in `deploy/migrations/`.

## Anti-goals

- A naturalist's private zone appearing anywhere another naturalist can see it: a picker, a page, a
  shared entry, a pattern. The ecology design already forbids a shared item revealing where a child lives.
- A zone's photos reaching anyone the zone is not visible to, by page or by URL.
- Sharing a place sharing anything else. A sighting stays in its author's private journal, whoever it is
  shared with.
- A rename breaking anything: an entry, a planting, a soil profile, a sensor or a link.

## Approaches

**Where ownership and sharing live**

- **A. The zone domain (chosen by Pat).** `ZoneInfo` gains an owner and a sharing level; a child table
  lists the naturalists a zone is shared with; one query gives the zones a naturalist can see.
- **B. A "my places" list in the naturalists domain.** Rejected: naturalists would own the sharing of
  places it does not describe, and the picker would join two domains.
- **C. A general access-grant kernel.** Rejected: one caller today.

**How a zone can be renamed**

- **`ZoneId` key, `ZoneName` name (chosen by Pat).** A zone has no natural key once it can be renamed,
  so by ADR-022's own test it takes a surrogate: `Entity<ZoneId>`. A rename touches one row.
- **An opaque name key** (`zone-01a3…`) plus a name, the way naturalists have `nat-…` and a handle.
  Rejected by Pat: a surrogate dressed as a name.
- **Rewrite the name everywhere on rename.** Rejected: it reaches into five other domains' tables, and
  old links break.

## The design

### Identity: an ADR-022 amendment

ADR-022 says an `Entity` is "never referenced cross-domain by value". Pat's ruling: an `EntityId` that
lives in `domains/identifiers` is a typed value any domain may hold, as an `EntityName` is. The change adds
a dated amendment to ADR-022 saying so, and updates the root `CLAUDE.md` (Identity section and the
typed-identifiers non-negotiable) and `docs/adr/README.md` to match, so neither the gates nor the
observability reviewer flag the new references. Since ADR-022 has only a rationale file, the builder may
write its short form in `docs/adr/` as part of this.

- `ZoneId extends EntityId` in `domains/identifiers`, generated by the kernel's UUIDv7 generator.
- `ZoneName` stays in `identifiers` but becomes a `NamedValue<String>`: a name of 1–64 characters,
  trimmed, not blank. It is no longer an `EntityName`, so it is not kebab-case. Names are unique **among
  one owner's zones**, not across the app (Claude's call): two naturalists may each have "Front Yard".

### Step 0: the re-keying refactor (no change in behaviour)

- `ZoneInfo` becomes `Entity<ZoneId>`: `ZoneInfo(ZoneId id, ZoneName name, ZoneType type)`.
  `Zone`, `SubZone.parentZoneName` (→ `parentZone: ZoneId`), `TreatmentTarget`, `ZonePrecipitationEvent`,
  the repository, the queries, the mock, the TestEntitySources and the contract tests follow.
- Every other domain's `ZoneName` field, parameter and column becomes `ZoneId`:
  - ecology: `Sighting`, `StakeoutInfo`, the journal command, `EcologyZones`, the condition query, the
    console forms (the picker posts the id, and shows the name);
  - garden: `Planting`, `PlantedZone` and its query, the garden console;
  - sensors: `Sensor`, `SensorReading`, their queries and repositories;
  - soil: `SoilProfileInfo` and the soil events;
  - weather: `PrecipitationEvent`.
  The engine counted 197 references in 74 main files, plus tests.
- Pages that show a zone name today show its name, looked up by id in one batched read per page.
- Schemas: `zone_info` gains `zone_id UUID NOT NULL UNIQUE` (the bigint `id` stays the adapter's internal
  key, and `sub_zone.parent_zone_id` keeps pointing at it). the zone's name lives in a new `title` column and the slug `name` is
  dropped. (Step 1's migration renames `title` to `name`, the word the domain uses: Pat, 2026-12-15.) In ecology, garden, sensors and soil, `zone_name VARCHAR(64)` becomes `zone_id UUID`, still a
  soft reference with no FK, and the sensors index moves with it.
- Seed JSON in every domain that names a zone swaps `backyard` and `box-1` for fixed UUIDv7 ids;
  `TestZoneIdentifiers` and `TestGardenIdentifiers` hold them. Mock/rdbms parity holds both ways.
- Migration `deploy/migrations/2026-12-1x-zone-ids.sql`: gives each existing zone a UUIDv7, rewrites
  every `zone_name` column in the other domains to the matching id, turns `backyard`/`box-1` into the
  titles "Backyard"/"Box 1", and refuses (changing nothing) when already applied or when a `zone_name`
  names no zone. Postgres 16 has no built-in UUIDv7, so the script computes one (a timestamp-prefixed v7
  expression) or takes the ids as psql variables; the builder picks. A runbook section goes in
  `docs/runbooks/local-stack.md`.
- The step ends with `mvn verify` green and the app behaving exactly as before.

### Ownership, sharing and photos (zone-api)

- `ZoneInfo(ZoneId id, ZoneName name, ZoneType type, NaturalistName owner, ZoneSharing sharing, Set<NaturalistName> sharedWith)`.
  - `ZoneSharing` is a new enum: `PRIVATE`, `NATURALISTS`, `EVERYONE`.
  - Invariants: the owner is valid; `sharedWith` is empty unless the sharing is `NATURALISTS`, and it never
    holds the owner.
  - `visibleTo(NaturalistName)` is a behaviour method: the owner, anyone at `EVERYONE`, or a member of
    `sharedWith` at `NATURALISTS`.
- `ZoneQuery.InfoQuery.visibleTo(NaturalistName)` gives every zone the naturalist can see. It is
  input-bounded (a naturalist has a handful of zones), so it is not paged, as `all()` is not.
- `ZoneCommand` is a new namespace command in zone-api, implemented in zone-core. Every change by anyone
  but the owner is refused (a new `NotZoneOwnerException`).
  - `add(NaturalistName owner, ZoneName name, ZoneType type)` returns the new `ZoneId`. The zone starts
    `PRIVATE`. A name the owner already uses is refused.
  - `rename(owner, ZoneId, ZoneName)`, refused when the owner already has that name.
  - `changeType(owner, ZoneId, ZoneType)`.
  - `share(owner, ZoneId, ZoneSharing, Set<NaturalistName> with)` sets the level and the members in one
    write. A handle that is not a naturalist is refused; how zone-core learns that is the builder's
    (zone-core may import naturalists-api, DAG rule 2).
- `ZonePhoto(ZonePhotoId id, ZoneId zone, LocalDate takenOn, Instant dateAdded, FileName resourceName)`
  is an `Entity`, built like ecology's `SightingPhoto`. `takenOn` is the date the naturalist gives,
  defaulting to today (Claude's call); uploads are stripped of metadata, so the camera's date is not read.
  `ZonePhotoId` goes in `domains/identifiers`.
- `ZoneCommand.photos()` adds photos (several in one call, capped as sightings are) and removes one, owner
  only. The image store sizes each photo and its tile; the file is stored before its row is written and
  deleted if the row is refused, as in `EcologyPhotoCommandImpl`. zone-core takes `ImageStore` from
  `kernels/observation`, which puts `zone` on rule 1's list of `observation` users in the root `CLAUDE.md`.
- `ZoneQuery.photos().forZone(ZoneId)` reads a gallery, newest `takenOn` first. Callers ask only after
  checking the zone is visible to the reader.

### Storage

- The repository gains `getVisibleTo(NaturalistName)` and the writes the command needs; mock and rdbms
  implement the shared contract in zone-repository-test, with null-rejection tests.
- `zone_info` gains `owner_name VARCHAR(64) NOT NULL` and `sharing VARCHAR(16) NOT NULL`, and a unique index on
  `(owner_name, lower(name))`: a name is unique per owner whatever its case (Pat, 2026-12-15).
- New `zone_share(zone_id BIGINT REFERENCES zone_info(id), naturalist_name VARCHAR(64), UNIQUE (zone_id, naturalist_name))`;
  `naturalist_name` is a soft cross-domain reference, like `sub_zone.soil_profile_name`.
- New `zone_photo(id UUID PRIMARY KEY, zone_id BIGINT REFERENCES zone_info(id), taken_on DATE NOT NULL, date_added TIMESTAMPTZ NOT NULL, resource_name VARCHAR NOT NULL)`,
  shaped like ecology's sighting-photo table, indexed on `zone_id`.
- `getVisibleTo` is one select: owner, or `EVERYONE`, or a share row. No per-zone read (N+1 gate).
- Seed data: `backyard` and `box-1` get owner `patrick-way` and sharing `EVERYONE`.
- Migration `deploy/migrations/2026-12-1x-zone-ownership.sql`, built like `2026-12-13-add-zones.sql`: one
  `DO` block that adds everything or changes nothing, refusing when already applied. It adds the columns,
  `zone_share` and `zone_photo`, so the sharing step needs no second migration. Every existing zone
  becomes the owner's, shared with everyone; the owner's `NaturalistName` is a psql variable
  (`-v owner=...`), so no naturalist's name is committed, and the script refuses when it is missing or
  names no row in `naturalist`. For the Docker stack that is `nat-01a2323dc2e47dc4885790b40da25a31`.
  Runbook section: "Giving zones an owner (one-off)". Whether an IT runs it against the standing
  database, as `AddEolTraitsMigrationIT` does, is the builder's call.

### Ecology

- The sighting and stakeout forms fill the zone picker from `visibleTo(me)`, not `all()`. Sub-zones come
  from those zones only.
- `EcologyZones` checks visibility as well as existence: a zone the naturalist cannot see is an
  `UnknownZoneException`, with the same message as today, so a crafted form post cannot probe a private
  zone.
- An existing entry whose zone is no longer visible (a share taken back) keeps its zone. It shows the
  name only to someone who can still see the zone, and otherwise shows "a zone no longer shared with
  you". Its edit form keeps the zone so that saving other changes does not fail; the builder settles how.
- Condition lookups are unchanged apart from taking ids.

### Pages: a new `zone-console` module

Following "repository ⇒ console", built like `garden-console`, and wired into management-console
(dependency, `gather-templates`, JTE resources) per the packaged-jar rule. URLs carry the `ZoneId`.

```
/zones                  Your zones        [Add a zone]
                        Front Yard Meadow   Border     Just me
                        Backyard            In-ground  Everyone
                        Shared with you: …

/zones/new              Add a zone
                        Name    [Front Yard Meadow ]
                        Type    [Border          v]
                        Photos  [Choose files]   Taken on [2026-12-14]
                        [Add zone]  Cancel

/zones/{id}             Front Yard Meadow · Border · Just me
                        Photos                                   (owner: [Choose files] Taken on [..] [Add])
                          14 Dec 2026  [tile] [tile]             (owner: Remove under each)
                          02 Sep 2026  [tile]
                        Owner's controls:
                        Name      [Front Yard Meadow]  [Rename]
                        Type      [Border v]           [Save]
                        Who sees it  (•) Just me  ( ) Everyone  ( ) These naturalists: [pat-way, …]   (step 2)
                        [Save sharing]
```

- The gallery groups photos by `takenOn`, newest first. A tile opens the 1024 px photo.
- Photos are served at `/zones/{id}/photos/{photoId}` and `.../tile`, 404 unless the zone is visible.
- Adding a zone with photos works like recording a sighting with photos: the zone is kept whatever happens
  to its photos, and skipped photos are reported on the zone page.
- `/zones/**` needs a signed-in naturalist; its POSTs join `MEMBER_WRITES`, so they need a verified email.
  A zone page someone cannot see answers 404, not 403.
- The sighting and stakeout forms get an **Add a zone** link beside the picker. It opens
  `/zones/new?then=sighting` (or `stakeout`); after adding, the naturalist returns to a fresh form with the
  new zone selected. What they had typed is not carried across. `then` takes only those fixed values, so
  it is never an open redirect (Claude's call).
- Naturalists are named by their public handle on the page; converting a handle to a `NaturalistName` goes
  through naturalists-api in the console.

## Delivery

Three steps, each its own merge, each with `mvn verify`, the rewrite gate and the observability review:

0. **Re-key zones.** The ADR-022 amendment, `ZoneId`, `ZoneName` as a name, every domain on `ZoneId`,
   the seed data, and the zone-ids migration with its runbook section. No change in behaviour.
1. **Own, add, rename and photograph.** Owner and sharing (`PRIVATE` and `EVERYONE`), `ZoneCommand.add`,
   `rename`, `changeType` and `photos()`, `visibleTo`, ecology's picker and check, the `zone-console`
   pages with the gallery, the Add a zone link, and the ownership migration (all tables, including
   `zone_share`). Pat can start the meadow with a picture and record sightings after this step.
2. **Share with naturalists.** `NATURALISTS`, `share`, and the sharing controls on `/zones/{id}`.

## Left to the builder

- How the migration makes UUIDv7 values in Postgres 16.
- Whether ADR-022's amendment comes with a short form in `docs/adr/`.
- How zone-core checks that a naturalist exists when sharing.
- Exact exception names, observer constraint names, and the JTE layout within the console's existing style.
- How an edit form keeps a zone that is no longer visible.
- Whether `sharedWith` is a `Set` or a `BehavioralCollection`.
- How step 0 is split into reviewable commits (ADR-019); the Kaname engine can drive the type changes.
