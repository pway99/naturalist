# Identification across domains: one pipeline, a receiver per domain — design

**Status:** Approved by Pat, 2026-12-15 (builder-checked). Brainstormed with Pat 2026-12-14/15. "Pat:" marks his
decisions; "My call:" marks choices Claude made that Pat may overrule.
**Builds on:** [EOL identification design](2026-12-09-eol-identification-design.md) (approved
2026-12-09, nothing of it built yet), [arachnids domain design](2026-12-06-arachnids-domain-design.md)
(non-goal: vision for arachnids, sequenced after that refactor), tracker row 16.
**Changes:** the EOL design's D8 ("the stored answer and evidence page start in insects") and its
rejection of a separate identification context (its approach 2). See "What changes in the EOL design".

## Why

Pat, 2026-12-14: "we need to rethink identification and consider moving it from insects so that we can
identify plants, arachnids, worms, birds etc". Today every photo is treated as an insect: one
entomologist prompt, one `propose_insect_species` tool, no way for the model to say "not an insect". A
spider comes back as order Araneae and is filed under insects (tracker row 16). Plants cannot be
identified at all.

The user is a young naturalist. A spider being sent to arachnids, with the reason shown ("EOL places
spiders in Arachnida, not Insecta"), is itself something they learn from.

## Goals

1. **One place to identify a photo**, `/identify`. The naturalist says what to identify in their own
   words; the app works out what kind of organism it is.
2. **The tree of life decides the domain.** The model names a lineage, EOL places it, and the anchor taxon
   the placement falls under (Insecta, Arachnida, Plantae) picks the domain that receives it.
3. **Each domain keeps its own observations.** Pat: the identified photo becomes an observation in its
   domain (`InsectObservation`, `ArachnidObservation`, `PlantObservation`) with its photo, and any new
   catalogue ranks are created there. Not a journal sighting.
4. **Insects, arachnids and plants receive.** Pat: "focus on insects, arachnids and plants for now."
5. **A new domain later only writes its receiver.** Nothing in the shared pipeline names a domain.
6. **Same cost per photo as today:** one rate permit, one budget reservation, one vision call.

## Non-goals

- Worms, vertebrates (birds), molluscs, fungi, microbes. They have no observation or photo stack (worms
  has one `WormSpecies` record; the rest have no Java). Each becomes a receiver once it has one.
- **Several organisms from one photo** (a bee on clover). Pat: later slice, single subject first. See
  "Later slice: several subjects".
- **Tapping on the photo** to point. Pat: words first, tapping later.
- Moving observations into the ecology journal (ecology stage 2). Pat chose domain observations.
- Zone photos. The good-photo examples say a meadow is better kept as a picture of a place, but zones
  have no photos today; that is its own small effort.
- Features and the feature search for arachnids and plants (insects keeps its features as today).
- Everything the EOL design defers (teacher sharing row 20, GBIF row 21, TraitBank).

## Anti-goals (failure even if it works)

- A spider, or anything else, filed in the wrong domain because the model said so and EOL said otherwise.
- A photo costing more than one identification because of how it was routed.
- A photo of a bird or worm stored somewhere it cannot be shown or removed.
- The anti-goals of the EOL design: the app silently overruling the student; model text shown as sourced;
  a shared page revealing where a child was; identification failing because EOL is unavailable.
- **Pat's meadow photo (2026-12-15):** a wide photo can show a house, a garage and a car. Metadata
  stripping removes the GPS fix, not what the picture shows. Any later sharing (teacher pages, curator
  review) must treat the photo itself as possibly revealing where someone lives.
- **A kept photo that shows an address.** Pat, 2026-12-15: a photo showing a street name, a house or
  address number (a mailbox number included) or a licence plate number on a car is never kept. See
  "Photos that show an address".

## Approaches (Pat picked A, 2026-12-15)

- **A. A shared pipeline with a receiver per domain (picked).** A new `identification` domain owns the
  `/identify` page, the usage gates, one vision call with a neutral tool, EOL placement and routing.
  Each organism domain implements a receiver port that catalogues the placed answer and stores the
  observation and photo in its own transaction. One call per photo; a new domain adds only its receiver.
  It is the EOL design's rejected approach 2 without that design's two objections: a second domain now
  identifies, and the stored model answer stays in each domain beside its observation, so no surrogate id
  crosses a domain boundary (ADR-022).
- **B. A pipeline per domain** (entomologist, arachnologist, botanist prompts and tools) over shared
  helpers. Best-fitting prompts, but because the app works out the organism, every photo needs a first
  "what is it" call before the domain's call: twice the vision cost, three copies of the orchestration.
- **Rejected: insects stays the hub** and calls arachnids and plants through their apis. Insects would
  know about plants, and every later domain is added inside insects.

## What the naturalist sees

```
Identify something                                              [allowance: 7 left today]

  Photo   [ choose / take a photo ]
  What should we identify?   [ the orange butterfly                 ]
  Where (optional)           [ backyard, Redding CA ]   [use my location]
  Notes (optional)           [                                      ]
                                                         [ Identify ]

  Photos that work                       Better kept as a picture of a place
  [skipper on clover]  [bee at polygala]  [wide garden bed]
  [painted lady on geranium]              One thing up close identifies best.
```

Pat's three example photos (a skipper on clover, a carpenter bee at a *Polygala*, a painted lady on a
scented geranium) are the "works" examples; his meadow photo is the "picture of a place" example. My call:
the examples ship as static images in the identification console, chosen by Pat, and none shows a house.

After identifying, the naturalist lands on the identified rank's page in its domain, as insects does
today (`InsectsController.identifiedPage`); the new photo shows there. A routing line shows when it
matters:

```
  This is a spider, not an insect. EOL places spiders (Araneae) in Arachnida: eight legs, two body parts.
```

My call: the line appears when the model's own class or kingdom differs from where EOL placed it, or
always for arachnids (the common confusion). The explanation text comes from the model's answer
(`routingNote`), labelled as model-written.

**Outside the three domains** (a bird, a worm): a result page with the model's answer and EOL's placement
and "The Backyard Naturalist can't keep birds yet." Nothing is stored; the photo is deleted. It costs one
identification, because the call was really spent (my call).

### Photos that show an address (Pat, 2026-12-15)

- The tool has a required `revealsAddress` (yes/no) and `addressSeen` (what it saw: "house number on the
  porch post"). It covers street names, house or address numbers (mailbox numbers included) and licence
  plate numbers on cars.
- **Pat: show the answer without keeping the photo.** When `revealsAddress` is yes, the staged photo is
  deleted before any hand-off; no domain receives it, nothing is catalogued and no observation is stored.
  The naturalist sees the model's answer and EOL's placement once, with: "Your photo shows a house
  number. We don't keep photos that could show where someone lives. Crop it out or take a closer photo,
  then try again." It costs one identification (the call was spent). Observed at INFO.
- **Pat: blurring is a later slice.** A local text detector (OpenCV or Tesseract class) blurs text regions
  to the pixel, with the model's flag as the backstop; it can then also cover the uploads that never reach
  the model (rank-page photos, journal sighting photos), which this check does not.

**"I don't see that"**: if the model cannot find what the naturalist asked for (they typed "the spider",
there is none), it says so; the page shows its reply and offers to try again with different words. It
costs one identification (my call). Same for "too much in this photo to pick one organism".

## Design

### 1. Modules (DAG additions)

```
domains/identification/
  identification-api      — IdentificationCommand (the console's port), the receiver port and the
                            values it carries; depends on framework, identifiers, observation,
                            catalog (EntityRef), identification (kernel), eol-api
  identification-core     — the pipeline; depends on identification-api, vision, usage-api,
                            image-store port (observation), eol-api, field-notes
  identification-console  — /identify page; spring-web
kernels/identification    — keeps IdentificationRefused (unchanged)
```

- `insects-core`, `arachnids-core`, `plants-core` depend on `identification-api` (rule 2: core may import
  another domain's api) and each provide one receiver bean.
- `identification-core` finds receivers as a list of beans, the way `RelationshipGraph` finds
  `EntityRelations` providers. It never names a domain.
- `/insects/identify` (GET and POST) redirects to `/identify`. The insects identify template moves to the
  identification console.
- **Security and the per-client limit follow the route.** `ObservedAccessDeniedHandler.IDENTIFY` (which
  drives the VISION-entitlement gate in `SecurityConfiguration`) and `IdentifyRateLimitFilter` (which
  matches only `POST /{domain}/identify` and redirects to `/<domain>/identify?limit=RATE`) both gain
  `/identify`, in the same PR that adds the route. Without it the paid endpoint has no entitlement check
  and no per-client limit.
- New console module: a `gather-templates` line and a `PackagedJarIT` check.
- Names are the builder's, without a "Service" suffix. Working names here: `IdentificationCommand`,
  `IdentificationReceiver`.

### 2. The receiver port

Each receiver declares:

- its **domain** (the catalog `DomainId`) and its **anchor** (an `EolPageId`, or the anchor taxon's name;
  Insecta, Arachnida, Plantae), as configuration in its own code;
- its **expert word and extras**: the noun the prompt uses ("entomologist") and an optional JSON-schema
  block of domain-only fields, filled when the model believes the subject falls in that domain:
  - insects: `guilds`, `beneficial` (as today);
  - arachnids: `huntingStrategy` (`ArachnidFamily` requires it for a new family);
  - plants: `growthHabit`, `lifeCycle` (`PlantSpecies` requires them for a new species);
    `nativeBioregions` stays empty from identification (my call: a model's range guess is not a
    bioregion fact);
  - **missing extras** (my call): when EOL routes somewhere the model did not expect (the spider it
    called an insect), the receiving domain's block is empty. A new rank that needs a required field gets
    it from the text call that already describes new ranks (`prepare`, site cost, not the student's
    allowance): that call's schema includes the domain's extras. If the identified rank itself is new and
    lacks them, one such call runs for it. Never a gate, never a second vision call; no "unknown" enum
    values are added. If that call still yields no valid value, the catalogue is cut to the deepest rank
    whose required fields are known (an arachnid at its order, a plant at its genus), counted at WARN, as
    C4 cuts at a missing rung (my call, settled while planning);
- **prepare** (outside any transaction): everything that calls out — authority lookups, parent-rank
  descriptions, feature resolution (insects) — given the placed answer;
- optionally, a **follow-up turn** (insects' feature reuse): the receiver gives the pipeline the
  candidates and the follow-up tool schema, and the pipeline sends the second turn on the open
  `VisionExchange` and hands back the reply. My call: the exchange stays in `identification-core`, so
  `identification-api` does not depend on `vision`;
- **commit** (one transaction in its domain): create missing ranks, write citations, store the
  observation, its image row and (once built) the model's answer; return the identified rank's
  `EntityRef` for the landing page (resolved to a URL through `EntityRefLinker`). An observation has a
  UUIDv7 id and never crosses the boundary (ADR-022).

My call: two steps, because the house rule is that all external calls finish before the transaction
(today's `InsectIdentificationCommandImpl` does exactly this). The insects receiver is today's
`catalogue(...)`, `enrichParentRanks`, `resolveFeatures`, `writeCitations` and
`InsectCatalogIdentificationTransaction`, moved, not rewritten.

### 3. The pipeline (identification-core)

In order; the gates keep today's order and refusals:

1. Signed in; notes and the "what to identify" text within length (my call: 200 characters for the
   target words); the claimed area on the lattice; metadata stripped; `requireStorable`.
2. Rate gate (`vision.identification`), bulkhead, then **store** the stripped upload in a staging space
   (`identification`), then **reserve** budget. Store-before-charge stays (launch 1.7).
3. **Vision call**, one neutral tool `propose_identification`:
   - common fields: `kingdom`, `class`, `order`, `family`, `genus`, `species` (each nullable below
     `kingdom`), `identifiedRank`, `commonName`, the four Durrell descriptions, `features`, `confidence`,
     `evidence`, `alternatives`, `sightingNotes`, `referenceUrl`, `routingNote`;
   - an `outcome`: `IDENTIFIED`, `NOT_FOUND` ("I don't see that"), `TOO_MANY` ("too much to pick one");
   - `revealsAddress` and `addressSeen` (required; "Photos that show an address");
   - each receiver's extras block, optional.
   The prompt is a naturalist's, not an entomologist's; it names the target words, the location context
   as today, and the receivers' expert words. The insects feature-reuse second turn runs as the
   receiver's follow-up turn (section 2).
4. **Place** with EOL (section 4) and **route**: the receiver whose anchor is in the placed lineage.
5. Outcome not `IDENTIFIED`, no receiver, or `revealsAddress`: delete the staged photo, show the reply
   (no store, one identification spent).
6. **Hand off:** move the staged photo into the receiver's space, `prepare`, `commit`. A failure after the
   move deletes it from the receiver's space, as today's `discardStored`. My call: `ImageStore` gains
   `move(fromSpace, toSpace, name)` (a rename in the filesystem adapter) rather than copy-and-delete.

### 4. Placement and routing (eol-api / eol-core)

This is the EOL design's step 1 with one change: routing places **before** it knows the anchor.

- `place(EolProposedLineage)` takes the model's names from kingdom down. Matching is scoped by the
  model's own higher names (the homonym rule: *Morus* is a mulberry and a gannet; "Plantae" picks one),
  not by an anchor given in advance.
- `EolPlacement` reports, besides the EOL design's `placed`, `lineage`, `findings` and `release`, nothing
  new: the pipeline reads the lineage for a receiver's anchor. `EolLineage.Step.pageId` is nullable (the
  67,915 plant and arachnid rows without page ids), so an anchor matches a step by page id when the step
  has one and by accepted name otherwise (my call). PR 1 checks that Insecta, Arachnida and Plantae carry
  page ids in DH 3.2.
- `EolProposedLineage`, `EolPlacement` and `EolFinding` do not exist yet; PR 1 creates them with kingdom
  and class from the start.
- A finding of kind `DISAGREES` at class or kingdom (the model said Insecta, EOL places Araneae in
  Arachnida) is the routing line's trigger.

**When EOL can't decide:**

- No current release, or `place` fails (the EOL design's C5): route by the model's class/kingdom name
  against each receiver's anchor *name*; the observation is marked "not checked against EOL"; WARN.
- A working release places nothing under any anchor, but the model named one of the three: refused as
  unplaceable (the EOL design's rule, now for all three domains), photo deleted, ERROR (J2).
- Placed under no anchor: "can't keep this yet" (above).

### 5. Arachnids and plants: what their receivers need

Neither has a write side today (no command, no upload, no rank creation; their observation and image
reads and rdbms tables exist). Each receiver brings:

- rank creation for order, family, genus, species, catalogued from the placement (the EOL design's
  section 3 steps 2–4: names from EOL's lineage, C1 and C4 apply) and the domain's required fields from
  the extras block. `placedIn` is set only where the record has it: in plants and arachnids that is the
  order (plants placed clades at `PlantOrder` only, by design); lower ranks reach the tree through their
  order. No record-arity change;
- parent-rank descriptions, generated as insects does today but with the domain's expert word; my call:
  the generation moves into `identification-core` as a shared helper the receivers call in `prepare`;
- the EOL citation for each new rank (library `Citation`, as the EOL design's C2);
- the observation and its image row, in one transaction, with a mock and an rdbms adapter behind one
  contract test (the repository rules);
- nothing new to serve photos: `PlantsController` (`/plants/images/**`, space `plants`) and
  `ArachnidsController` (`/arachnids/images/**`, tiles, space `arachnids`) already serve them; the
  identified rank page shows the new photo.

The 67,915 accepted plant and arachnid rows without an EOL page id do not block routing (it reads the
lineage) but leave those ranks without an EOL citation; the citation is skipped and counted (INFO).

### 6. What changes in the EOL design

- Its D8 (approach 1) becomes: EOL owns the matching (unchanged); **the identification domain owns the
  pipeline, prompt, placement call and routing; each organism domain owns its stored answer and
  observation.**
- Cataloguing from the placement (its step 3) is built by each receiver: arachnids and plants from the
  start (they have no old path), insects in step 5 below (its `ExternalAuthority` path stays until then).
- Its other steps (the stored `ModelAnswer`, descriptions from EOL facts, the evidence page, ask again,
  re-identify) are built once against the receiver port, not in insects first.
  `ModelAnswer` stays a kernel generic with one table per domain (its section 2 and C3 unchanged).
- Its decisions D1–D7 and D9 and calls C1–C5 stand.

## Observability

Rubric: `docs/observability-standards.md`.

- Routing outcomes (`IDENTIFIED` by domain, `NOT_FOUND`, `TOO_MANY`, no receiver, photo withheld for an
  address, model-vs-EOL class disagreement) observed with `state(...)` at INFO, so `/metrics` shows how often each happens.
- Unplaceable with a working release: J2 refusal, `throwWhenInvalid()`, ERROR.
- No release or `place` failed: WARN (or `noticeError(..., Handling.SWALLOWED)` for the failure), carry on.
- A receiver's `commit` failing: the stored photo is removed, the failure propagates (as today).
- The new ports open with `arguments(...)` checks (J7).

## Order of work (each a PR of about 400 meaningful lines, ADR-019)

1. `place` in eol-api/eol-core, with contract tests on the seed slice (homonym across kingdoms, synonym,
   disagreeing family, Araneae proposed under Insecta, unknown species).
2. `identification` modules, the receiver port, `ImageStore.move`; the insects receiver is today's
   code moved; `/identify` with the target words and the examples, its entitlement and per-client limit;
   `/insects/identify` redirects. Insects behaviour unchanged apart from the neutral prompt and
   placement-based routing.
3. Arachnids receiver: write side, cataloguing from the placement, EOL citations, missing-extras
   filling. Closes tracker row 16.
4. Plants receiver, the same.
5. The EOL design's remaining steps against the receiver port: insects catalogues from the placement,
   then `ModelAnswer`, descriptions from EOL facts, the evidence page, ask again, re-identify.
6. Later slices: several subjects per photo; tapping to point; blurring addresses and licence plates
   (local text detector, all upload paths); zone photos; more domains.

## Later slice: several subjects (sketch, not designed)

- Pat: an image with several organisms could be referenced by each of their taxa.
- `OrganismImage` has one `parentName`; several taxa in one domain is a join table. Across domains, each
  domain writes its own image row naming the same stored `FileName` (a value, so ADR-022 allows it); the
  file is deleted only when no domain refers to it.
- Cost: one vision call reads every subject (photo and prompt paid once, one answer per subject); what
  grows is the description call per new rank. Cap subjects per photo (say three).

## Constraints

`CLAUDE.md`, `domains/CLAUDE.md`, `docs/observability-standards.md`: typed ids, no `var`, no star imports,
IntelliJ format, root-pom versions, never name a credential, mock and rdbms behind one contract, the N+1
gates, the observability review. In a worktree, Maven uses `-Dmaven.repo.local=<worktree>/temp/m2`.

## Left to the builder

- Type, port and route names (no "Service").
- The exact prompt wording and tool schema text; bump the prompt version constant.
- Whether the parent-rank description helper lives in `identification-core` or a small kernel.
- Template and CSS for `/identify` and the result pages.
