# Ecology domain: the naturalist's log, stories and relationships — design

Status: **draft for Pat's review, 2026-12-13.** Brainstormed with Pat in one session. "Pat:" marks his
decisions; "My call:" marks choices Claude made that Pat may overrule.

Builds on the relationship graph shipped in `b16e4562`
([design](2026-12-13-relationship-graph-design.md)).

## Intent

The home page's relationship graph is curated and read-only: a visitor explores what the catalogue
already says. This work lets naturalists (the people using The Backyard Naturalist) **find relationships
for themselves, record the evidence, tell the story it shows, and build their own graph on top of the
curated one.**

The point is learning science. A child who records "the bees came to the clover once April warmed up"
should learn how a naturalist knows that: from sightings, from looking and finding nothing, from counts
under conditions, and from sources. Pat: "it's very important that we provide a platform for people to
learn science."

## How the graph works today (verified against the code)

- Nothing is stored as an edge. `RelationshipGraph.around(focus)` (`kernels/catalog`) asks every
  `EntityRelations` provider (insects, plants, chemistry) for relations touching the focus, then for
  relations among the neighbours, dedupes, and calls `describe` once per domain. A throwing provider is
  noticed and left out.
- A `Relation` is `(from, label, to, why, inheritedFrom)`: both ends are `EntityRef`s (domain + slug),
  the label is a free string, `why` is a four-level `Description`. **No relation carries a source.**
- `around` takes no viewer: everything shown is public.
- An `OrganismObservation` (`kernels/observation`, used by insects, plants, arachnids) has one `subject`,
  `observedBy`, `observedOn`, notes, optional `GridCell` area and optional vision `Identification`. It
  records presence only and has no visibility setting.
- ADR-022: an `Entity` id (UUIDv7) never crosses a domain boundary by value.

## Pat's decisions

1. **Every naturalist relationship has a source:** a field observation (preferably with a photo) or an
   external reference from a reputable source (UC Davis IPM, for example).
2. **TraitBank is used to the fullest:** its interaction records feed discovery (project 3).
3. **Private by default; shared with everyone after review.** Reviewer: **a curator now** (Pat, the
   existing `ROLE_ADMIN`), **teachers later** (with classrooms).
4. **A sighting can have several participants with roles, plus conditions.** "Bee collecting nectar from
   crimson clover, at this temperature, in this zone."
5. **Things that last are nodes; readings of the moment are conditions.** Bee → clover is one
   relationship and temperature is a condition on it. Clover → soil ("grows in") is a separate
   relationship. Soil is both: a node in "grows in", and a condition on bee → clover, looked up from the
   sighting's zone, so a naturalist can discover that bees favour clover in one soil over another.
6. **Watches, not only sightings:** a naturalist can log "I watched this patch for 10 minutes and saw
   nothing". Without recorded absence, counts can't support a preference.
7. **A naturalist keeps a log; strung together with conditions it shows a story.** The naturalist writes
   the story; the app suggests patterns.
8. **Patterns must be supported by the data.** A pattern the data doesn't show teaches the wrong thing.
   Statistical tests (Student's t-test, a confidence figure) are a later step.
9. **One `ecology` domain** holds the log and the relationships, as two sub-contexts (option 1 below).
10. **The geo-spatial layer for zones and bioregions is its own project**, brainstormed separately.

## Goals

- A naturalist records **sightings** (one or more participants, roles between them, optional photo),
  **watches** (timed looks at a target, including empty ones) and **stories** (their own writing that
  links log entries).
- Each entry shows its **conditions**, looked up from its time and zone, never typed.
- The app suggests **patterns** over the naturalist's own log, each backed by counts and links to the
  entries behind it, and each saying when there is too little to go on.
- Later projects: naturalist **relationships** with sources, curator review, a personal graph layered on
  the curated one, discovery by condition, and TraitBank suggestions.

## Non-goals (this design)

- The geo-spatial layer (bioregion shapes, "recorded near here"). Separate brainstorm; tracker row 21
  (GBIF) is related.
- Classrooms and teacher review.
- Statistical tests.
- Machine-written patterns. The text-generation kernel may later phrase a pattern at four depths, with
  the counts underneath; it never finds the pattern.
- Typing conditions by hand.

## Anti-goals (failure even if it works)

- A pattern, badge or line on the graph that the evidence does not support.
- A shared item that reveals where a child lives: a zone, a property, a grid cell or a photo's location.
- Zones and weather drawn as graph nodes, turning the graph into a hairball.
- Two places to record a sighting for good (see stage 2).
- A relationship or story without a source.

## Approaches

### Where the log lives — Pat picked C (staged), inside one ecology domain

- **A. Add participants to today's observations.** Reuses photos, vision ID and collection pages, but
  watches and stories have no organism domain, a story elsewhere could not point at insect sightings
  without breaking ADR-022, a three-way sighting would be filed under one participant arbitrarily, and the
  record change ripples through three domains.
- **B. A new domain for new records only**, leaving today's observations in place for good. Clean, but a
  naturalist has two places to log a sighting, and stories can't link the old ones.
- **C. The new domain becomes the one home, in stages (picked).** Stage 1 is B. Stage 2 moves insect,
  plant and arachnid observations and their photos in, and points vision ID at it.

### How many domains — Pat picked option 1

- **1. One `ecology` domain with sub-contexts `log` and `relationship` (picked).** Evidence and the
  relationships it supports share a domain, so ADR-022 never applies; follows the codebase's sub-context
  pattern (package-private inside, public across).
- **2. `fieldlog` (evidence) and `ecology` (knowledge) as two domains.** Cross-domain links by natural
  slug, and the shared interaction vocabulary would need its own kernel. Three modules where one does.

## The model

### Sub-context `log` (project 1)

All entries are `Entity` records with UUIDv7 ids, owned by `observedBy: NaturalistName`.

**Participant.** A catalogue entry at any rank, as an `EntityRef` (domain + slug), the same reference the
graph uses. My call: `EntityRef` rather than `RankName`, because participants span domains (an insect and
a plant in one sighting) and the graph already draws `EntityRef`s, including uncatalogued ones as dashed
circles. Stage 2 maps today's `RankName` subjects onto it.

**Interaction kind.** A closed vocabulary in `ecology-api`: an enum such as `NECTAR_FROM`, `POLLEN_FROM`,
`EATS`, `LAYS_EGGS_IN`, `PARASITE_OF`, `PREYS_ON`, `RESTS_ON`, `VISITS`, `GROWS_IN`, each with display text
("collecting nectar from") and, where one exists, the matching Relation Ontology term that TraitBank uses,
so naturalist links and TraitBank suggestions speak the same words. My call: closed, not free text,
because patterns and relationships group by it. The builder settles the list against the predicates the
TraitBank import actually holds.

**Sighting.**
- `participants`: one or more `Participant`s, each optionally with a count and life stage.
- `interactions`: zero or more `(participant, kind, participant)` among them. A sighting of one organism
  has none.
- `observedOn` (`Instant`), optional `zone` (`ZoneName`), optional `area` (`GridCell`), optional notes.
- Photos: zero or more, stored through the existing `ImageStore` and photo sizes (1024 px photo, 640 px
  tile), owned by the sighting.

**Watch.**
- `target`: a `Participant` (usually a plant or patch), optional `zone`, optional `area`.
- `startedOn` and `duration`.
- `found`: zero or more `(participant, kind, count)`. Empty means "watched, saw nothing", and that is
  data.

**Story.** Title, body (the naturalist's own words, plain text), and links to the sightings and watches
it draws on, all the naturalist's own. My call: the body is one level of text, not a four-level
`Description`; four levels are the curators' craft.

**Conditions.** Never stored on an entry; looked up when read, so data recorded later still counts and
nothing drifts. From what exists today:
- Temperature: the nearest `SensorReading.temperatureCelsius` for the entry's zone within a window of
  its time (the builder picks the window, about an hour).
- Precipitation: a `PrecipitationEvent` covering the time, where one exists.
- Soil: the zone's `SoilProfile` (pH and the rest).
An entry without a zone, or a zone without records, shows "no conditions recorded". Lookups are batched
per page of entries (the N+1 gates apply).

**Patterns.** Computed on demand over the naturalist's own log, for one participant or one interaction:
- first and last seen, by date;
- counts grouped by a condition (soil, temperature band, precipitation);
- for watches, the rate: found per 10 minutes watched, grouped the same way.

Each pattern lists the entries behind it and says "too little to go on yet" below a minimum count (the
builder picks it, and it is one named constant so a later statistics step replaces it). Sightings alone
are labelled "where you saw it", never "prefers"; only watch rates may be called a preference.

### Sub-context `relationship` (project 2, outlined)

- A **relationship** is `(from: EntityRef, kind, to: EntityRef)` asserted by a naturalist, with
  **evidence**: their sightings, watches or stories (same domain, so ids are fine) and/or citations by
  `CitationName` (library; cross-domain by name, allowed).
- **Status:** private → submitted → shared, or returned with the curator's note.
- **Review queue** under `/admin/` for `ROLE_ADMIN`.
- **Species-to-species** relationships can be shared. **Species-to-place** ones ("clover grows in my
  zone's soil") stay private; a curator may turn them into a general habitat fact citing the sightings,
  without the place.
- **Shared items show coarse place only** (a bioregion), never the zone, grid cell or photo location.
  Stories follow the same review and the same rule.
- `ecology` becomes an `EntityRelations` provider. `RelationshipGraph.around` gains a viewer, so a
  naturalist sees their private links beside the curated and shared ones, styled apart.
- `Relation` gains a source for every provider. Curated links cite the catalogue entry's citations.
- **Relation kinds (Pat, 2026-12-14).** Each kind of relationship has its own closed vocabulary, owned by
  the domain that understands it, and they are never merged:
  - Ecology's `InteractionKind` covers organism ↔ organism behaviour observed in a sighting.
  - A soil vocabulary (for example `AmendmentEffect`) covers amendment ↔ soil property, such as gypsum
    on a soil profile. Each effect carries a direction, a magnitude and the soil test it came from, and
    soil becomes an `EntityRelations` provider.
  - The insects, plants and chemistry graph labels ("larva eats", "stores as armour") are kinds too.

  `InteractionKind` stays an enum for project 1, while Pat alone defines kinds. With curator review,
  kinds become reviewed reference data: a `RelationKind` `NamedEntity` with a slug, label, domain pair,
  ontology term, four-level description and status. Curators may propose a kind and Pat approves it.
  An entry may use only approved kinds, so patterns stay comparable, and stored rows keep the slug, so
  a rename is a label edit. Make the move before the hosted app holds many entries, because after
  that it is a data migration.

### Project 3 and beyond (outlined)

- **Discovery by condition** across shared evidence.
- **TraitBank suggestions:** interaction records offered for a naturalist to confirm, reject or attach to a
  sighting. Needs catalogue species linked to EOL page ids first (only clades are today).
- **Statistics:** a t-test or confidence figure in place of the minimum-count rule.

### After project 1: review findings (Pat, 2026-12-14)

**Conditions the naturalist notes.** A naturalist with a thermometer and no sensors gets "no conditions
recorded" today. The fix is a `NotedConditions` value object, optional on `Sighting` and `Watch`. It is
not an entity: it has no life of its own and nothing else refers to it.
- It holds a list of `NotedMeasurement` (a kind such as soil or air temperature or soil moisture, a value
  from the measurements kernel, a depth for soil kinds, an optional instrument) and short notes.
- It is the naturalist's own observation, not a copy of a condition, so storing it does not break the
  copy rule.
- The conditions box shows it before any sensor reading. Patterns band on it when present and say which
  source each band came from.
- It becomes an entity only if a long watch needs a timed series of readings.
- Still open: what it covers beyond temperature (sky and wind as fixed choices, precipitation, soil
  moisture by feel).

**Making entries quick to record.** Recording works, but not comfortably on a phone in the garden.
- Nothing is pre-filled.
- The picker shows slugs and list bullets, and "borage" finds only the genus.
- Photos are added after saving, with no camera capture.

Fixes, cheapest first:
1. Default the time to now and the zone to the last one used.
2. Show common names and a thumbnail in the picker.
3. Add photos, including the phone camera, on the new-entry form.
4. "Same again", which copies the previous entry's participants.
5. Photo-first entry through vision identification (stage 2).

### The log becomes the journal (Pat, 2026-12-14)

What a naturalist keeps is a journal: the field journal of Grinnell's method, and the nature journal a child keeps at
school. "Log" read as a machine's record. "Field notes" stays the kernel's (`kernels/field-notes`: `Description`,
`CommonName`), so the domain does not take it. The sub-context is `journal` (package `com.naturalist.ecology.journal`),
its ports and read models are `JournalQuery`, `JournalCommand`, `JournalEntry`, `JournalTimeline`, `JournalCursor` and
`JournalConditions`, and the pages live under `/journal` ("My journal"; "Record a sighting"). No table changes: the
tables are named for what they hold (`sighting`, `stakeout`, `story`). Older sections below say "log"; read it as
"journal".

### Watch becomes Stakeout, an aggregate (Pat, 2026-12-14)

Pat ruled on this while reading the model diagram.

- **The name.** "Watch" reads as a wristwatch. A *stakeout* is a naturalist settling in to see what comes to one
  target, the way a child crouched by the milkweed would put it. "Survey" is kept free for a systematic count across
  an area. The rename applies everywhere: the types, ids, tables, URLs (`/journal/stakeouts`) and the words on the page.
- **The aggregate.** `Stakeout` is an `Aggregate`, `Stakeout(StakeoutInfo info, List<StakeoutFind> finds)`, built
  the way `Zone` holds its `ZoneInfo`:
  - `StakeoutInfo` is the `@AggregateRoot` `Entity<StakeoutId>`. It carries what the stakeout itself is: observer,
    target, start, duration (1 minute to 4 hours), zone, sub-zone, grid cell and notes.
  - `StakeoutFind` is an `Entity<StakeoutFindId>` with its `StakeoutId`, subject, kind and count. It has its own id
    because a find will carry photos of its own, the way `SightingPhoto` points at its sighting. *(StakeoutFindId: my
    call, so a find can be referenced.)*
  - The rules that span the two live in `Stakeout.invariants()`:
    - `findsBelongToStakeout`: every find carries the info's id;
    - `targetNotFound`: the target is not among the finds;
    - `findsDistinct`: no two finds share a subject and kind;
    - an empty list of finds still means "watched, saw nothing".
  - A stakeout is written, revised and deleted as a unit through a `Transaction<Stakeout>`. It is read whole: one
    batched read for the infos and one for their finds, assembled by a package-private factory in core.
- **Storage.**
  - The tables `stakeout`, `stakeout_find` (its own UUID id) and `story_stakeout` replace `watch`, `watch_found` and
    `story_watch`.
  - The migration `deploy/migrations/2026-12-14-watch-to-stakeout.sql` refuses unless the old tables exist and are
    empty, then drops them and creates the new ones.
  - No hosted database holds stakeouts yet.

### Stage 2 (own design pass)

Move `InsectObservation`, `PlantObservation`, `ArachnidObservation` and their images into `ecology/journal`,
point the vision identification flow at it, and have the collection and rank pages read from it. Organism
domains return to being the catalogue. Until then, a naturalist's log page also lists their existing
observations read-only, so it is one log to look at from stage 1.

## Order

1. **Project 1, the log** (this design in full): sightings, watches, conditions, stories, patterns. All
   private.
2. **Stage 2:** today's observations move into `ecology/journal`.
3. **Project 2, relationships:** sources, review, the personal graph.
4. **Project 3, discovery:** by condition, TraitBank suggestions, statistics.
5. **Geo layer:** separate brainstorm.

My call: stage 2 before project 2, so relationships are built once against the one log. Pat may prefer
relationships first, since they are what he asked for.

## Constraints

- `CLAUDE.md`, `domains/CLAUDE.md`, `docs/observability-standards.md`.
- Module shape: `ecology-api`, `ecology-core`, `ecology-repository-test`, `ecology-repository-rdbms`,
  `ecology-console`; mock and rdbms adapters behind one behavioural contract; root pom dependency
  management; the `gather-templates` line for the console module; `PackagedJarIT`.
- `ecology-api` may depend on `framework`, `identifiers`, `field-notes`, `catalog`, `observation` (for
  `GridCell`, `ImageStore`) and `taxonomy` only. Zone, sensor, soil and weather data come through those
  domains' public queries from `ecology-core` (rule 2).
- Paging: log reads take `PageRequest`.
- Typed identifiers, UUIDv7 via the kernel generator, no `var`, no star imports, IntelliJ format.
- Every read and write is scoped to the signed-in naturalist; nothing in `ecology` is public in project 1.

## Settled after the builder check

**Pat: the garden's zones, open to every signed-in naturalist.** The naturalists domain already models
"a person in the garden" (visitors, students, caretakers), so project 1 follows it: anyone signed in keeps
a log, the zone picker offers the garden's existing zones, and those entries get conditions. Entries
made elsewhere carry no zone and show "no conditions recorded" until the geo layer brings weather by
place. Zones stay unowned shared reference data; zone ownership (the Property memo) is its own project.
Photo uploads go through the existing upload path and its usage protections.

**Found while planning: the condition sources are empty shells.** `Zone`, `SubZone`, `Sensor`,
`SensorReading` and the three precipitation records are record types with no repository, query or data.
Only two zone names exist anywhere (`backyard`, `box-1`, named by soil profiles and plantings), and only
soil has data and queries. **Pat: add sensor readings to project 1.** So project 1 also builds:
- a **zone catalogue**: `ZoneInfo` and `SubZone` stored, queried, mock and rdbms, for the zone picker
  and the sub-zone → soil profile link;
- a **sensor-reading stack**: `Sensor` and `SensorReading` stored and queried by zones and time window,
  mock and rdbms. Pat: **synthetic readings for now** (each marked `"synthetic test data"`); an external
  Ecowitt GW1200 client that loads real readings is a later project.

My calls that follow from it:
- **The temperature is soil temperature.** `SensorReading.temperatureCelsius` comes from the WH52
  probe at a recorded depth, not from the air. Every page and pattern says "soil temperature at 10 in"
  (the sensor's depth), never "temperature". Air temperature arrives with public weather in the geo layer.
- **Nearest reading within 2 hours** of the entry's time (half the export interval), from a sensor in
  the entry's sub-zone, else its zone.
- **Precipitation is out of project 1:** no record holds any data. The conditions box omits it.

My calls (Pat may overrule):

- **Sub-zones.** `Sighting` and `Watch` carry an optional `SubZoneName` beside `zone`, because sensor
  readings, soil profiles and precipitation are anchored by zone plus optional sub-zone, and soil varies
  between sub-zones within one yard. Lookups use the sub-zone when given, else the zone.
- **Ranks in patterns.** Project 1 matches participants exactly: a pattern for *Bombus* counts entries
  recorded as *Bombus*. Rolling species up into their genus or family (through `RankAncestry` /
  `TreeOfLifeQuery`) is a later step.
- **Participants come from the catalogue.** A participant must resolve through `Catalog`, at any rank
  it holds; the console offers a catalogue search picker. A child who can't name it picks a higher rank
  ("a bee", Apidae) and says more in the notes. No free-text participants: they would split patterns on
  spelling.
- **Corrections and deletion.** The owner may correct an entry (a new record value replaces the old, as
  `OrganismObservation.withSubject` does today) or delete it. Deleting an entry removes its links from
  stories; the story stays. Patterns only ever read entries that exist.
- **Ready for stage 2.** `Sighting` carries an optional vision `Identification` from the start, so stage
  2 moves observations without a schema change.
- **Precipitation source.** The builder picks the one record anchored by zone and time among
  `weather.PrecipitationEvent`, `soil.event.PrecipitationEvent` and `zone.ZonePrecipitationEvent`, and
  says which in the plan.

## Left to the builder

- Names of types, queries, commands and pages (no "Service" suffix).
- The final interaction-kind list and its ontology terms.
- The conditions time window and the minimum count for a pattern.
- How the log page lists today's observations read-only during stage 1.
- Slicing into PRs of about 400 meaningful lines (ADR-019).
