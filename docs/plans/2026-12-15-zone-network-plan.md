# A zone's plant–visitor network — implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A naturalist opens a zone's plant–visitor network built from their own sightings, with the catalogue
alongside, and selects any plant or visitor to see the home relationship graph scoped to that zone.

**Architecture:** Ecology gains two zone-scoped reads (an aggregate of participants and interacting pairs, and a
page of the sightings behind one pair), served by the in-memory and rdbms adapters against one contract.
`RelationshipGraph` gains public `touching` and `describe` methods. `ecology-console` assembles the network (sides,
truncation, catalogue layer) and serves it at `/journal/zones/{zone}/network`. `GraphController` and the home page
take an optional `zone` and add the viewer's own counts as an overlay.

**Tech Stack:** Java 25 records, Spring MVC 7, JTE, MyBatis on Postgres, Cytoscape.js (already vendored), JUnit 5,
AssertJ.

**Spec:** [`docs/plans/2026-12-15-zone-network-design.md`](2026-12-15-zone-network-design.md), approved by Pat on
2026-12-15. Read it before any task.

## Global Constraints

- Follow `CLAUDE.md`, `domains/CLAUDE.md` and `docs/observability-standards.md`. Insects is the reference domain
  for patterns.
- Spell out every type (no `var`) and write every import (no star imports). Name classes Command, Query or
  Transaction, never Service.
- Check arguments through the Observer (`observer.arguments(...)` / `forMethod` only when the method observes
  twice or more). Every throw is observed first. A stored row that fails its rules is skipped and counted at WARN.
- Use typed ids only: `ZoneId`, `SightingId`, `NaturalistName`, `EntityRef`. Never a raw `UUID` or `String` across
  a boundary.
- Every read is scoped to `observedBy = viewer`. Another naturalist's sightings never count, on any zone.
- A zone is visible when `ZoneInfo.visibleTo(viewer)` holds. Otherwise the answer is 404, observed at INFO.
- Paging contract: the pair read takes `PageRequest` (console pages use `PageRequest.console`). The aggregate is
  input-bounded by one zone.
- N+1 gates: each read is one grouped select per table, never a select per pair or per node.
- Board limits: **20 plants and 20 visitors**, by sightings, then label. "Not seen here yet" shows at most
  **3 per board node and 12 in total**, those with a `why` first. Line width is `min(2 + 2 × (sightings − 1), 8)` px.
- Copy says "seen", never "prefers" or "relationship".
- Worktree builds: pass `-Dmaven.repo.local=<worktree>/temp/m2` to every Maven run.
- Builders never `git checkout` or `git restore` a file outside their task.
- Changing the fixture changes the standing test DB. Reseed **ecology only**
  (`java -jar apps/test-db-seeder/target/test-db-seeder-1.0.0-SNAPSHOT-jar-with-dependencies.jar ecology`), with an
  md5 checksum of every table before and after. Only ecology tables may differ.
- Commits end with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Commit on the feature branch only.
  Nothing is merged or pushed without Pat.
- Start this plan after `sighting-identify-sdd` merges, or rebase onto it. That session edits `ecology-console`.

## Review Focus

1. **Another naturalist's sighting in a shared zone.** Delia's honey bee on borage in Patrick's shared `backyard`
   never adds to Patrick's counts, and Patrick never sees it. Pinned in Task 1 (contract) and Task 6 (page).
2. **The same pair recorded in both directions** ("bee collecting nectar from borage" and "borage … bee", or two
   interactions between the same pair in one sighting). Expected: one line, counted once per sighting. Pinned in
   Task 1.
3. **A zone id on `/graph` or `/` for a visitor, or for a zone the viewer cannot see.** Expected: today's public
   graph, unchanged, with no counts and no leak. Pinned in Task 7.
4. **An interaction with a non-organism end** (`GROWS_IN` to a soil, a compound). Expected: no line; the other end
   is listed under "also recorded". Pinned in Task 5.
5. **A participant the catalogue no longer knows** (`describe` returns nothing for it). Expected: it is still
   drawn, dashed, labelled from its ref. The board does not drop it. Pinned in Task 5.

---

### Task 1: Zone reads in the ecology api, the in-memory adapter and the contract

**Files:**
- Create: `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/ZoneSightings.java`
- Create: `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/ParticipantSeen.java`
- Create: `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/PairSeen.java`
- Modify: `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/JournalRepository.java` (`SightingRepository`)
- Modify: `domains/ecology/ecology-repository-test/src/main/java/com/naturalist/ecology/journal/EcologySightingRepositoryMock.java`
- Modify: `domains/ecology/ecology-repository-test/src/main/java/com/naturalist/ecology/journal/EcologySightingRepositoryTest.java`
- Modify: the ecology sighting fixture JSON beside `EcologySightingTestEntitySource` (resources of `ecology-repository-test`)

**Interfaces:**
- Produces:
  - `record ParticipantSeen(EntityRef ref, Integer sightings) implements ValueObject`. `sightings` is at least 1.
  - `record PairSeen(EntityRef first, EntityRef second, Map<InteractionKind, Integer> kinds, Integer sightings) implements ValueObject`.
    It is unordered: `first` sorts before `second` by `domain`, then `rank`, then `name`, and the invariant
    `pairOrdered` checks it. `kinds` counts distinct sightings per kind, and is not empty. `sightings` counts
    distinct sightings with any interaction between the two.
  - `record ZoneSightings(ZoneId zone, List<ParticipantSeen> participants, List<PairSeen> pairs) implements ReadModel`.
  - `ZoneSightings SightingRepository.summaryOfZone(NaturalistName observedBy, ZoneId zone)`
  - `Page<Sighting> SightingRepository.getByNaturalistZoneAndPair(NaturalistName observedBy, ZoneId zone, EntityRef first, EntityRef second, PageRequest request)`.
    It returns sightings with an interaction between the two refs in either direction, newest first.

- [ ] **Step 1: Extend the fixture.** Add sightings in the `backyard` zone, using refs already in
  `EcologyFixtureRefs`, so that existing participant assertions keep holding:
  - Patrick, three sightings:
    - S1: honey bee `NECTAR_FROM` borage;
    - S2: borage `VISITS` honey bee (the reverse direction), plus honey bee `POLLEN_FROM` borage in the same
      sighting;
    - S3: the swallowtail alone, no interaction.
  - Delia, one sighting: honey bee `NECTAR_FROM` borage in `backyard`.
  - Patrick, one sighting in a different zone: honey bee `NECTAR_FROM` borage.

  Run the existing ecology repository-test and core tests. Fix any assertion that counted Patrick's sightings by
  number, by adjusting the expected numbers, never by removing an assertion.
- [ ] **Step 2: Write the failing contract tests** in `EcologySightingRepositoryTest`:
  - `summaryOfZone_countsOnlyTheViewersSightingsInThatZone`: for Patrick in `backyard`, participants are honey
    bee 2, borage 2 and swallowtail 1. There is exactly one pair, (borage, honey bee) in sorted order, with
    `sightings` 2 and `kinds` {`NECTAR_FROM`: 1, `VISITS`: 1, `POLLEN_FROM`: 1}.
  - `summaryOfZone_otherNaturalist`: Delia in `backyard` gets honey bee 1, borage 1, and one pair with
    `sightings` 1.
  - `summaryOfZone_emptyZone`: a zone with no sightings gives empty lists, not an exception.
  - `summaryOfZone_nullArguments_refused`: the messages name `observedBy` and `zone`.
  - `getByNaturalistZoneAndPair_bothDirections_newestFirst`: Patrick, `backyard`, (honey bee, borage) and
    (borage, honey bee) both return [S2, S1].
  - `getByNaturalistZoneAndPair_nullArguments_refused`
- [ ] **Step 3: Run them and see them fail.**
  `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/ecology/ecology-repository-test test -Dtest=EcologySightingRepositoryMockTest`.
  Expected: compilation failure on `summaryOfZone`.
- [ ] **Step 4: Add the records, the two repository methods and the mock implementation.** The mock follows
  `participantsOf`: validate arguments with `throwWhenInvalid`, and skip and count invalid stored sightings at
  WARN.
- [ ] **Step 5: Run the mock test.** Expected: all pass.
- [ ] **Step 6: Commit** with the message "Journal reads one zone: who was seen and which pairs interacted, the
  viewer's own sightings only".

### Task 2: The rdbms adapter for both zone reads

**Files:**
- Modify: `domains/ecology/ecology-repository-rdbms/src/main/java/com/naturalist/ecology/journal/EcologySightingMapper.java`
- Modify: `domains/ecology/ecology-repository-rdbms/src/main/java/com/naturalist/ecology/journal/EcologySightingEntityRepositoryRdbms.java`
- Create: `domains/ecology/ecology-repository-rdbms/src/main/java/com/naturalist/ecology/journal/EcologyZoneCountDbo.java`
  (one participant count row) and `EcologyZonePairDbo.java` (one subject, kind, object, count row)
- Modify: `domains/ecology/ecology-repository-rdbms/src/main/resources/schema/ecology.sql` (an index only)
- Test: `EcologySightingEntityRepositoryRdbmsIT` (it already runs the contract)

**Interfaces:**
- Consumes: Task 1's records and repository methods.

- [ ] **Step 1: Reseed ecology** (see Global Constraints), and run `EcologySightingEntityRepositoryRdbmsIT`.
  Expected: the new contract tests fail with `UnsupportedOperationException` or a compile error.
- [ ] **Step 2: Add two grouped selects to the mapper.**
  - `selectZoneParticipantCounts(observedBy, zoneId)`: `sighting_participant` joined to `sighting`, where
    `observed_by` and `zone_id` match, grouped by the three subject columns, with
    `count(DISTINCT sighting_id)`.
  - `selectZoneInteractions(observedBy, zoneId)`: `SELECT DISTINCT` sighting id, subject, kind and object from
    `sighting_interaction` joined the same way. Its rows are bounded by the interactions recorded in one zone.

  Add `CREATE INDEX sighting_naturalist_zone_idx ON sighting (observed_by, zone_id);`.
- [ ] **Step 3: Implement `summaryOfZone`.** Fold the interaction rows into unordered pairs in Java: a pair's
  `sightings` is its distinct sighting ids, and each kind counts its distinct sighting ids. The mock does the same
  fold, so put it in one package-private helper beside the mock if both modules can reach it, else duplicate it.
  Rows that fail `EntityRef` or `InteractionKind` parsing are skipped and counted at WARN.
- [ ] **Step 4: Implement `getByNaturalistZoneAndPair`** with the existing `LIMIT n+1` paging pattern
  (`EcologyPages`). Load the participants and interactions of the returned page with the existing batched loads.
- [ ] **Step 5: Run the IT and `EcologySchemaDriftIT`.** Expected: all pass. Then checksum the standing DB again:
  only ecology tables differ from the snapshot taken before the reseed.
- [ ] **Step 6: Commit:** "Zone reads in Postgres: one grouped select per table".

### Task 3: The zone reads on `JournalQuery`

**Files:**
- Modify: `domains/ecology/ecology-api/src/main/java/com/naturalist/ecology/journal/JournalQuery.java` (`SightingQuery`)
- Modify: `domains/ecology/ecology-core/src/main/java/com/naturalist/ecology/journal/EcologySightingQueryImpl.java`
- Test: `domains/ecology/ecology-core/src/test/java/com/naturalist/ecology/journal/EcologySightingQueryImplTest.java`

**Interfaces:**
- Produces:
  - `ZoneSightings SightingQuery.inZone(NaturalistName observedBy, ZoneId zone)`
  - `Page<Sighting> SightingQuery.inZoneForPair(NaturalistName observedBy, ZoneId zone, EntityRef first, EntityRef second, PageRequest request)`

- [ ] **Step 1: Write the failing tests:**
  - `inZone_delegatesAndKeepsOnlyTheViewersSightings`, with the same expectations as Task 1's first test;
  - `inZoneForPair_pages`, with `PageRequest` size 1 giving [S2] and `hasNext` true;
  - null-argument refusals.
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement** by delegating to the repository, as `participantsOf` does.
- [ ] **Step 4: Run them; they pass.** Also run the N+1 gate, which runs with the core tests.
- [ ] **Step 5: Commit:** "JournalQuery answers what was seen in one zone".

### Task 4: `RelationshipGraph.touching` and `describe`

**Files:**
- Modify: `kernels/catalog/src/main/java/com/naturalist/catalog/RelationshipGraph.java`
- Create: `kernels/catalog/src/main/java/com/naturalist/catalog/Surroundings.java`
- Test: `kernels/catalog/src/test/java/com/naturalist/catalog/RelationshipGraphTest.java`

**Interfaces:**
- Produces:
  - `record Surroundings(List<GraphNode> nodes, List<Relation> relations) implements ReadModel`. Its `nodes`
    cover both ends of every relation.
  - `Surroundings RelationshipGraph.touching(Set<EntityRef> refs)`: every provider's relations touching any of
    `refs`, keeping an inherited relation only when its `from` is in `refs`. Relations are deduplicated on
    (from, label, to). Each provider is called once.
  - `Map<EntityRef, NodeSummary> RelationshipGraph.describe(Set<EntityRef> refs)`: today's private
    `describeAll`, made public. It calls each domain's provider once.

- [ ] **Step 1: Write the failing tests:**
  - `touching_returnsRelationsAndBothEndsDescribed`;
  - `touching_dropsInheritedRelationsNotStartingInTheSet`;
  - `touching_callsEachProviderOnce` (a counting fake provider);
  - `touching_throwingProviderIsLeftOutAndCounted`;
  - `describe_unknownRefIsAbsent`;
  - null and empty-set handling: an empty set returns empty, a null set is refused.
- [ ] **Step 2: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl kernels/catalog test`. Expected: compilation failure.
- [ ] **Step 3: Implement.** Reuse `relationsFrom` and `describeAll`. `around` keeps its behaviour, and its
  existing tests still pass.
- [ ] **Step 4: Run them; they pass.** This is a kernel change, so run `mvn -Dmaven.repo.local=$PWD/temp/m2 install -DskipTests`
  before any module that uses it.
- [ ] **Step 5: Commit:** "The relationship graph answers for a set of entries, not only one focus".

### Task 5: Assembling the network

**Files:**
- Create: `domains/ecology/ecology-console/src/main/java/com/naturalist/ecology/console/NetworkSides.java`
- Create: `domains/ecology/ecology-console/src/main/java/com/naturalist/ecology/console/ZoneNetwork.java`
- Test: `domains/ecology/ecology-console/src/test/java/com/naturalist/ecology/console/ZoneNetworkTest.java`

**Interfaces:**
- Consumes: `ZoneSightings` (Task 1), `Surroundings` and `describe` (Task 4).
- Produces:
  - `enum NetworkSide { PLANT, VISITOR, ALSO_RECORDED }`.
  - `NetworkSides.sideOf(DomainId) -> NetworkSide`: `plants` is PLANT; `insects` and `arachnids` are VISITOR;
    `chemistry` and `soil` are ALSO_RECORDED. Any other domain is ALSO_RECORDED and counted at WARN as
    `unlistedDomain`, the signal that a new organism domain needs adding.
  - `ZoneNetwork.of(ZoneSightings seen, Surroundings catalogue, Map<EntityRef, NodeSummary> summaries, EntityRefLinker linker, boolean showAll) -> ZoneNetwork`.
  - `record ZoneNetwork(List<Node> plants, List<Node> visitors, List<Line> lines, List<Node> notSeenHereYet, List<Node> alsoSuggested, List<Node> alsoRecorded, Integer hiddenPlants, Integer hiddenVisitors)`
    - `Node(String id, String label, @Nullable String scientificName, Integer sightings, boolean known, @Nullable String url)`.
    - `Line(String from, String to, Source source, Integer sightings, Map<String, Integer> kinds, @Nullable Description why, @Nullable String inherited, boolean arc)`.
    - `enum Source { SEEN, CATALOGUE, INHERITED }`.
    - `id` is `domain/slug`, the home graph's node id.

- [ ] **Step 1: Write the failing tests**, built from hand-made `ZoneSightings` and `Surroundings`:
  - `sidesSplitByDomain`;
  - `sortedBySightingsThenLabel`;
  - `topTwentyPerSide_restCountedHidden`: 25 plants give 20 plants and `hiddenPlants` 5. With `showAll`, all 25
    and `hiddenPlants` 0.
  - `seenPairBecomesOneSeenLine_withKinds`;
  - `visitorPreysOnVisitor_isAnArc`;
  - `catalogueLineBetweenBoardNodes_isCatalogue` and `inheritedLine_isInherited_namesItsOwner`;
  - `catalogueNeighbourOffTheBoard_isNotSeenHereYet_capped`: one plant with 5 catalogue neighbours gives 3, those
    with a `why` first; across 6 plants the total stays at most 12; the overflow goes to `alsoSuggested`.
  - `soilEnd_noLine_otherEndAlsoRecorded` (Review Focus 4).
  - `unknownParticipant_drawnDashedFromItsRef` (Review Focus 5): `known` is false, and the label comes from the
    ref name.
  - `emptyZone_emptyNetwork`.
- [ ] **Step 2: Run them; they fail** to compile.
- [ ] **Step 3: Implement.** `ZoneNetwork.of` is a pure function: there is no I/O, and every read happens in the
  controller.
- [ ] **Step 4: Run them; they pass.**
- [ ] **Step 5: Commit:** "A zone's network: plants and visitors, your lines and the catalogue's".

### Task 6: The network page

**Files:**
- Create: `domains/ecology/ecology-console/src/main/java/com/naturalist/ecology/console/ZoneNetworkController.java`
- Create: `domains/ecology/ecology-console/src/main/jte/ecology/zoneNetwork.jte` and `zoneNetworkPair.jte` (the why
  panel fragment)
- Create: `apps/management-console/src/main/resources/static/js/zone-network.js`
- Modify: `domains/zone/zone-console/src/main/jte/...` (the zone page template that `ZonesController.zonePage`
  renders): add a "Who visits what" link to `/journal/zones/{zone}/network`
- Test: `domains/ecology/ecology-console/src/test/java/com/naturalist/ecology/console/ZoneNetworkControllerWebMvcTest.java`

**Interfaces:**
- Consumes: Tasks 3, 4 and 5, plus `ZoneQuery.info()` for visibility. The viewer comes from the request attribute
  `naturalist.currentNaturalistName`, as `JournalController.currentNaturalist` reads it.
- Produces:
  - `GET /journal/zones/{zone}/network[?all=true]` renders the HTML page. The network JSON is embedded as
    `<script type="application/json" id="zone-network-data">`, and the same pairs appear as a text list.
  - `GET /journal/zones/{zone}/network/pair?first=<domain/slug>&second=<domain/slug>&page=N` renders the why-panel
    fragment. It shows the kinds with their counts, then the sightings with their dates linking to
    `/journal/sightings/{id}`, then a "Catalogue" section with each catalogue relation's label and its why at the
    "Relationships" depth.

- [ ] **Step 1: Write the failing slice tests:**
  - `signedOut_redirectsToLogin`;
  - `zoneNotVisible_404` (a private zone of Delia's, viewed by Patrick);
  - `unknownZone_404`;
  - `ownZone_rendersPlantsVisitorsAndTextList`;
  - `sharedZone_showsOnlyViewersSightings` (Review Focus 1: Delia viewing Patrick's shared `backyard` sees count 1);
  - `pair_listsKindsSightingsAndCatalogue`;
  - `pair_malformedRef_404`;
  - `emptyZone_invitesASighting` (the page links to `/journal/sightings/new?zone={zone}`);
  - `truncated_offersShowAll`.
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement the controller and templates.** A refused zone or ref is observed at INFO and answered
  with 404. `zone-network.js` draws with Cytoscape `preset` positions:
  - plants at x = 120, visitors at x = 560, both columns spaced 56 px from y = 40;
  - arcs as `unbundled-bezier` edges;
  - line styles: `SEEN` teal solid, sized by the width rule; `CATALOGUE` grey solid; `INHERITED` grey dotted;
    not-seen-here-yet nodes dashed;
  - a toggle that hides the catalogue layer;
  - clicking a line loads the pair fragment with htmx into the side panel;
  - clicking a node goes to `/?focus={id}&zone={zone}`.
- [ ] **Step 4: Run them; they pass.** Also run `JournalTemplateTest` and `PackagedJarIT` (management-console).
- [ ] **Step 5: Commit:** "A zone's page opens its plant–visitor network".

### Task 7: The species graph scoped to a zone (server)

**Files:**
- Modify: `apps/management-console/src/main/java/com/naturalist/console/graph/GraphView.java`
- Modify: `apps/management-console/src/main/java/com/naturalist/console/graph/GraphController.java`
- Modify: `apps/management-console/src/main/java/com/naturalist/console/HomeController.java` and `src/main/jte/home.jte`
- Create: `apps/management-console/src/main/java/com/naturalist/console/graph/ZoneOverlay.java`
- Test: `GraphControllerWebMvcTest`, `GraphViewTest`, `HomeGraphWebMvcTest`

**Interfaces:**
- Consumes: `JournalQuery.sightings().inZone` (Task 3), `RelationshipGraph.describe` (Task 4), and `ZoneQuery`.
- Produces:
  - `GraphView` gains `@Nullable Zone zone`, with `record Zone(String id, String name)`. `Node` gains
    `@Nullable Integer seenHere`, which is null when there's no overlay and 0 when the node was not seen. `Link`
    gains `@Nullable Integer seen`, the viewer's sightings of that pair in the zone. A link from `inZone` that the
    catalogue lacks is added with `label` "seen here" and its `kinds` joined into `why`'s text.
  - `ZoneOverlay.apply(GraphView, ZoneSightings, Map<EntityRef, NodeSummary> partners) -> GraphView`. It is pure.
    Partners are the far ends of the focus's pairs that are not in the neighbourhood, described in one
    `describe` call.
  - `GET /graph?focus=…&zone=<ZoneId>` and `GET /?focus=…&zone=…`: the overlay applies only when a viewer is signed
    in, the zone parses, and `ZoneInfo.visibleTo(viewer)` holds. Otherwise the answer is exactly today's JSON and
    page, observed at INFO.

- [ ] **Step 1: Write the failing tests:**
  - `graph_zoneForVisitor_ignored_sameJsonAsWithout` (Review Focus 3);
  - `graph_zoneNotVisible_ignored`;
  - `graph_zoneMalformed_ignored`;
  - `graph_ownZone_countsOnFocusLinks_seenHereOnNodes`;
  - `graph_seenPairNotInCatalogue_addedAsSeenHere`;
  - `home_validZone_passesZoneToScript` (`data-zone` on the graph element);
  - `graphView_withoutOverlay_jsonUnchanged`, a snapshot of the anonymous JSON.
- [ ] **Step 2: Run them; they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl apps/management-console verify`. Expected: green,
  `PackagedJarIT` included.
- [ ] **Step 5: Commit:** "The relationship graph can be scoped to one of your zones".

### Task 8: The species graph scoped to a zone (drawing)

**Files:**
- Modify: `apps/management-console/src/main/resources/static/js/relationship-graph.js`
- Modify: `apps/management-console/src/main/jte/home.jte` (the zone chip)

**Interfaces:**
- Consumes: Task 7's JSON fields and `data-zone`.

- [ ] **Step 1: Implement** in `relationship-graph.js`:
  - with `data-zone`, every fetch passes `&zone=`;
  - links with `seen` are teal and sized by the width rule;
  - nodes with `seenHere` 0 are drawn at 35% opacity, not hidden;
  - the why panel adds "Seen here N times";
  - re-centring keeps the zone in the URL (`history.pushState`).

  The chip "Front yard meadow ×" links to `/?focus={current}`, clearing the scope.
- [ ] **Step 2: Check in a browser** against the Docker stack after `docker compose up --build -d`:
  - signed in, open `/journal/zones/{backyard}/network` and click Borage;
  - the graph opens on Borage with your counts, and unseen neighbours fade;
  - clicking the chip clears the scope;
  - signed out, the same URL shows the plain graph.

  Take a screenshot of each state.
- [ ] **Step 3: Commit:** "Your counts and the zone's faded strangers on the species graph".

### Task 9: Gates

- [ ] **Step 1: Build and test the changed modules.**
  `mvn -Dmaven.repo.local=$PWD/temp/m2 install -DskipTests`, then
  `mvn -Dmaven.repo.local=$PWD/temp/m2 verify -pl kernels/catalog,domains/ecology/ecology-api,domains/ecology/ecology-core,domains/ecology/ecology-repository-test,domains/ecology/ecology-repository-rdbms,domains/ecology/ecology-console,domains/zone/zone-console,apps/management-console -amd`.
  Expected: BUILD SUCCESS. `kernels/catalog` changed, so the full reactor is acceptable.
- [ ] **Step 2: Run** `mvn -Dmaven.repo.local=$PWD/temp/m2 rewrite:run` (no `-q`). Keep its fixes, and resolve
  every `/*~~` marker by hand.
- [ ] **Step 3: Run the credential grep** from `CLAUDE.md`. Expected: no output.
- [ ] **Step 4: Run the observability review.** Do this only after every build has finished. Dispatch
  `observability-reviewer` with this checkout, `base: main`, and the pin from
  `git diff main -- '*/src/main/java/*' | git hash-object --stdin`. Fix the main section until it reports
  `No findings`. Report the "Existing code" rows to Pat, and don't fix them.
- [ ] **Step 5: Check `CLAUDE.md`'s DAG.** `ecology-console` already lists `catalog` and `zone-api`, so it needs
  no change unless a task added a dependency. Commit any gate fixes.
