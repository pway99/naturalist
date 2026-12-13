# Relationship graph on the home page — design

Status: **approved by Pat, 2026-12-13**, with all three recommendations: links through the catalog (A), Cytoscape.js with a text list under the graph, and higher-rank links passed down (b).
Spike: `temp/graph-spike/` in the `worktree-relationship-graph` worktree (throwaway, not committed).

## Intent

The app's purpose is Durrell's: a virtual lab where a child, a grandparent and an ecologist
explore one backyard together, each at their own depth. What sets it apart from a global
sighting catalog is that it answers *why is this here, and what does it have to do with
everything else?* The relationships between domains (insect → plant → compound → garden
practice) are that answer, and today they are buried in separate pages.

This work puts those relationships in front of visitors as a clickable graph on the home page,
starting from the Pipevine Swallowtail, the garden's focus species from the start.

## Goals

- The home page states what the app is and why it is a learning tool for every age (copy below).
- A graph centred on one thing, with everything one link away. Clicking a circle moves the
  graph so that thing is in the centre. Clicking a line shows *why* the two are linked.
- A four-setting depth switch (Wonder · Relationships · How it works · Science = preschool ·
  elementary · secondary · university) that changes every text the graph shows.
- The graph starts at `insects/battus-philenor`. The current focus lives in the URL
  (`/?focus=plants/aristolochia-californica`), so the back button and shared links work.
- Things the catalog names but hasn't catalogued yet are drawn as dashed circles labelled
  "not catalogued yet". They are not hidden: they show where the catalog has gaps.

## Non-goals (this round)

- The graph on entity pages (species, plant, compound). The design keeps that possible, but
  it is a later step.
- A logged-in naturalist starting from their own latest sighting.
- Clades, citations, photos, observations or life stages as nodes. They stay on entity pages.
  Life stages appear as link labels ("larva eats", "adult drinks nectar").
- More than one hop, and search inside the graph.

## Anti-goals (failure even if it works)

- A wobbly, self-rearranging hairball a child can't follow.
- A hand-curated graph file that copies the catalog and drifts from it.
- Hiding gaps (missing plants, missing descriptions) to make the graph look finished.
- Naming iNaturalist on the page.

## Home page copy

Replaces the current intro in `apps/management-console/src/main/jte/home.jte`:

> **The Backyard Naturalist**
> *A virtual lab for naturalists of every age.*
>
> Everything in one backyard is connected: the caterpillar to the vine it eats, the vine to the
> chemistry it makes, and the garden choices that keep them both alive. Start anywhere and follow
> the thread.
>
> Every entry tells the same truth at four depths, from a child's first wonder to an ecologist's
> precision, so a child, a grandparent and an ecologist can explore it together, and each keep growing.

Order: copy → depth switch → graph and side panel → log in / join (visitors only) → a shortened
"About this project" (Durrell, how it is built, GitHub link). The "the engineering is the point"
framing moves down into that section.

## What the data already holds (found while spiking)

From the swallowtail, the catalog already has these typed links:

| From | Link | To | Source field | Four-level "why" |
|---|---|---|---|---|
| insect species | larva eats | plant species | `LarvaStage.hostPlants` | the larva stage's `description` |
| insect species | adult drinks nectar | plant species | `AdultStage.nectarSources` | the adult stage's `description` |
| plant species | makes | compound | `PhytochemicalConstituent.compoundName` | the constituent's `description` |
| plant species | protected by | garden program | `PlantProgram.plantName` | the program's `description` |

Across the whole test catalog that gives 62 nodes and 85 links. Gaps:

1. **The armour loop is text only.** `StageChemistryRole` (`ACQUISITION`, `RETENTION`, …) names
   no compound. Add `List<CompoundName> compounds` to it so "insect **stores as armour**
   compound" becomes a real link and closes the triangle butterfly → pipevine → acid → butterfly.
   `CompoundName` already lives in `domains/identifiers`, so `insects-api` may use it. A
   record-arity change ripples to every `new StageChemistryRole(...)` site and the life-stage JSON.
2. **Compounds have no four-level description.** The spike borrowed the plant constituent's.
   The graph needs one on `Compound` or must say "not written yet at this depth". **My call:**
   show the constituent's text when the compound is reached from a plant, otherwise show "not
   written yet". Adding `Description` to `Compound` is a follow-up data task.
3. **5 of the swallowtail's 6 nectar plants are not in the plants catalog** (32 named-but-missing
   plants across the graph). They are drawn dashed and fed back as catalog work.
4. Some plants have no common name (radish shows as *Raphanus sativus*). Data follow-up.
5. **Many links hang off a genus or family, not a species.** 38 of the 60 life stages belong to
   a family or genus (for example Syrphidae, Tachinidae, Braconidae, Hesperiidae, *Halictus*,
   *Andrena* and *Chrysoperla*), and seven of those carry nectar plants. *Thymus* (genus) makes
   thymol, and `citrus-bloom-pesticide-window` hangs off the genus *Citrus*. The spike drew
   species only, so it silently dropped all of these. See "Links owned by a higher rank" below.

## Links owned by a higher rank — **Pat picked (b)**

- **(a) Genus and family become nodes too.** This is the most honest picture, but it adds a node
  kind beyond the approved list, and a family node like Syrphidae can carry many links.
- **(b) Pass them down, labelled (recommended).** A species inherits its genus's and family's
  links through the existing `RankAncestry.inherited` (`kernels/taxonomy`). They are drawn like
  any link, and the why panel says "inherited from Syrphidae (all hoverflies)". In the other
  direction, dill shows "Hoverflies (Syrphidae) — adult drinks nectar" as one node, even when no
  hoverfly species is catalogued. That one node is the only higher-rank node, and it appears only
  at the far end of a link, never as the focus. This keeps the approved node list for the focus,
  shows the gap, and reuses a kernel that already exists.
- **(c) Leave them out.** This is simplest, but it hides real relationships (an anti-goal) and
  removes dill's and fennel's main pollinators from the graph.

Spike finding: today **no catalogued species sits under any of the 9 genera and families that own
links** (Tachinidae, Braconidae, Syrphidae, Hesperiidae, *Andrena*, *Chrysoperla*, *Halictus*;
plants *Citrus* and *Thymus*). So (a) and (b) draw the same picture today: genus and family
nodes reached from the other end, which the spike shows as rounded squares (try
`?focus=plants/anethum-graveolens`). They differ only once a species under one of them is
catalogued, and the choice is whether that species then shows its family's links as its own.

Also seen in the spike: dill's description says swallowtail caterpillars eat it, but no insect
lists dill in `hostPlants`. This is another link that exists only as text (a data follow-up).

## Approaches

### Where the links come from — **Pat picked A**

- **A. Each domain contributes its links through the catalog (recommended).** A sibling of
  `EntityReferences` in `kernels/catalog`, something like `EntityRelations` (builder names it):
  "given this `EntityRef`, what does it link to?". It returns typed links: the label, the other
  end's `EntityRef`, an optional `Description` (the why) and a `proposed` flag if needed. Insects,
  plants and garden each implement it in their `-core`. A query in the catalog collects the
  one-hop neighbourhood, in both directions (a domain answers for links it owns, and the reverse
  links come from the same providers by asking "who links to X", like `findReferencesTo`).
  This keeps domains independent and makes adding a domain one contribution. The cost is a new
  kernel port whose only caller is the home page until entity pages adopt it.
  **Node data (my call, part of A):** the circles and panel also need each node's display label,
  its own four-level `Description`, and whether it is catalogued at all. That last answer belongs
  to the domain that owns the node (only plants knows whether a nectar plant exists), so the same
  port has a second, batched method: "describe these refs of mine". It returns a summary for each
  ref the domain holds and nothing for refs it doesn't, and those are drawn dashed. The query
  calls it once per domain per neighbourhood, which satisfies the N+1 gates.
- **B. The home controller assembles it.** It calls each domain's query directly. This is fewer
  layers, but the home page learns every domain's internals and the graph can't be reused.
- Rejected: a hand-written graph file (copies the catalog, drifts; anti-goal).

### How it's drawn — **Pat picked Cytoscape.js**

Pat raised that server-drawn SVG needs upkeep, and suggested caching or a dynamic graph.
(Note: a server-drawn SVG would be rendered from live catalog data on each request, so no
SVG files are kept, nothing goes stale, and a one-hop neighbourhood is cheap enough to need no
cache. The upkeep is the layout and drawing code itself, which is real.) Either way, the dynamic
route is: the server sends the neighbourhood as JSON and the browser draws it.

The spike built both libraries on the real data, sharing everything except the drawing:

| | Cytoscape.js | D3 |
|---|---|---|
| Model | A graph library: nodes, edges, selectors, tap events | A drawing toolkit: you build the graph yourself in SVG |
| Code in spike | ~70 lines | ~120 lines, and the spike hit two D3 data-join bugs (stale link endpoints, style leaks) |
| Layout | Own ring layout (`preset`) is calm and tidy; its built-in `concentric` zoomed out badly | Force + radial is livelier but overlaps labels and moves things around |
| Touch / pan / pinch | Built in (tablets, phones) | Write it yourself (`d3-zoom`) |
| Styling | Its own stylesheet; does not use the site's CSS | Plain SVG in the page: the site's CSS applies |
| Accessibility | Canvas: invisible to screen readers and keyboards | SVG elements can take focus, `aria` labels and titles |
| Size | ~430 KB minified (~120 KB gzipped), one file | Full ~280 KB; just the modules needed ~60 KB |

**Recommendation: Cytoscape.js with the spike's ring layout** (focus centred, neighbours evenly
on one ring, grouped by kind). It is less code, has fewer ways to go wrong, and handles touch,
which matters for children on tablets. Its accessibility gap is closed by rendering, under the
graph, a plain list of the same links ("Pipevine Swallowtail — larva eats — California Pipevine",
each a link to `/?focus=…`). That list also works with no JavaScript. Pick D3 instead if drawing
the graph in the site's own CSS and making it keyboard-navigable inside the graph matter more
than build effort.

The library is **vendored** under `static/js/vendor/cytoscape/` (minified file + LICENSE), like
3Dmol and htmx, so the page loads nothing from a third party at runtime. The CSP
(`SecurityHeadersWebMvcTest`) pins `connect-src 'self'`, which the graph's own `/graph` fetches satisfy.

## Settled after the builder check (my calls; Pat may overrule)

- **The armour loop is in this round.** It is the graph's punchline. `StageChemistryRole` gains
  `List<CompoundName> compounds`, and the test data names the acids on all four swallowtail
  stages. This includes the rdbms side: `insects.sql`, `InsectLifeStageDbo` / mapper, and the
  rdbms contract test. It draws **one link per species and compound**, not one per stage. Its why
  is built from the four-level `description`s of the stages that name the compound: the egg,
  larva, pupa and adult descriptions already tell the armour story at every depth. So
  `StageChemistryRole` gets no `Description` of its own. The single-level `notes` stay as they are.
- **A focused compound shows its own description, or "not written yet at this depth".** The
  constituent text appears only as the why on the plant → compound link. There is no `from` in
  the URL, so the URL contract stays `/?focus=<domain>/<slug>`.
- **Garden programs belong to plants.** `PlantProgram` lives in `plants-api`
  (`com.naturalist.plants.management`), so these are a plants-owned node kind: plants
  `DomainId`, `/plants/programs/<slug>` URLs, and node ids under `plants/`. The garden domain
  contributes no links this round. "Planting — planted in — zone" is a later step.
- So this round the link providers are **insects** (host plants, nectar sources, armour) and
  **plants** (makes, protected by). Chemistry contributes node data only.

## Decided

- Graph centred on one thing, one hop; starts at the Pipevine Swallowtail (Pat).
- Nodes: insect species, plant species, compounds, garden programs (Pat approved).
- Click a circle to re-centre plus a side panel with its description at the chosen depth and
  "Open the full page"; click a line to read its why (Pat approved).
- Depth switch with four settings (Pat approved). **My call:** default "Relationships"; the
  choice is remembered in the browser (`localStorage`) and is not tied to an account yet.
- The home page copy above (Pat's wording, polished together).
- Don't name iNaturalist (Pat).

## Left to the builder

- Names of the port, query, link-label type and JSON endpoint (no "Service" suffix; Command /
  Query naming). The endpoint is public, like the home page (`SecurityConfiguration` permits `/`).
- How link labels are typed (an enum per relation kind is likely: `LARVA_EATS`,
  `ADULT_NECTAR`, `MAKES`, `PROTECTED_BY`, `STORES_AS_ARMOUR`), and their display text.
- Whether the first neighbourhood is embedded in the page (`<script type="application/json">`,
  which the CSP allows) or fetched.
- Paging: one-hop neighbourhoods are input-bounded (the paging contract allows this), but the
  builder confirms the largest real neighbourhood stays readable on one ring.
- The N+1 gates: collecting the neighbourhood must batch per domain, not select per link.
- Observability per `docs/observability-standards.md`: a provider failing leaves its links out
  and is noticed, as `ReferenceRouting.invokeQuietly` does today.
- Tests: contract tests for each domain's link provider against the in-memory and rdbms
  adapters; a console slice test for the endpoint; `PackagedJarIT` still passes.
