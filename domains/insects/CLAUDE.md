# Insects Domain

Reference implementation for [ADR-021](../../docs/adr/ADR-021-persistenceid-is-adapter-internal.md)
— persistence-id is adapter-internal; cross-entity references use `EntityName`.

## Domain Vocabulary

**InsectSpeciesInfo** (and `InsectGenusInfo`, `InsectFamilyInfo`, `InsectOrderInfo`) —
`NamedEntity<InsectSpeciesName>` etc. The stored catalog record of a rank as recognised by
the naturalist. Four-level Durrell `Description`. No `id()` at the domain layer; the RDBMS
adapter carries a numeric primary key privately. The `Info` suffix follows the Info pattern
in [`domains/CLAUDE.md`](../CLAUDE.md): the bare name belongs to the composed read model
below. The persistence stack keeps the rank subject (`InsectSpeciesQueryImpl`,
`InsectSpeciesTestEntitySource`, `SpeciesQuery`).

**InsectViews / InsectViewQuery** — presentation read models (`RankPage`, `SpeciesCard`,
`RankCard`, `Viewer`) that `InsectViewQuery` assembles for the console from the biology
`InsectQuery`; nothing in the biology refers to them. The console's read handlers bind,
call one `InsectViewQuery` method and render.

**InsectSpeciesView** — the naturalist app's species card (ADR-030 D4), a top-level `ReadModel` with top-level
`InsectCard*` parts (one OpenAPI schema each), built by `InsectViewQuery.speciesView(species, viewer)` from the same
`RankPage` the console reads (`InsectSpeciesViews` in insects-core words it; it reads nothing more). Words, not
catalogue records: enum constants in words ("Apex predator"), one stage per kind (the most specific rank's), nectar
plants and stage compounds as `<domain>/<slug>` links labelled from the slug, the viewer's own photos first, then the
newest, at most `MAX_PHOTOS`. Served by **insects-rest-api** at `GET /api/v1/insects/species/{slug}`
(`InsectSpeciesRestController`, which reads the viewer from the same request attribute as the console and answers a
malformed or unknown slug with a `404` problem it builds itself, since no domain rest-api depends on
`naturalist-rest-api`). The module's `InsectsAppLinker` (catalog's `AppRefLinker`) links an insect species in the
app's graph to `/app/insects/<slug>`.

**InsectOrdersView** — the naturalist app's orders list, built by `InsectViewQuery.ordersView(PageRequest)`
(`InsectOrdersViews`): a page of `InsectOrderCard`s (names, description, `InsectOrderGrowth` in words from the
order's `Metaboly`, read once per distinct placement, and the newest gallery photo, one batched gallery read) and the
`InsectTrees` down to Insecta. Served by `InsectOrdersRestController` at `GET /api/v1/insects/orders?page=N`, the same
for everyone (`Cache-Control: no-cache`; a negative page reads as the first).

**InsectTrees** — the console's three-row context bar in insects' own records, for the app: `lineage` (EOL's ladder,
each step with its rank in words or none), `clades` (the field-guide clades, `betweenRungs` and `narrower`), `ranks`
(the Linnaean rungs, each with the peer catalogues at that rank) and `gap` (the entity's label when it has no clade of
its own). `InsectTreeBuilder` (insects-core, package-private) builds them from library's `TreeOfLifeQuery`, which reads
from its snapshot; the console keeps its own copy in `InsectsController` until it moves onto the builder.
`InsectSpeciesView.trees` anchors on the species' own clade.

**area / location** — *area* is the `GridCell` (kernel `observation`), the only place the domain keeps
for an observation; the field observation's `OrganismObservation.area` is nullable. *location* is the
naturalist's own typed words, untouched.

**InsectImage** — `Entity<InsectImageId>`. A photograph of an observed individual.
Carries `InsectImageId id`, accessor `id()`, and `photo`, the `PhotoId` of the photo itself, stored once in the photos
domain: the pages link `/photos/{id}` and its tile `/photos/{id}/tile` from the id alone (no read per image), and the
insects console serves no image of its own. A catalogue image's photo is a `photos.json` row with no owner, public;
`insect_image.photo_id` is a soft reference, no FK. The seeders write catalogue images; a naturalist's approved
shared photo arrives through `InsectCommand.photos().share(subject, photo, naturalist, observedOn)`, which inserts an
observation (that date; notes, location, area and identification null) and then an image under it with the same
`PhotoId`, in one `InsectSharePhotoTransaction` over the kernel aggregate `ObservedPhoto`. A subject the catalogue does
not hold at its rank is refused, counted (`subjectCatalogued`), before anything is written. Sharing is idempotent on the `PhotoId`: when an image of that rank already references the photo (one read of the rank's images before the transaction), `share` returns, counted at INFO (`photoNotYetShared`). `withdraw(subject, photo, naturalist)` takes it off that rank when its naturalist corrects
the identification: one read of the rank's images and one batched read of the observations they sit under, then one
`InsectWithdrawPhotoTransaction` (over the kernel aggregate `WithdrawnPhoto`, `imagesOfTheNaturalist`) deletes, with one
`deleteAll` each, the images of the photo under the naturalist's own observations, then those observations no other
image at the rank references (an image sits at its observation's subject rank). A catalogue image of the same photo
(no observation) and another naturalist's are never touched. The photo itself stays stored. Nothing to remove returns, counted at
INFO (`photoShared`). Insects never reads ecology:
the app's `InsectSharedPhotoReceiver` (ecology-api's `SharedPhotoReceiver`) is the only bridge. Parent reference is an
`InsectRankName parentName` (slug) — no `insectSpeciesId`, no `withId`, no nullable
id-shaped FK column.

**InsectTaxon** — Sealed `ReadModel` over the four Linnaean ranks that carry
catalog entities. Its four permits are **top-level records** — `InsectSpecies`,
`InsectGenus`, `InsectFamily`, `InsectOrder` — named in an explicit `permits` clause.
Each composes its stored `*Info` record (component `info`) with the `ImageCollection`
of photographs attached at that rank — a read-side projection, not a consistency
boundary. `InsectSpecies` is the species with its photographs; `InsectSpeciesInfo` is
the record it wraps. Identity is the root's typed
`InsectRankName`, returned polymorphically by `name()`. No standalone query — used
only as the rank-chain and child-card building blocks assembled inside the `Insect`
read model, by `InsectFactory`. Permits carry no `features()` slot; features live on
`Insect` as an `OrganismFeatureView<InsectRankName, InsectFeature>`.
`InsectSubspeciesName` is permitted on `InsectRankName` but yields `Optional.empty()`
(no subspecies entity exists yet).

## The Naturalist's Collection

Design source: `docs/plans/2026-07-12-naturalist-insect-collection-design.md`.

**FieldObservation** — `Entity<FieldObservationId>`. The collection unit: a
naturalist's claim to have observed a subject. Carries `observedBy` (`NaturalistName`)
and `subject` (`InsectRankName`) plus `observedOn`/`notes`. A naturalist "has
collected" a species/genus/family/order iff a `FieldObservation` exists with that
`subject` — membership dedups by `subject`, so repeated sightings of the same
subject by the same naturalist do not multiply collection entries. Read via
`insectQuery.fieldObservations()`, written via `insectCommand.fieldObservations()`.
With the "My collection" lens on, the console also counts a species that takes part in
one of the naturalist's own journal sightings (`JournalQuery.SightingQuery.participantsOf`,
one read per page; the lens marks species only): the species list pages over both
(`InsectViewQuery.collectedBy(viewer, recordedElsewhere, request)`), and the species page
shows its "In your collection" badge.

**InsectImage.observationId** — nullable `FieldObservationId` link from a photo to
the `FieldObservation` it was captured under. `null` means a shared catalog image
with no owning naturalist (the pre-collection default). An identification
(`InsectCatalogIdentificationTransaction`) writes names and ranks only, no observation and no photo.
The species page writes neither: its Observe and Add photo are links to
`/journal/sightings/new?organism=insects|SPECIES|<slug>` (the shared
`components/journalShortcuts.jte`, also on the plant and arachnid species pages), so a
naturalist's own sighting is recorded privately in the ecology journal.

**CatalogIdentification** — `Aggregate`, in `insects-core`. Write-side consistency
boundary for insect catalog identification. Carries the identified rank entity
(an order, family, genus or species), its taxonomy, the new features and their
assignments, the ranks to describe in the background, the citations to write,
the EOL pages of the parent ranks and `held` (`HeldRanks`: the ranks the catalogue already held when it was prepared). It carries no image and no observation. Each
invariant is a named private method that returns true vacuously when null
(Observer validates nullity separately via `namedEntity`/`valueObject`).

**InsectCatalogIdentificationTransaction** — `Transaction<CatalogIdentification>`
in `insects-core`. Persists a `CatalogIdentification` atomically: inserts the parent
ranks (order → family → genus) not in `held`, then the identified rank unless held, with its features. It reads
nothing: a rank catalogued since the identification was prepared is refused by its key. It writes no citation. A rank new to the catalogue takes its catalogue
parent's `placedIn` (a new order, the `insecta` floor), counted at WARN as `lineagePlaced` (and
`parentPlaced` at the floor), until identification places ranks from their EOL lineage (EOL
identification design, step 3).

**InsectIdentificationReceiver** — in `insects-core`. The `IdentificationReceiver` the shared
identification pipeline (`domains/identification`) hands an answer placed under Insecta to: anchor
`Insecta`, space `insects`, extras block `insect` (`guilds`, `beneficial`). It asks for no
follow-up turn; `prepare` builds the citations and saves each new rank, the identified one included, with the placeholder
description and no common name, notes or features: the model's reply comes from a photo and words anyone may have
written, so none of its text reaches a public page. It builds citations for the identified rank and each rank above it from the EOL page the
answer's placement gave (`eol-<rank slug>`), reading nothing more: an answer EOL did not place, or a rank EOL holds
under another name, cites no EOL page, and the identified rank then falls back to the model's suggested page
(`ref-<rank slug>`), only when it is an `https` page of a site the administrator lists at `/admin/reference-sites`
(library's `ReferenceSiteQuery`); any other is counted (`referenceSiteAllowed`, WARN) and left out; `commit` runs `InsectCatalogIdentificationTransaction`, requests
`InsectRanksToDescribe` after the transaction and returns the identified rank's `EntityRef` with those citations
(a `Catalogued`). The receiver writes no citation: the identification pipeline writes them, each in its own library
transaction, once the ranks are saved. The request names the new
parent ranks and every catalogued rank of the lineage that still holds the placeholder, the identified rank included
(one read per rank kind), so a placeholder heals on the next identification to it or under it. `InsectDescriptionWorker` handles that request and
calls `InsectCommand.descriptions().describe(ranks)` in the background; it writes each rank's description, features
and assignments in one `InsectRankDescriptionTransaction`, and a rank whose write fails is noticed (`sqlUpdateRank`,
`SWALLOWED`), keeps the placeholder, and the batch goes on.
The request admits an order, a family, a genus or a species (never a subspecies); the only species the receiver names is
the one it identified. The admin's Redescribe button (`InsectRedescribeController`,
`POST /admin/insects/{orders|families|genera|species}/{name}/redescribe`, shown on a rank page to an admin while its
description is the placeholder) asks for one rank the same way. `/insects/identify` redirects to `/identify`.

**Current naturalist in insects-console** — `InsectsController` resolves the signed-in
naturalist by reading the `"naturalist.currentNaturalistName"` request attribute
(`currentNaturalist(HttpServletRequest)`), written upstream by the app's
`NaturalistHeaderInterceptor`. The console module never depends on the security/auth
types directly — only on this request-attribute convention — which is why the
attribute key is duplicated as a same-literal constant on both sides rather than
shared through a type.

## Identification Evidence in the Console

Rank-polymorphic identification means most vision identifications land at ORDER or
FAMILY, not SPECIES. The four rank pages therefore carry the same evidence surfaces:

**`features.jte`** — renders `insect.features()`, an
`OrganismFeatureView<InsectRankName, InsectFeature>`
(lineage-composite, ancestor-first, ordinal-ordered within a rank) composed directly
into the `Insect` read model. `InsectFactory` populates it via
`.withFeatures(featureQuery.findByRankName(name))`, symmetric with `.withCitations(...)`;
each rank handler reads it straight off the `Insect` it already resolved — no separate
per-page fetch. `OrganismFeatureView.groups()` are `RankGroup`s (rank + ordinal-ordered
`InsectFeature`s); the template shows each group's rank with `LinealRank.label()`.

**`observationGallery.jte`** — photo, `%` confidence, "Why this ID?" evidence
disclosure, "Also considered" alternatives, and the field-notes form. Sourced from
`FieldObservation.identification()`. The rank pages render `Insect.observations()`,
which `InsectFactory` fills from `insectQuery.images().forParentName(rankName)` — **not**
`forRankHierarchy` — because the child-rank cards on the same page already show
descendant photos via the `gallery` attribute; using the hierarchy query would render
every descendant image twice.

**`citations.jte`** — renders `Insect.citations()`, which resolves through
`CitationAssociation` records in the library domain. An identification that writes a
`Citation` without a matching association produces a silently citation-less page; see
`CitationAssociationJson` in `library-repository-test` for why that catalog needs a
hand-written DTO and how the flush seam keeps it round-trippable.

The notes form posts to `/insects/{name}/notes` from every rank and carries a
`returnPath` hidden field; `InsectsController.safeReturnPath` constrains it to
`/insects/` prefixes so the field cannot become an open redirect.
`InsectsController.updateNotes` delegates to `insectCommand.sightings().updateNotes(id, viewer, notes)`,
which owns the ownership rule: it compares `obs.observedBy()` against the signed-in naturalist and,
on a mismatch or a missing id, changes nothing and throws one `NotesNotSavedException` for both (each
case counted under its own name, `observedByViewer` / `observationFound`; the message names neither).
The controller answers it by redirecting to the same `destination` with `?error=notes-not-saved`, and
the page says only "Your notes were not saved.", so the two outcomes stay indistinguishable and nothing
leaks about which ids exist or who owns them. Before this check, any
naturalist could overwrite another naturalist's field notes by POSTing their observation id —
the id is a UUIDv7 and therefore time-ordered and partially guessable, so the id alone was never
proof of ownership.

**CSRF on the rank pages.** `family.jte`, `genus.jte`, and `order.jte` do **not** take
a `@param CsrfToken _csrf`. They read the CSRF param name and token as plain request
attributes — `naturalistCsrfParam` and `naturalistCsrfToken`, published on every
request by `NaturalistHeaderInterceptor` — the same way
`apps/management-console/src/main/jte/layout/page.jte:34-39` does. `observationGallery.jte`
therefore takes two `String` params, `csrfParam` and `csrfToken`, not a `CsrfToken`.
`detail.jte` still has its own `@param CsrfToken _csrf` (pre-existing, out of scope
for this slice) and adapts to `observationGallery.jte`'s `String` params at the call
site.

This is deliberate, not an oversight: `page.jte` is compiled by every domain-console
module's template tests against classpaths that deliberately lack Spring Security, and
that invariant is enforced *only* by `spring-security-web` being absent from the
console module poms. An earlier attempt at this slice added that jar to
`insects-console/pom.xml` so the rank pages could type their CSRF param as `CsrfToken`
directly, and it was reverted in review. Reach for the request-attribute pattern
instead of the dependency — the next domain-console template with a form should do
the same.

**Known gaps** (surfaced by this slice, not fixed by it):

- `detail.jte` still imports `CsrfToken` directly; it is not
  rendered by any test, so the missing-dependency risk above is latent rather than
  broken.
- `safeReturn` and `safeReturnPath` are two near-identical untrusted-redirect
  validators on `InsectsController`; `safeReturnPath` has no CRLF guard.
- Feature dedup by value is unimplemented: the background describer writes a fresh `InsectFeature` per value, so the
  catalog holds near-duplicates. The `feature-search` kernel has no consumer now that identification adds no feature.

**Your journal on rank pages.** Every insect rank page (order, family, genus, species) shows the signed-in naturalist
"Your journal (only you see this)": their own sightings with exactly that rank as a participant, newest first, paged by
`?journalPage=`, with the photos tagged with it (`InsectsController.addYourJournal`, `InsectJournalSection`, `insects/yourJournal.jte`).
It reads ecology-api's `JournalQuery` (`insects-console → ecology-api`, a console reading another domain's api): one page
of sightings and one batched photo read. Signed out, nothing is read and there is no section.
