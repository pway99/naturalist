# Discovery graph: not-catalogued organisms you can explore

Status: design, awaiting Pat's approval (2026-12-17).

## Why

The app's goal is always to encourage discovery. The home-page relationship graph (`/?focus=<domain>/<slug>`, JSON
at `/graph?focus=`) is drawn only from our own catalogue data. For an organism that entered through identification
it is a lone node: `/?focus=insects/stagmomantis-californica` draws the mantis and nothing else. TraitBank, which we
already hold locally (schema `eol_traits`, 19.5M facts), knows that the California mantis preys on the woodland
skipper (*Ochlodes sylvanoides*, EOL page 183698) and visits *Baccharis sarothroides*. Neither is catalogued.

Pat's direction: show such partners as "not catalogued yet" items. They invite the naturalist to go and find those
organisms. Clicking one opens the graph centred on it, so the naturalist can keep exploring. Later (not now), the
panel for a focused organism may add habitat and other facts to deepen the experience.

What Pat liked: the default graph (Pipevine Swallowtail, `insects/battus-philenor`), 10 nodes and 11 links. That is
the size and feel to keep.

## How the graph works today

- `HomeController` and `GraphController` resolve `focus` through `GraphFocus.resolve` →
  `RelationshipGraph.resolve(domain, slug)`, which asks the provider whose `domain()` matches. An unresolvable focus
  is a 404 on `/graph` and the default graph on `/`.
- `RelationshipGraph.around(focus)` (kernels/catalog) asks every `EntityRelations` provider for the relations
  touching the focus, then the relations among the neighbours. It asks each provider to `describe` the nodes. A node
  no provider describes is `known=false` and is drawn in the "Not catalogued yet" style (legend in `home.jte`).
- Providers: `InsectsRelations` (life-stage links: `larva eats`, `adult drinks nectar`, `stores as armour`),
  `PlantsRelations`, `ChemistryRelations`. Arachnids has no provider.
- `relationship-graph.js`: a click on a node with `known && focusable` re-centres on it. Any other node only fills
  the side panel ("Named in the catalog, but not catalogued yet."). This is the click Pat saw do nothing.
- Catalogue ranks do not store their EOL page. Identification and the background describers (`InsectRankDescriber`,
  `PlantRankDescriber`, `ArachnidRankDescriber`) find pages by placing the lineage on EOL
  (`EolHierarchyQuery.TaxonQuery.place`). Pages also appear in library citations (`citation.authority_url`), but not
  for every rank. They are also wrong in at least one case: Hymenoptera is associated with page 1045608, the
  honeybee's species page. Citations are not a reliable page source.

## Goals

1. Every not-catalogued node in the graph can be clicked to re-centre the graph on it.
2. A catalogued organism's graph shows its TraitBank interaction partners: catalogued partners as normal nodes,
   uncatalogued ones as "not catalogued yet" nodes.
3. An uncatalogued organism (an EOL page) can be the focus. Its graph shows its own TraitBank partners, so
   exploration can continue indefinitely.
4. A not-catalogued focus invites the naturalist to find it: the side panel offers "Record a sighting". The
   naturalist's photo, identified, is what catalogues it.
5. Each view stays readable, swallowtail-sized.

## Non-goals (for now)

- Habitat, trophic guild and other non-link TraitBank facts in the side panel (later).
- Ranking partners by what is near the naturalist (Pat: "keep in mind" for later).
- An arachnids graph provider.
- Fixing the Hymenoptera citation association (a separate finding; see "Found along the way").

## Anti-goals

- A graph of hundreds of nodes. The skipper alone has 345 `eat` and 390 `visit flowers of` facts, and the largest
  page has ~47,000. Drawing them all defeats the page.
- Hiding a partner because the catalogue lacks it.
- A link without its source. Each TraitBank link carries where it came from (library citation is the purpose; see
  memory "Citations are the purpose").
- Making the graph wait on, or fail because of, the EOL tables: a failing provider already contributes nothing
  (`RelationshipGraph.invokeQuietly`), and that must stay true.

## Approaches considered

1. **Store each catalogued rank's EOL page; add a TraitBank link provider.** (Chosen.) Identification and the
   describers already find each rank's page, so they record it on the rank. Existing ranks are backfilled once. A new
   `EntityRelations` provider reads TraitBank page-valued facts by page, maps partner pages back to catalogue entries
   and draws the rest as `eol/<pageId>` nodes. Costs: a column on the rank tables of each organism domain, and an index
   on `eol_traits.trait(object_page_id)` for the reverse direction.
2. **Place lineages at request time, store nothing.** No schema change, but several EOL reads per view, and mapping
   a partner page back to the catalogue by name is fragile with homonyms. Rejected.
3. **Precompute an interaction table at import time.** Fast, but another pipeline that goes stale; the kind of extra
   layer Pat pushes back on. Rejected.

Volume: Pat picked "catalogued partners first, then a capped sample of the rest, with an 'and N more' count". Ranking
by local sightings is kept in mind for later.

## Design

### Step 1: every not-catalogued node re-centres (small change, ships first)

- A not-catalogued node that already appears in our own data can be the focus, e.g. `plants/aesculus-californica`
  (a nectar plant on the swallowtail graph). Its graph is drawn from the same providers: the insects whose stages
  name it, and so on.
- Resolution: a slug the provider does not hold resolves only when some provider has a relation touching it. A typo
  in a URL must not draw an empty lone node. The focus is then `known=false`, and the page says so.
- The JS re-centres on a click of any node the server marks `focusable` (not only `known && focusable`). Genus and
  family nodes stay non-focusable as today.
- Side panel for a not-catalogued focus: "Not catalogued yet", plus a "Record a sighting" link that opens a new
  journal sighting with the organism named only as a hint ("You set out to find *Ochlodes sylvanoides*"), not as a
  participant. The journal refuses uncatalogued participants (`UnknownParticipantException`), and that stays. The
  naturalist adds a photo, and the sighting form's identify-from-photo row catalogues the organism through the
  existing identification path. Finding, photographing and identifying it is what catalogues it (Pat, 2026-12-17,
  over teaching the journal EOL-page participants). The same link serves `eol/` nodes in step 2. How the hint
  travels (a query parameter the form reads and shows) is left to the builder; it must never pre-fill the
  identification.
- A test pins `plants/aesculus-californica` (or the equivalent fixture) being focusable from the swallowtail graph.

### Step 2: TraitBank links

**EOL page on the rank.** Each catalogued rank of insects, plants and arachnids gets a nullable EOL page. The api
records gain a nullable component, and each rank table a nullable `eol_page_id` column.
- The organism apis do not depend on `eol-api` (Pat, 2026-12-17). `EolPageId`, already a `NamedValue<String>` with
  no other dependency, moves from `eol-api` into `domains/identifiers`, keeping its package
  `com.naturalist.authority.eol` (as `InsectFamilyName` keeps `com.naturalist.insects` there). `eol-api` gains a
  dependency on `identifiers`. One type then names an EOL page everywhere, so a search for `EolPageId` finds every
  use, and no domain translates.
- Written where the page is already known: identification (`InsectIdentificationReceiver` and its plant/arachnid
  siblings, from `placement.placed().pageId()`), and the describers when they place a lineage.
- Backfill: a one-off pass places every catalogued rank's lineage and writes the page. A rank EOL does not place
  stays null, which is counted and is no error.
- Cost to plan for: a new record component ripples through every constructor, the JSON fixtures, the
  TestEntitySource FK method references and the JTE templates.

**Graph domain `eol`.** A new `EntityRelations` provider with `domain() = eol`. *(My call.)* It lives in the
composition root (`apps/management-console`), as the `SharedPhotoReceiver` adapters do: eol-core cannot depend on
the organism apis, and the organism cores cannot reach each other. It reads `EolTraitQuery`, plus each organism
domain's batched "which of my ranks hold these pages" read, which is added to its api alongside the stored page. Its refs are `eol/<pageId>`, and an
`EntityName` subclass holding the page id as a kebab-safe slug (digits only).
- `resolve(slug)`: the page exists in `eol_hierarchy.taxon`.
- Which facts are links *(my call)*: page-valued facts (`value_kind = 'P'`) whose predicate term has kind
  `ASSOCIATION` (24 predicates, 2.9M facts; the one `MEASUREMENT` predicate, `habitat`, is left for the later
  habitat work). Only a page's own facts are used, never inferred ones (`eol_traits.inferred`). Inferred facts
  would multiply links and are not a statement about that page.
- `relationsTouching(refs)`:
  - Catalogued refs are mapped to their stored page.
  - Page-valued facts are read in both directions (subject = page; object = page) in one batched read per
    direction.
  - Each fact becomes a `Relation(from, <TraitBank predicate label>, to)`. Direction is kept as TraitBank states it:
    the mantis `prey on` the skipper. Predicate labels are used as TraitBank gives them (`eat`, `prey on`,
    `visit flowers of`, `have host`, `parasitize`...).
  - A partner page that a catalogued rank holds is drawn as that catalogue ref (`insects/...`, `plants/...`), not as
    `eol/...`.
- `describe(refs)`: an `eol/` node's label is the taxon's canonical name, its scientific name the same, `known=false`,
  `focusable=true`, and its url the existing EOL page view `/eol/pages/{pageId}`.
- `why` on a link *(my call)*: TraitBank's attribution for the fact (resource, source, citation and licence, as
  `EolTraitQuery.TraitQuery.attributions` gives them), shown in the side panel. Read-only: drawing the graph writes
  nothing, and no library `Citation` is created per drawn fact. Citing a fact into the library belongs to whatever
  later writes it onto a catalogue page.

**Cap.** Per focus: every catalogued partner, then uncatalogued partners up to a cap (start at 12, so a view stays
near the swallowtail's 10 nodes). Each kept link counts once. What is cut is counted per predicate. The graph JSON
carries those counts, and the link list and side panel say e.g. "eats 333 more not shown". Which partners fill the
cap: stable order (by predicate, then name) until local ranking exists.

**Index.** `eol_traits.trait(object_page_id)` for the reverse read. Added in the EOL traits schema and the importer,
not hand-applied to the running database.

**Second hop.** `RelationshipGraph.around` also asks for relations among the neighbours. The EOL provider must not
fan out across 12+ pages' full fact lists there. It answers neighbour-to-neighbour links only among the asked set,
in one batched read.

## Constraints

- CLAUDE.md non-negotiables: typed identifiers (no raw page `long` across a boundary), no `var`, paging contract
  for new read ports (`PageRequest` unless input-bounded), N+1 gate (batched reads only), the observability
  standards, `rewrite:run` gate.
- The `eol_traits` schema is replaced by each TraitBank import (`eol_traits_previous` exists). Anything stored in
  catalogue tables refers to stable EOL page ids, never trait row ids.

## Left to the builder

- The name of the `eol` graph-domain `EntityName` and of the provider.
- Whether the cap counts live on `Neighbourhood` or beside it.
- Exact wording of the panel and the "more" line.
- How the backfill is run (seeder step or admin action), as long as it is not hand-applied SQL.

## Found along the way

- `citation_association` ties Hymenoptera to page 1045608 (the honeybee's species page) as well as 648. Probably a
  wrong association written at identification. Worth its own look.
- No arachnids graph provider exists.
