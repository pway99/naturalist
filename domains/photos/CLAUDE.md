# Photos Domain

The one photo store: every photo a naturalist takes is stored once, here, and every page that
shows it (the journal, a zone's gallery, a public organism page) refers to it by its `PhotoId`. Bytes are never copied
between domains. This is the seam for compression and an external image host. Design:
`docs/plans/2026-12-15-identify-while-adding-a-sighting-design.md`, "Rulings settled before PR 3".

## Domain Vocabulary

**Photo** — `Entity<PhotoId>`: `id`, `@Nullable NaturalistName owner`, `Instant addedOn`, `FileName file` (its bytes in
the image store, under `PhotoSettings.IMAGE_SPACE`, `"photos"`) and `Visibility visibility`. `owner` is null only for a
`PUBLIC` catalogue photo (invariant `ownedOrPublic`, and a `CHECK` in `photos.sql`). `visibleTo(@Nullable viewer)` is true
for a public photo, and for a private one only when the viewer is its owner; null is someone not signed in. `published()`
is the same photo, `PUBLIC`.

**Visibility** — `PRIVATE` (the owner alone) or `PUBLIC` (anyone, signed in or not).

**PhotoId** — UUIDv7, in `domains/identifiers` (`com.naturalist.photos`), so any domain holds it by value, as `ZoneId`.

## Ports

- `PhotoCommand` — `store(owner, upload, visibility)` strips the metadata, stores the file (and its 640 px tile; the
  photo at most 1024 px) through the `ImageStore`, then writes the row; a refused or failed row deletes the stored file
  and rethrows. `publish(id)` makes a photo public (a missing one is refused, an already public one is left). `release(id)`
  deletes the row, then the file (a missing photo is a no-op; a failed file delete is counted, not thrown).
  `releaseAll(ids)` does the same for several photos from one read (a sighting's photos when it is deleted): every row,
  then every file; a missing one is counted at INFO (`photosFound`). `setVisibility(ids, visibility)` sets several photos
  public or private from one read (a zone's gallery when its sharing changes): one already so is left, a missing one is
  counted at INFO (`photosFound`), an ownerless photo made private is left public and counted at WARN, and a failed row
  update is rethrown (`photoUpdate`) for the caller to decide. **No owner
  check and no reference counting here**: the domain that holds the id decides who may store, publish or release, and when
  nothing refers to a photo any more.
- `PhotoQuery` — `byId(id)` and `byIds(Set<PhotoId>)` (one read). They answer private photos too: a caller that shows a
  photo to someone filters with `Photo.visibleTo`.
- `PhotoRepository` — package-private, N=1 collapse (no namespace), plus `delete(PhotoId)`.

## photos-console

`PhotosController` serves `GET /photos/{id}` and `GET /photos/{id}/tile`. The viewer comes from the
`naturalist.currentNaturalistName` request attribute (none: anonymous). A public photo is served to anyone: an ownerless
catalogue photo cached for a year, immutable (`max-age=31536000, public, immutable`, as the organism consoles' old
`/images` routes did: an ownerless photo can never be made private, since `setVisibility` leaves it public, and nothing
releases one), a naturalist's public photo `public, no-cache`
(revalidated every time, since unsharing its zone makes it private again and no cached copy may outlive that); a
private one only to its owner, `private, no-cache`. Anyone else asking for a private photo gets the same
uncached `404` as a malformed id, a missing photo or a missing file, **never a 403**, so a private photo's existence is
not revealed (counted at INFO as `visibleToViewer`). The app's security opens `GET /photos/**` (permitAll): the check is
here. A full `image.store` bulkhead is an uncached `503` with `Retry-After: 1`, for the photo and the tile alike
(`PhotosControllerBusyTest`). The module has no templates, so it has no `gather-templates` line in management-console.
The one other route that streams a stored photo is the ecology review queue's `GET /admin/photo-reviews/{id}/image`
(ecology-console, admin only): it serves a journal photo submitted for sharing to the reviewer, who is not its owner,
while it waits for review, reading `PhotoQuery` and the `ImageStore` directly, `private, no-store`. An approval then
`publish`es the same photo; a SHARED journal photo is never released by the journal, since its organism page refers
to it.

## Persistence

`photos.sql`: table `photo` (`id` UUID PK, `owner_name` nullable with no FK — a soft cross-domain reference to the
naturalists domain — `added_on`, `file_name`, `visibility`). Migration for a database built before it:
`deploy/migrations/2026-12-16-photos.sql`. The files and rows that existed before the photo store (journal, zone gallery and
catalogue images, each a file of its own in the `ecology`, `zone`, `insects`, `plants` or `arachnids` space) are moved
in by the one-off `PhotoMigration` main in apps/test-db-seeder, after the two 2026-12-16 photo-ids scripts: it copies
each file into `photos`, writes its row (a sighting's observer's and private; a zone owner's, public when the zone is
shared with everyone; a catalogue image's ownerless and public), fills `photo_id`, then drops `resource_name`. It
leaves the old files in place. Runbook: `docs/runbooks/local-stack.md`, "Moving to the photo store (2026-12-16)". `PhotosSchemaDriftIT` and `PhotoEntityRepositoryRdbmsIT` need the standing
test database reseeded with the photos schema (`TestDbSeeder`, `photos`).

## Test fixtures

`photos/photos.json` (`TestPhotosIdentifiers.Photo`): Patrick's private swallowtail, Delia's private pond, an ownerless
public catalogue pipevine and Patrick's shared (public) bee, then the photos the ecology journal's
`sighting-photos.json` (Patrick's, private) and the zones' `zone-photos.json` (Patrick's, public, since Backyard and
Box 1 are shared with everyone) refer to. Their files are held by no
image store. After them come the organism catalogue photos (ids `019b2a00-1xxx` insects, `-2xxx` plants, `-3xxx`
arachnids, plus the pipevine `…0003`, which the insects pipevine image reuses): no owner, public, one per
`insect-images.json` / `plant-images.json` / `arachnid-images.json` row, each `file` the seed photo's name. Their bytes
ship as `<space>/images/<file>` on the organism repository-test classpath; the seeder's `Seeding.copySeedPhotos` copies
them into the store's `photos` space under that name, and `conformPhotos` tiles them. A deployment's `db-init` loads
those rows alone (`PhotoCatalogueSeeder.seedCatalogue`: the ownerless rows). Who uses the store: the journal's sighting
photos, the zone galleries, and the insects, plants and arachnids catalogue images. Organism images are written by the
seeders and by an approved journal share, whose image refers to the journal's own photo (the identification receivers
write names only). Deleting an organism image does not release its photo: the photo stays, unreferenced. **Reseed `photos` together with `insects`,
`plants` and `arachnids`** (`TestDbSeeder insects plants arachnids photos`): the images refer to photo rows by id, and
seeding one side alone leaves the image links broken.
`PhotosTestContext.create(db, imageStore)` (photos-test-context) serves `PhotoQuery` and `PhotoCommand` to other
domains' tests.
