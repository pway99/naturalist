# The naturalist app, slice 3: the species card

Status: approved (2026-12-20): Pat accepted all six decisions as recommended, and kept the `View` suffix
over `Dto` (the card is a `ReadModel` in `insects-api` built by a public query, as D4 asks; a `Dto` would
make the rest-api module an anti-corruption layer that owns the mapping, which D4 keeps out). Built, not
committed; see "As built" at the end. Design:
[`2026-12-20-naturalist-app-design.md`](2026-12-20-naturalist-app-design.md), slice 3; decisions:
[ADR-030](../adr/ADR-030-naturalist-app-static-client.md) (D4 as amended in slice 2); the slice before:
[slice 2](2026-12-20-naturalist-app-slice-2-plan.md) (built, on main as `0dff1b3cd`).

## Goal

`/app/insects/<species-slug>` shows the species card of `insect-card.jpg`, drawn from a new
`GET /api/v1/insects/species/{slug}` served by the first `<domain>-rest-api`, `insects-rest-api`. The
console's species page answers exactly as today.

Done when:

- the card shows the species' Linnaean ranks as a breadcrumb, its names, its kind and role chips, its photos
  (thumbnails switch the large photo, which sits on a blurred copy of itself), its description at the four
  depths, its life stages with each stage's defence note, where the adults drink, its field marks and its broods;
- a signed-in naturalist sees which photos are theirs and whether the species is in their collection, and an
  anonymous visitor gets the same card without them;
- an unknown slug, or a slug that names no species, is a `404` problem;
- the home web's side card opens an insect species in the client instead of the console;
- the OpenAPI document and the client's types include the new route, `RestApiBoundaryComplianceTest` checks a
  real `<domain>-rest-api` for the first time, and every existing test passes.

## What the domain already holds

Read from `insects-api` (exploration, 2026-12-20). The card's data is nearly all there, on
`InsectViewQuery.rankPage(name, viewer)`, which answers a `RankPage(Insect insect, Viewer viewer)`:

| Card part | Source today |
|---|---|
| Breadcrumb Lepidoptera › Papilionidae › *Battus* › *Battus philenor* | `Insect.order/family/genus/species`, each an `*Info`. The console builds the labels (`InsectsController.breadcrumbToSpecies`). "Insecta" and the clade trail come from library's `CladeQuery`, in the console. |
| Common and scientific name | `InsectSpeciesInfo.commonNames`; `Insect.speciesDisplayName()`, `binomial()` |
| Chips: Keystone, Beneficial | `Insect.role()`: `InsectFunctionalRole.guilds` (`FunctionalGuild.KEYSTONE`, ...) and `beneficial` |
| Chip: In your collection | `RankPage.viewer().collected()` (this domain's field observations). The console also counts journal sightings, from ecology. |
| Photos | `Insect.observations()`, an `ImageCollection` of `OrganismImage(id, parentName, dateAdded, photo, observationId)`. A photo is `/photos/{photo}` and its tile `/photos/{photo}/tile`. Whose it is is known only for the viewer's own (`Viewer.ownImages`, `ownObservationByImage` with `observedOn`). |
| Description, four depths | `InsectSpeciesInfo.description()`, a `Description` |
| Sighting note | `InsectSpeciesInfo.sightingNotes`, catalogue text (for *Battus*: eggs confirmed, never spray). Not the viewer's journal. |
| Armour at every stage | `Insect.lifeStages()`: `EggStage`, `LarvaStage`, `PupaStage`, `AdultStage`, each with a `Description` and a `@Nullable StageChemistryRole(role, notes, compounds)`; `InsectSpeciesInfo.ChemicalDefense(mechanism, sourceCompounds, aposematicSignal, protectedStages)` for the summary line |
| Where the adults drink | `AdultStage.nectarSources`, a `List<PlantSpeciesName>`. For *Battus* six plants, five not catalogued yet. No season per plant ("in summer" is free text in `HabitatRequirements`). |
| Field marks | `Insect.features()`, an `OrganismFeatureView` |
| Broods | `InsectSpeciesInfo.Voltinism(pattern, notes)`; *Battus* is `INDETERMINATE` |
| Never spray near the Pipevine | plants' `PlantProgram.constraint` on `aristolochia-californica`. Insects does not read plants. |

## Scope

### In

- **The read model** (decision 1): `InsectSpeciesView`, a `ReadModel` in `insects-api`, with top-level records
  for its parts (slice 2's lesson: springdoc names a nested record by its simple name). Built by a new
  `InsectViewQuery.speciesView(InsectSpeciesName, @Nullable NaturalistName viewer)` in `insects-core` from the
  `RankPage` it already assembles, so the reads, the viewer's fallback and the N+1 gate stay where they are.
  Its parts:
  - `ranks`: the order, family, genus and species, each `{ rank, slug, label, scientific }`, in that order;
  - `commonName`, `scientificName`, `kindLabel` ("Insect"), `guilds` (the guild words), `beneficial`;
  - `description` (`Description`, plain text: the console's `DescriptionRenderer` is HTML for JTE and stays
    there; the client splits paragraphs at blank lines);
  - `sightingNote` (nullable, catalogue text);
  - `photos`: each `{ photo (the PhotoId), added, yours, observedOn (nullable) }` (decision 6 for order and
    count);
  - `stages`: egg, larva, pupa, adult as present, each `{ kind, label, description, defence: { role, note,
    compounds } (nullable) }`, plus `defence`: the species' mechanism, source compounds and aposematic
    signal;
  - `nectarSources`: each `{ id: "plants/<slug>", label }`, the label read from the slug as the graph does;
  - `features` (the field marks: label and text per feature, as the console's `features.jte` shows them);
  - `broods`: the voltinism pattern in words, and its notes;
  - `viewer`: `{ signedIn, collected }`; `collected` is null when the viewer read failed (the console's
    `Viewer.unanswered`), so the card says nothing rather than "not collected".
- **`domains/insects/insects-rest-api`** (decision 2): a new Maven module, the first `<domain>-rest-api`,
  package `com.naturalist.insects` (as slice 2's decision 8). `InsectSpeciesRestController`, `@RestApi`,
  `GET /api/v1/insects/species/{slug}`, produces JSON. A malformed slug or one that names no species is a
  `404` problem. It depends on `insects-api`, `framework`, `field-notes`, `identifiers` (`PhotoId`),
  `spring-web`, `spring-webmvc`, `spring-context`; never on `naturalist-rest-api` (rule 7 of the root
  `CLAUDE.md`). Its problem answers come from `naturalist-rest-api`'s `ApiProblems` at runtime, which applies
  to any `@RestApi` controller, so the module needs no class of it. `naturalist-rest-api` depends on it.
- **The viewer on an API request** (decision 3): the same request attribute the console's handlers read,
  `naturalist.currentNaturalistName`, which the app's `NaturalistHeaderInterceptor` sets on every request,
  `/api/**` included.
- **Security:** `GET /api/v1/insects/**` is `permitAll`, as `GET /insects/**` is. The answer depends on the
  session, so it is sent with `Cache-Control: private, no-store`.
- **The home web opens the card** (decision 4).
- **The client:** a route `src/routes/insects/[slug]/`, its `+page.ts` calling `loadSpecies(slug)` in
  `src/lib/api/`, and components for the card: `Breadcrumb`, `PhotoViewer` (thumbnails, the blurred backdrop,
  "1 of N", "Your photo, <date>"), `SpeciesHeader` (chips, names, the four `DepthPills` from slice 2),
  `StageArmour` (the stage pills switch the defence note), `NectarSources` (each a link to the home web
  centred on that plant), `FieldMarks`, `Broods`, `SightingNote`. A recorded fixture of the *Battus* answer,
  as slice 2's.
- **Tests:** `InsectViewQuery.speciesView` in `insects-core` (the parts, an anonymous viewer, an unanswered
  viewer, a genus refused, a missing species empty; under the N+1 gate); the route in `insects-rest-api`
  (`@SpringBootTest` on a test application with the insects test context, as slice 2's); `ApiSecurityTest`
  gains the anonymous `200` and the signed-in `yours`; the OpenAPI document test; Vitest for each component
  and for `loadSpecies`.

### Deferred, and where it goes

| Mockup part | Why not now | Goes with |
|---|---|---|
| "Insecta" and the clade trail in the breadcrumb | library's `CladeQuery`; the console composes it | slice 4, the orders and their lineage |
| "In your collection" from journal sightings | ecology; insects never reads ecology | a composing query when the first journal read lands |
| The sighting note from the viewer's journal | ecology, member-only | the first journal slice |
| "Never spray near the Pipevine" (a plant's program) | plants; insects does not read plants | a cross-domain card query, when Pat wants it (decision 5) |
| Which nectar plants are catalogued, and their common names | plants | the same |
| "Add photo", "Add an observation" | writes (D8's CSRF decision) | slice 6 |
| Genus, family and order cards | the species card first | after slice 4 |
| Search and the nav bar | as slice 2 | their own slices |

## Tasks

One PR (ADR-019), in this order; each leaves the build green.

1. **Read model and query.** `InsectSpeciesView` and its parts in `insects-api`; `speciesView` on
   `InsectViewQuery`, implemented in `insects-core` over `rankPage`; its tests.
2. **`insects-rest-api`.** The module (root pom, `domains/insects/pom.xml`), the controller, its test; the
   dependency from `naturalist-rest-api`; the `permitAll`; `ApiSecurityTest` cases; the OpenAPI document
   rewritten.
3. **The graph's link** (decision 4).
4. **The client.** Route, `loadSpecies`, components, fixture, tests; `apps/naturalist-app/CLAUDE.md`.
5. **Docs.** This plan's status and as-built notes; the design's slice 3 line; the root `CLAUDE.md` (module
   layout under insects, the DAG lines for `insects-rest-api`); `domains/insects/CLAUDE.md` (the new view and
   module); `docs/plans/README.md`.

## Verification before the PR

As slice 2: the client's `npm ci --ignore-scripts && npm run check && npm run lint && npm test && npm run
build`; the full `mvn verify` (a new reactor module), with the worktree's own `temp/m2`;
`mvn install -DskipTests && mvn rewrite:run`, the diff reviewed and every marker fixed by hand; the credential
and version greps; `docker build --target app .`. By hand: `/app/insects/battus-philenor` signed out and signed
in, the stage pills, a refresh, reduced motion, and `/insects/battus-philenor` in the console unchanged.

## Decisions (Pat, 2026-12-20: all six accepted as recommended)

1. **The card's read model.** Recommendation: a new `InsectSpeciesView` in `insects-api`, built by
   `InsectViewQuery.speciesView` from the `RankPage` it already makes. Not `RankPage` or `Insect` as the
   payload: those are the domain's own records (every `*Info` field, the sealed life stages, the `Viewer`'s
   maps), so every catalogue change would become a client change, and a reader would see fields the card never
   uses. D4 asks for a `ReadModel` from a public query; this is that, shaped for the card.
2. **The first `<domain>-rest-api`.** Recommendation: `domains/insects/insects-rest-api`, package
   `com.naturalist.insects`, route `GET /api/v1/insects/species/{slug}`. The path names the rank so genus,
   family and order cards can follow at `/api/v1/insects/genera/{slug}` and so on without a rank lookup in the
   route.
3. **How an API handler knows the viewer.** Recommendation: read the request attribute
   `naturalist.currentNaturalistName`, as `insects-console` and `plants-console` already do "by convention"
   (`NaturalistHeaderInterceptor` sets it on every request). The alternative is a typed `Viewer` argument
   resolver in a kernel, which every console and rest-api handler would then share; that is a cleanup of the
   consoles too, worth its own change, not this slice's.
4. **Where "Open" goes from the home web.** Slice 2's decision 4 said the graph payload's `url` is the console
   page "until the client has a page for that entry". Recommendation: now that it has one, the API's graph
   answer links an insect species to `/app/insects/<slug>`. `naturalist-rest-api` builds its own `GraphQuery`
   with a linker that answers the client's path for an insect species and defers to the console's linker for
   everything else. The console's `/graph` keeps the console linker and is unchanged. The client opens a `url`
   under `/app/` in place and any other with a full page load: a rule about its own paths, not about the
   domain.
5. **The program warning and the nectar plants' names.** The mockup's "Never spray near the Pipevine" is a
   plant's program, and the nectar plants' common names and catalogued state are plants' too. Recommendation:
   leave both out of this slice (the card shows the catalogue's own sighting note, which for *Battus* already
   says never to spray, and each nectar plant's name read from its slug). Bringing them in means a card query
   that reads insects and plants, composed in `naturalist-rest-api` or in `insects-core` reading `plants-api`
   (rule 2 allows a core to read another domain's api). That choice is worth making once, with the first
   card that needs two domains.
6. **Which photos, and how many.** A species can collect many photos as shared journal photos arrive.
   Recommendation: the viewer's own first, then the rest newest first, at most 12, with the count of all in
   the answer (`photoCount`), so the card can say "12 of 30 shown" and a later slice can page. The
   repository read stays as it is (`forParentName`); the cap is the view's.

## As built (2026-12-20)

What differs from the plan above, and why.

- **The read model's parts are `InsectCard*`.** `InsectSpeciesView` holds `InsectCardRank`, `InsectCardPhoto`,
  `InsectCardStage`, `InsectCardStageDefence`, `InsectCardDefence`, `InsectCardLink`, `InsectCardFieldMarks`,
  `InsectCardBroods` and `InsectCardViewer`, all top-level in `insects-api`. The words are made in
  `InsectSpeciesViews` (insects-core, package-private), from the `RankPage` `InsectViewFactory` already builds.
  `id` (`insects/<slug>`) is on the view, so "See how it connects" needs no client rule. Stage compounds are links
  into the graph too (`chemistry/<slug>`). Where the catalogue holds a stage kind at more than one rank, the most
  specific rank's stage is shown. A link's label is read from its slug ("Aristolochic acid i": a roman numeral is
  not capitalised; the graph labels an uncatalogued entry the same way).
- **The viewer.** `InsectCardViewer(signedIn, collected)`: `collected` is null when no one is signed in and when
  the viewer's collection could not be read.
- **The 404 problem in `insects-rest-api` is built in the controller.** Spring's `ProblemDetail` as an
  `application/problem+json` entity, the same shape `com.naturalist.restapi.Problems` writes, because no domain
  rest-api depends on `naturalist-rest-api` (rule 7). A second domain rest-api is the moment to move the helper to
  a shared place.
- **Decision 4 needed a port: `AppRefLinker` in the catalog kernel.** A domain rest-api provides one for the entries
  the app has a page for (`InsectsAppLinker`: an `InsectSpeciesName` → `/app/insects/<slug>`). It is deliberately
  not an `EntityRefLinker`, so the console's composite never sees it. `naturalist-rest-api`'s `AppGraphQuery`
  builds a `GraphQuery` whose linker asks the app linkers first and the console's composite after; the graph route
  reads it, and the console's `/graph` and home keep the one `GraphQuery` bean. The recorded pipevine fixture's
  swallowtail `url` changed to `/app/insects/battus-philenor` with it.
- **Client components.** `SpeciesCard` (breadcrumb, chips, names, depth pills, description, sighting note, nectar
  plants, field marks, broods), `PhotoViewer` and `StageArmour`, in `src/lib/components/species/`; the smaller
  sections stayed inside `SpeciesCard` rather than a component each. The route is `src/routes/insects/[slug]/`.
  The side card says "Open the card" for an app link and opens it in place.
- **Tests.** `InsectViewQueryImplTest` (+5), `InsectSpeciesRestControllerTest` (5), `GraphRestControllerTest` (the
  app link, and a plant's console link), `ApiSecurityTest` (+2), the OpenAPI document; Vitest 43 (from 27).
