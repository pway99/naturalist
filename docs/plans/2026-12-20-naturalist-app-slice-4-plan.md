# The naturalist app, slice 4: insect orders

Status: approved (2026-12-20). Pat ruled on decisions 2, 3, 5 and the trees, and accepted 1, 4, 6, 7, 8 and 9 as
recommended. Built, not committed; see "As built" at the end. Design:
[`2026-12-20-naturalist-app-design.md`](2026-12-20-naturalist-app-design.md), slice 4; decisions:
[ADR-030](../adr/ADR-030-naturalist-app-static-client.md) (D4 as amended in slice 2); the slice before:
[slice 3](2026-12-20-naturalist-app-slice-3-plan.md) (on main as `f5c27a90c`), whose pattern this follows: a
purpose-built `ReadModel` in `insects-api`, built by an `InsectViewQuery` method in `insects-core`, answered by a
`@RestApi` controller in `insects-rest-api`.

## Goal

`/app/insects` shows the orders screen of `insect-orders.jpg`, drawn from a new `GET /api/v1/insects/orders` in
`insects-rest-api`. The console's `/insects/orders` answers exactly as today.

Done when:

- the screen shows "How do we get to insects?" as the console's context bar: the evolutionary lineage, the
  field-guide clades and the Linnaean ranks, with the same parts and the same rules (below). The mockup's three-way
  switch chooses which row is shown, and the boxes step in one by one, with no motion under reduced motion;
- it lists the catalogue's orders a page at a time, with each order's common and scientific name and a gallery
  photo, and picking one fills the spotlight: its names, its description at Wonder, how it grows up (the stages in
  words), and a way on;
- a filter dims the shown orders by how they grow up (four stages, gradual), with the count of each among them;
- an order the catalogue knows less about (Odonata: no common name, no metamorphosis recorded) is still listed,
  and says what is missing rather than hiding it;
- the species card shows the same context bar for its own trail (decision 6);
- the OpenAPI document and the client's types include the new route, and every existing test passes.

## What the domain already holds

Read from the code (exploration, 2026-12-20). The catalogue holds **eight** orders, not the mockup's ten: Blattodea,
Coleoptera, Diptera, Hemiptera, Hymenoptera, Lepidoptera, Neuroptera, Odonata. Mantodea and Orthoptera were drawn
for the mockup and are not catalogued.

| Mockup part | Source today |
|---|---|
| Eyebrow "Class Insecta", the heading | Copy. Not a count: with paging the client knows only the orders it has loaded. |
| Field-guide clades: Eukaryota › Animalia › Arthropoda › Insecta | library's `TreeOfLifeQuery.outline(insecta)`: `CladeView.cladeAncestry()` plus the `subject`, each a `CladeStep` (`kind`, `name`, `displayName`, `eolName`, `rank`, `region`), with `CladeView.narrower` for each named step's menu. The console builds the row in `InsectsController.cladeTrail` → `trailOf` and draws it in `cladeTrail.jte`. |
| Evolutionary lineage | The same view's `CladeView.lineage()`: EOL's tree from Eukaryota down to Insecta, ranked and unranked nodes alike. |
| Linnaean ranks: Kingdom Animalia › Phylum Arthropoda › Class Insecta | The ranked steps of `TreeOfLifeQuery.ancestry(insecta)` (`InsectsController.cladePrefix`), each with a menu across to the other catalogues at its rank (`rankSegments`, from `CladeTreeNode.peerRoutes`: Insecta → Arachnida, Animalia → Plantae). Drawn in `breadcrumb.jte`. |
| The caption under each row | The console's info popovers (`infoPopover` in `cladeTrail.jte` and `breadcrumb.jte`) say what each row is. |
| The orders, names | `InsectQuery.orders()`: `InsectOrderInfo(name, order, description, commonNames, placedIn, eolPage)`; `displayName()` is the first common name, else the scientific name. Odonata has no common name. `InsectViewQuery.orderCards(PageRequest)` already answers a page of them as `RankCard`s with each order's subtree gallery (one batched `forRankHierarchies` read). |
| The silhouettes | Placeholder shapes (design caveat); a gallery photo instead (decision 5). |
| "The clue" | No field holds it. Later (decision 3). |
| "Grows up in four stages: egg, larva, pupa, adult" | insects-core's `InsectLifeStages.metabolyOf(order.placedIn())`: the `Metaboly` declared on the nearest clade up the tree (holometabola → four stages, hemiptera and blattodea → gradual), with `Metaboly.stages()`. Five orders resolve to four stages, two to gradual; Odonata, placed only in Insecta, resolves to none. The field marks also carry "complete/incomplete metamorphosis" on six orders, a second source (decision 4). |
| Filter: All / Four stages / Gradual | The metaboly above. |
| "Open Lepidoptera" | No app page for an order yet. The console's is `/insects/orders/<slug>` (`InsectsLinker`); the home web can centre on an order (`/?focus=insects/<slug>`). |
| "Is my bug one of these?" | The key: slice 5. |
| Nav bar, search, the signed-in name | Their own slices, as in slices 2 and 3. |

### The console's context bar, which the app follows

Pat's ruling: the trees follow the pattern and design of the management console. What that means, read from
`nav.jte`, `cladeTrail.jte`, `breadcrumb.jte`, `CladeTrail` and `InsectsController`:

- **Evolutionary lineage.** Every step of `CladeView.lineage()`; above each name its Linnaean rank ("Kingdom",
  "Phylum") or "clade" for an unranked one (Bilateria, Ecdysozoa). A long lineage folds its middle behind "› N more"
  and "fewer": the first 2 and last 3 stay, and it folds only when at least two would fold (`CladeTrail.foldedCount`).
- **Field-guide clades.** Our clades from the root to the subject (`cladeAncestry()` plus the subject); a clade
  placed between EOL's rungs is flagged ⓘ "Not in EOL's tree"; each named step opens a menu of its narrower clades
  (`narrowerOf`). A page whose entity has no placement of its own ends the row with "<name> — not yet placed"
  (`InsectCladeAnchors`'s gap label).
- **Linnaean ranks.** The ranked steps of the trail to Insecta, each with its rank above it, then the page's own
  ranks (order, family, genus, species) for a rank page. Each clade step offers a menu across to the other
  catalogues at its rank ("Other class catalogues: Arachnida").
- **Each row explains itself** in a "?" popover, with the console's words.
- **Each row can be shown or hidden** (`context-rows.js`). In the app the mockup's three-way switch is that choice,
  one row at a time.
- **Where a step leads.** In the console, a clade to its console clade page and a plain EOL node to `/eol/pages/<id>`
  (`CladeNav.pageUrl`); a peer to that catalogue's orders page. The app has none of those pages (decision 9).

The folding, the menus and the gap are the same data in the API; how they are drawn is the client's.

## Scope

### In

- **The read model**: `InsectOrdersView`, a `ReadModel` in `insects-api`, with top-level records for its parts
  (springdoc names a nested record by its simple name). insects-api may not depend on `library-api` (rule 1 of the
  root `CLAUDE.md`), so the trees cross in insects' own records, built in insects-core from `CladeStep`s.
  - `trees`: `InsectTrees(lineage, clades, ranks, gap)`, the three rows of the context bar, root first:
    - `lineage`: each `InsectTreeStep(label, rank (the rank in words, or null for an unranked clade), clade (the
      clade's slug, or null for a plain EOL node), eolPage (nullable))`;
    - `clades`: each an `InsectTreeStep` plus `betweenRungs` and `narrower` (the narrower clades, each a step);
    - `ranks`: each `InsectRankStep(rank, label, clade (nullable), peers (the other catalogues at this rank, each a
      label and the catalogue's clade slug))`;
    - `gap`: the label of the page's entity when it has no placement of its own, else null.
    The fold rule (2 and 3) is the client's, as it is the console template's (`CladeTrail.foldedCount`).
  - `orders`: a page of the orders, each an `InsectOrderCard(id ("insects/<slug>"), slug, commonName (nullable),
    scientificName, description (`Description`), growth (nullable; decision 4), photo (the `PhotoId` of a gallery
    photo, nullable))`, with `pageNumber` and `hasMore`.
  - `growth`: `InsectOrderGrowth(kind (`COMPLETE`, `GRADUAL`, `NONE`), label ("Four stages", "Gradual"), stages (the
    stage words in order: "egg", "larva", "pupa", "adult"))`, made in insects-core from the `Metaboly`, as slice 3's
    words are made in `InsectSpeciesViews`.
- **The query**: `InsectViewQuery.ordersView(PageRequest)` in insects-core, paged like `orderCards` (Pat: keep the
  paging rule). Reads, each once per call: the page of orders, their galleries (`forRankHierarchies`), the tree of
  life for the trees (`outline(insecta)`, `ancestry(insecta)`, `tree()` for the peers), and the metaboly per distinct
  placement (five today; resolved from the one `tree()` if `ancestry` reads storage, so the N+1 gate sees no
  fan-out). insects-core already depends on `library-api` (`InsectLifeStages`), so no DAG line changes.
- **The trees builder, moved out of the console.** The rules the console keeps in `InsectsController` (`cladeTrail`,
  `trailOf`, `cladePrefix`, `rankSegments`, `peersOf`, the `CATALOGUES` map) and `InsectCladeAnchors` become one
  package-private builder in insects-core, taking a page's lineage (empty for the orders list) and answering
  `InsectTrees`. The console keeps its own copy for now: changing the console is out of this slice ("the console
  answers exactly as today"), and its `BreadcrumbSegment`s carry console URLs. Moving the console onto the builder
  is a follow-up.
- **The route**: `InsectOrdersRestController` in `insects-rest-api`, `@RestApi`,
  `GET /api/v1/insects/orders?page=N` (the first page when absent; a negative page is read as the first, as the
  console does), JSON, at `PageRequest.console` size (25, so today's eight come in one page). No viewer: the answer is
  the same for everyone, sent with `Cache-Control: no-cache` so a catalogue edit shows at once.
  `GET /api/v1/insects/**` is already `permitAll`.
- **The client**: a route `src/routes/insects/` (decision 7), its `+page.ts` calling `loadOrders(page)` in
  `src/lib/api/`, and components:
  - in `src/lib/components/trees/`, shared with the species card: `ContextBar` (the three-way switch, which row is
    shown, kept for the visit), `LineageRow` (rank or "clade" above each step, the fold), `CladeRow` (the ⓘ flag, the
    narrower menus, the gap), `RankRow` (ranks above, the peer menus), each with its "?" popover in the console's
    words, each stepping its boxes in, no motion under reduced motion;
  - in `src/lib/components/orders/`: `OrderSpotlight` (names, the description at Wonder, the growth line, the way on
    of decision 8), `OrderGrid` (the cards with their photo tile, the filter pills with their counts among the loaded
    orders, dimming, the selected order outlined, "More orders" when `hasMore`).
  The picked order is kept in the URL (`?order=lepidoptera`), so a refresh or a shared link keeps it; with none, the
  first order. A recorded fixture of the answer, as slices 2 and 3.
- **Tests**: `InsectViewQueryImplTest` (a page of orders and its order, a growth of each kind, Odonata with none,
  the three rows: rank or none on the lineage, narrower and between-rungs on the clades, peers on the ranks, a gap,
  under the N+1 gate); `InsectOrdersRestControllerTest` (the answer, a second page, a negative page, the cache
  header); `ApiSecurityTest` (anonymous `200`); the OpenAPI document; Vitest for `loadOrders`, each row (the fold, a
  menu, the gap, a peer), the switch, reduced motion, the filter's counts and dimming, the spotlight following the
  pick, "More orders".

### Deferred, and where it goes

| Mockup part | Why not now | Goes with |
|---|---|---|
| Mantodea and Orthoptera | not catalogued | the catalogue, when someone adds them |
| "The clue" | Pat: a mockup line, added later | a catalogue field, its own change |
| Odonata's metamorphosis | Odonata is placed only in Insecta, so no metaboly reaches it | a catalogue fix: place it, or declare its metaboly (parking lot) |
| An app page per order ("Open Lepidoptera") | the orders list first | the genus, family and order cards (slice 3 deferred them "after slice 4") |
| "Is my bug one of these?" | the key | slice 5 |
| App pages for clades and EOL nodes, and the arachnid and plant catalogues a peer menu names | the app has none | decision 9 |
| The console on the shared trees builder | the console stays as it is in this slice | a follow-up |
| Nav bar and search | as slices 2 and 3 | their own slices |

## Tasks

One PR (ADR-019), in this order; each leaves the build green.

1. **The trees.** `InsectTrees` and its parts in `insects-api`; the builder in insects-core; its tests.
2. **Read model and query.** `InsectOrdersView` and its parts; `ordersView` on `InsectViewQuery`; its tests.
3. **The route.** `InsectOrdersRestController`, its test; `ApiSecurityTest`; the OpenAPI document rewritten.
4. **The species card's trees** (decision 6): `InsectSpeciesView` gains `trees`; its tests; the fixture re-recorded.
5. **The client.** The trees components, the route, `loadOrders`, the orders components, the species card's context
   bar, fixtures, tests; `apps/naturalist-app/CLAUDE.md` if a rule changes.
6. **Docs.** This plan's status and as-built notes; the design's slice 4 line; `domains/insects/CLAUDE.md` (the new
   view and the builder); `docs/plans/README.md`.

## Verification before the PR

As slice 3: the client's `npm ci --ignore-scripts && npm run check && npm run lint && npm test && npm run build`;
`mvn verify -pl domains/insects/insects-core,domains/insects/insects-rest-api -amd` with the worktree's own
`temp/m2` (no kernel changes, so scoped); `mvn install -DskipTests && mvn rewrite:run`, the diff reviewed and every
marker fixed by hand; the credential and version greps; `docker build --target app .`. By hand: `/app/insects` signed
out, each row of the context bar beside the console's `/insects/orders` (same steps, ranks, fold, menus), the filter,
picking an order, a refresh with `?order=`, reduced motion, the species card's trees beside the console's
`/insects/battus-philenor`, and both console pages unchanged.

## Decisions

Ruled by Pat (2026-12-20):

- **2. Paging.** Do not break the paging rule: the route and the query take a page, as `orderCards` does. The
  filter's counts are of the orders shown.
- **3. The clue.** It was a mockup line; it is added later. The spotlight shows the description at Wonder.
- **The trees** (Pat's "4"). Follow the pattern and design of the management console for the breadcrumb trees: the
  three rows above, with their parts and rules.
- **5. The picture.** A gallery photo is fine.

Accepted as recommended (Pat, 2026-12-20):

1. **One route, composed in insects-core.** Recommendation: `GET /api/v1/insects/orders` answers the trees and a page
   of orders together, built by `InsectViewQuery.ordersView`, which reads library's `TreeOfLifeQuery` as insects-core
   already does for life stages (rule 2). The alternative is a library route for any clade's trees beside an orders
   route, the client fetching both: reusable by plants and arachnids later, but two calls stitched in the browser,
   which the design rules out, and a second domain rest-api for one bar.
4. **How an order grows up.** Recommendation: the domain's own rule, `InsectLifeStages.metabolyOf(placedIn)`, which
   answers five four-stage and two gradual orders and none for Odonata. The field marks "complete/incomplete
   metamorphosis" say the same for six orders and nothing for Neuroptera or Odonata: two sources for one fact, worth
   reconciling in the catalogue later (parking lot). Odonata shows "not recorded yet" and is listed under All only.
6. **The species card's trees.** Following the console, the species card shows the same context bar for its own
   trail (its anchor clade, Troidini for *Battus*, with the gap when the species has no placement of its own), from
   the same builder. Recommendation: do it in this slice, since the builder is built here and slice 3 handed it on;
   the card's own rank ladder (order to species) becomes the bar's Linnaean row.
7. **The client's path.** Recommendation: `/app/insects`, as the console's `/insects` redirects to its orders. The
   species card stays at `/app/insects/<slug>`; order cards can follow at `/app/insects/orders/<slug>` (a static
   segment wins over `[slug]`). The alternative is `/app/insects/orders`, mirroring the console's path.
8. **The spotlight's way on.** Recommendation: one button, "See how it connects", to the home web centred on the
   order (`/?focus=insects/<slug>`), as the species card's button does; the web's side card already opens the
   console's order page. "Open Lepidoptera" comes with the order cards, and "Is my bug one of these?" with the key;
   neither is drawn before it works.
9. **Where a tree step leads.** In the console every step is a link: a clade to its clade page, an EOL node to the
   EOL browser, a peer to another catalogue. The app has none of those pages, and a link to a console page needs a
   URL the API gives (the client never builds one), which today only the graph has, through the linkers.
   Recommendation: in this slice the steps, the menus' entries and the peers are shown as the console shows them but
   not linked, except Class Insecta on the species card, which leads to `/app/insects`. App pages for clades come
   later; the alternative is a URL per step to the console's pages, which means a console linker on the API's path
   for the trees (a `CladeNav` for the API, in `insects-rest-api`).

## As built (2026-12-20)

What differs from the plan above, and why.

- **`growth.kind` is a lowercase word** (`complete`, `gradual`, `none`), not an enum: the client reads it only to
  group the filter, and the label beside it carries the words. The filter pills are made from the kinds the loaded
  orders carry, so a new kind needs no client change.
- **The species card's ranks became trees.** `InsectSpeciesView.ranks` (and its `InsectCardRank`) is replaced by
  `trees`, the same `InsectTrees` the orders list answers, anchored on the species' own clade (Troidini for
  *Battus philenor*). The slice 3 breadcrumb is now the context bar, and its Linnaean row leads from Class Insecta
  back to `/app/insects`. Two shapes of one ladder would have drifted.
- **The rows explain themselves in a caption, not a "?" popover.** Each view shows one line in the console's words
  under the row (what a clade marked ⓘ is, what the ▾ menus hold); a popover would hide the only explanation behind
  a second tap on a phone.
- **Names.** The client calls the read `loadInsectOrders` (as `loadInsectSpecies`), and the screen is
  `components/orders/Orders.svelte`, with `OrderGrid`, `OrderSpotlight` and the shared card colours beside it.
- **The metaboly is read once per distinct placement** (memoised for the call), so the five placements today cost
  five reads at most, whatever the page size.

