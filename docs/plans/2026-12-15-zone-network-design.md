# A zone's plant–visitor network — design

**Date:** 2026-12-15
**Status:** Design, awaiting Pat's approval
**Builds on:** the relationship graph ([design](2026-12-13-relationship-graph-design.md)), the ecology journal
([design](2026-12-13-ecology-domain-design.md)) and zones with an id and an owner
([design](2026-12-14-zone-ownership-design.md)).

## Intent

Pat wants to see what goes on in one place: "a graph for a given zone would be very informative. For my
front yard meadow there may be many interactions." The home graph shows what the catalogue says about one
species, everywhere. This shows what **you have seen in one zone**: which visitor came to which plant, and how
often, with the catalogue alongside to explain it and to suggest what to watch for.

## Pat's decisions (2026-12-15)

- **Option B first: a plant–visitor network for a zone.** Plants in one column, visitors in the other, a line
  for every pair you have seen interact there, its width the number of sightings. (Mockups compared a zone web,
  this network, and a species graph scoped to the zone.)
- **Selecting a plant or visitor opens option C:** the existing relationship graph centred on it, scoped to
  the zone.
- **Each viewer sees only their own sightings**, on any zone they can see: their own, and zones shared with
  everyone (`ZoneInfo.visibleTo`: owner or `ZoneSharing.EVERYONE`; there is no per-naturalist sharing). Sightings
  stay private to the naturalist who recorded them; nothing here shares a sighting.
- EOL, TraitBank and the rank data should help build the links where they can (see "Sources").

## Goals

- From a zone's page, a naturalist who can see the zone opens its network.
- **The network** draws every participant of the viewer's sightings in that zone:
  - **Plants** (participants in the `plants` domain) in the left column, **visitors** (every other organism
    domain: insects, arachnids, …) in the right.
  - **A line** for each plant–visitor pair that appears in an `Interaction` of those sightings, in either
    direction. Width grows with the number of distinct sightings behind it.
  - **Visitor–visitor interactions** (a crab spider preying on a honey bee) are arcs along the visitor column.
    Plant–plant ones (a dodder on a host) are arcs along the plant column.
  - **A participant seen with no interaction** is drawn, unlinked, so the board shows everything seen there.
  - Participants keep the rank you recorded: "a bee" (Apoidea) is its own node, not rolled into a species.
- **A why panel** opens on a line. In one section it lists the interaction kinds ("collecting nectar from", "eating"), with a
  count each, and the sightings behind them with their dates, each linking to its journal entry. The catalogue's links for the pair, with their four-level why, are a
  separate section: journal kinds and catalogue labels are different vocabularies and are not merged.
- **A catalogue layer**, on by default and switched off with one toggle, adds:
  - the catalogue's links **between nodes already on the board**, drawn grey; links inherited from a genus
    or family are dotted and say so ("inherited from Syrphidae");
  - catalogue neighbours of board nodes that you have **not seen in this zone**, drawn dashed and labelled
    "not seen here yet" (anise swallowtail larvae eat dill: watch for them).
- **Selecting a node opens C**: `/?focus=<domain>/<slug>&zone=<ZoneId>`. The home graph centred on it, plus:
  - your interactions with its neighbours in this zone, as solid counted lines, including pairs the catalogue
    does not link;
  - neighbours never seen in this zone faded, not hidden.
- **Words say "seen", never "prefers" or "relationship".** This is evidence, not an asserted relationship.
  Asserting one, and the curator review to share it, remain project 2.
- A plain list under the network gives the same pairs as text links, for screen readers and no-JavaScript,
  like the home graph's list.

## Non-goals

- Other naturalists' sightings, on any zone (Pat's decision).
- TraitBank suggestions in this round (see "Sources").
- Option A (the zone web), stakeouts as lines, conditions, patterns or time on the network.
- A zone drawn as a node. The zone is the **scope** of the picture, never a circle in it, so the ecology
  design's anti-goal ("zones and weather drawn as graph nodes") holds.
- Rolling ranks up (a pattern for *Bombus* counting *Bombus vosnesenskii*).

## Anti-goals

- A line without a sighting behind it, drawn as if it were yours. Catalogue lines are styled apart, always.
- A zone id in a URL that shows anything to someone who cannot see that zone.
- A hairball: the network must stay readable for a meadow with 40 species.

## Sources

| Layer | From | Styled | This round |
|---|---|---|---|
| Your sightings | the viewer's `Sighting`s in the zone, their `Interaction`s | solid, width by count | yes |
| Catalogue | `RelationshipGraph` providers (insects, plants, chemistry, arachnids) | grey; dotted when inherited | yes |
| Not seen here yet | catalogue links from a board node to a node not on the board | dashed node | yes |
| TraitBank | GloBI interaction records on the species' EOL pages | dashed purple, "suggested" | later |

**TraitBank waits** until catalogue species carry their EOL page id. Today only clades do. The identification
branch (`claude/identification-rethink-894abe`) names new ranks from EOL's tree, which is the first step.
When it lands, a suggestion carries its record's licence and citation (CC0 and CC-BY only, per the traits
design). A suggestion never becomes a solid line on its own: the naturalist confirms it by attaching a sighting
or stakeout.

## Approach (my calls; Pat may overrule)

- **The network belongs to ecology.** Its data is the journal's, so it lives in `ecology-console` at
  `/journal/zones/{zone}/network`. The zone page links to it. `zone-console` learns nothing about sightings.
- **Visibility:** the zone must be in `ZoneQuery.info().visibleTo(viewer)`, else 404. Sightings are always
  read for the viewer only (`observedBy = viewer`).
- **One aggregated read for the network**, new on `JournalQuery.sightings()` (no zone-scoped read exists yet): for a naturalist and a zone, the
  participants seen and the interacting pairs with their sighting counts and kinds. It is bounded by the
  distinct participants and pairs in one zone (input-bounded under the paging contract), and it returns
  aggregates, not sightings. The why panel pages the sightings behind one pair with a second read
  (`PageRequest`). In rdbms, both are single grouped selects (the N+1 gates apply).
- **The catalogue layer reuses `RelationshipGraph`.** It gains one public method, "the neighbourhood of these
  refs": the relations touching them plus a `NodeSummary` for every node at either end (today's private
  `describeAll`), which the zone network calls once with every board node. The providers already answer
  `relationsTouching(Set<EntityRef>)` in one call each. A provider that fails leaves its links out and is
  counted, as `around` does today.
- **Matching is by exact ref.** A catalogue line joins two board nodes only when its two ends are those refs,
  after the providers' own pass-down (`inheritedFrom`). There is no matching across ranks: "a bee" (Apoidea)
  shows only what Apoidea itself owns.
- **Plant or visitor** is decided by one list in ecology: `plants` is the plant column; `insects` and
  `arachnids` are visitors; any other domain goes under "also recorded". Adding an organism domain (microbes,
  worms) is one line there, with a test that fails when a participant's domain is on neither list.
- **Readability: the board shows the 20 plants and 20 visitors with the most sightings.** The read returns
  everything with a `truncated` count; "Show all N" redraws the full board. The why panel and the text list
  always cover every pair.
- **"Not seen here yet" is capped** at 3 per board node and 12 in total, those with a `why` first. The rest go
  in a "The catalogue also suggests" list under the network, so a well-catalogued plant like dill cannot
  swamp the board.
- **C composes in `GraphController`** (the app is the composition root). With a `zone` parameter and a
  signed-in viewer who can see that zone, it adds an ecology overlay to `around(focus)`: the viewer's
  interaction counts between the focus and anything in this zone, and which neighbours were seen there.
  Without both, it returns today's public graph, and the parameter is ignored. The viewer comes from the
  signed-in principal, as the journal pages get it. `HomeController` passes a valid `zone` on to
  `relationship-graph.js`, which calls `/graph?focus=…&zone=…`. The overlay is an optional addition to
  `GraphView` (per-edge counts, a seen-here flag per node), so the anonymous JSON is unchanged, and
  `relationship-graph.js` draws it: solid counted lines, faded unseen neighbours, and a "Front yard meadow"
  chip that clears the scope. `RelationshipGraph` gains no
  viewer this round; project 2 can fold this overlay into it.
- **Drawing:** the network is laid out on the server as columns (plants and visitors sorted by number of
  sightings, then name) and drawn with Cytoscape.js `preset` positions, the library the home graph already
  vendors. Arcs for same-column interactions are curved edges.
- **Observability** per `docs/observability-standards.md`: a zone the viewer cannot see is an expected
  refusal at INFO, like the graph's unresolvable focus; a stored interaction whose participant no longer
  resolves is left out and counted at WARN.

## Edge cases the builder must cover

- A zone with sightings but no interactions: the board shows participants only, with no lines.
- A zone with no sightings: an invitation to record one, with a link to the sighting form for this zone.
- A participant in a domain that is neither plants nor an organism domain (a compound, a soil profile): left off
  the board and listed under it ("also recorded: …"). `GROWS_IN` lines to a soil therefore don't draw.
- The same pair seen in both directions ("bee on borage" and "borage visited by bee"): one line, counted once
  per sighting.
- Sub-zones need no work: a sighting with a `subZone` always carries its zone (a `Sighting` invariant).
- A shared zone viewed by a non-owner: their own sightings there only.
- A zone renamed or unshared while the page is open: the next request answers 404 if the viewer lost sight
  of it.

## Left to the builder

- Names of the read, its result type and the endpoint, under Command / Query naming (no "Service").
- Whether the network's JSON is embedded in the page or fetched (the home graph's choice holds either way).
- Line width scale (for example 1 sighting = 2 px, capped at 8 px).
- Tests:
  - contract tests for the aggregated read against the in-memory and rdbms adapters, including another
    naturalist's sightings in the same shared zone, which must not count;
  - a console slice test for the network page and its 404s;
  - a `GraphController` test that `zone` is ignored for a visitor and for a zone the viewer cannot see;
  - `PackagedJarIT` still passes.

## Order

Build after `sighting-identify-sdd` merges, or in a worktree of its own: that session is editing
`ecology-console` now.
