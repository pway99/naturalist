# Identification meets EOL: evidence a young naturalist can reason over

**Status:** Approved by Pat, 2026-12-09.
**Builds on:** [EOL Dynamic Hierarchy design](2026-12-08-eol-dynamic-hierarchy-design.md) (the model
and query ports this uses), [clades design](2026-12-08-clades-domain-design.md) ("Sketch only:
identification meets the tree"), parking lot PL-13 (parent ranks get a placeholder description).
**Follow-ups, not designed here:** teacher sharing (tracker row 20), a GBIF client (row 21), the
TraitBank model and import (its own session and design).

## Why

Identification is the MVP feature, and its user is a young naturalist. Today one vision call
returns order, family, genus and species as plain text, and the app catalogues them exactly as
written: a misspelled genus, an old synonym or a genus placed in the wrong family all go into the
shared tree, and nothing tells the student the model might be wrong.

EOL's Dynamic Hierarchy cannot improve what the model sees. It can check what the model said
against the tree of life, and later sources (TraitBank habitat, GBIF records near the photo) can
say whether the answer fits the place. Pat's direction, 2026-12-09: **present the findings and the
data so the student can reason on their own**, and later share that with a teacher. The app shows
evidence; it does not overrule the student on which organism it is.

## Goals

1. **An evidence page per observation.** The model's answer (what it said and why, its
   alternatives) next to what EOL says, and, once those sources exist, TraitBank habitat and GBIF
   records nearby. Disagreements are shown, not resolved.
2. **A trustworthy shared tree.** The catalogue places an identification at the most specific
   name EOL confirms, with parents from EOL's lineage. Synonyms and spelling variants map to EOL's
   accepted name.
3. **Nothing the model said is lost.** Its whole answer is stored with the observation, so the
   student (and later a teacher) can recheck and re-reason without another model call.
4. **One deliberate second look.** "Ask again" re-sends the stored photo with the stored answer
   and the evidence; the first recheck per observation is free.
5. **Parent ranks get a description** (PL-13): written by the model from EOL (and later TraitBank)
   facts, labelled as model-written, with the facts shown beside it.
6. **Every catalogued rank links to its EOL page id.**
7. **Every new catalogued rank is placed in the tree of life.** No identification leaves a page
   showing "not yet placed" (the one-off backfill of 2026-12-10 placed every rank catalogued before
   it).

## Non-goals

- Teacher sharing (row 20). The page is built so it *can* be shared: nothing on it only makes
  sense to its owner, and location is never shown finer than "within N km" counts.
- The GBIF client (row 21) and the TraitBank import. This design reserves their sections on the
  evidence page; each appears when its source lands.
- Plants and arachnids identification. Only insects identifies through the model on main today.
  The EOL matching is shared from the start; the stored answer and the evidence query are built
  in insects first and extracted when a second domain needs them.
- Range checks that refuse or rewrite an answer. Geography is evidence, never a gate.
- Creating clades. Identification creates no clades (clades design). The between-rungs question
  ("does Cucurbitales belong in Fabids?") stays in the clades effort.
- Reconciling existing catalogue entries whose names are not EOL's accepted names. That needs its
  own one-off report (see Left to the builder).

## Anti-goals (failure even if it works)

- The app silently overrules the student on which organism it is.
- Model-written text shown as if it came from a source.
- A shared page that reveals where a child was.
- Identification failing because EOL data, TraitBank or GBIF is missing or unreachable.

## What the data supports (DH 3.2, measured 2026-12-08)

- Insecta did not change between 2.1 and 3.2 at order, family or genus level; every accepted
  insect has a page id (the 67,915 accepted rows without one are plants and arachnids).
- 83,746 insect genera and 952,855 species. **Genus names repeat:** 30 within Insecta and about
  770 shared with non-insects (e.g. *Morus*). Matching must be scoped to the domain's anchor taxon
  (Insecta) and then to the model's order and family.
- Genera per insect family: median 6, 90th percentile 120, max 6,038. Species per genus: median 2,
  max 2,949. A "pick from this closed list" pass is small for most photos and useless for the big
  groups, which is one reason the second look is the student's choice, not automatic.
- `canonicalName` is wrong on about 2,900 higher-rank rows (mostly plant nothogenera). Matching
  already goes through EOL's name matching, which follows synonyms and ignores diacritics and rank
  markers.
- No geography: EOL's hierarchy has no distribution. TraitBank (profiled by the TraitBank session,
  2026-12-09) has some, at coarse grain:
  - **Distribution is country level.** 213k of 331k insect pages have it (median two countries).
    Finer than country is rare (US states, a few ecoregions). It has no range maps or polygons.
    Native and introduced ranges barely cover insects (257 and 3,078 pages).
    Insect distribution comes largely from taxonomic treatments: it lists where a species was
    described or recorded, not its full range. Some records are inferred, set on a higher taxon and
    applied to its descendants; the page labels those as inherited.
  - **Habitat** is ENVO terms on 44k insect pages (about 13%), mostly text-mined from literature.
  - **The dump carries no licence.** EOL keeps licences per resource, and that list needs a second
    source.

  So TraitBank cannot say "recorded near you". Only GBIF can. The country list and habitat are
  context, and a missing fact means "no record", never "not found there".

## Approaches considered

1. **EOL owns the matching; insects owns the stored answer and the evidence page.** *Chosen.* The
   name-against-tree matching is taxonomic work and lives in eol-core beside the synonym matching;
   plants and arachnids reuse it unchanged. The stored answer and evidence query start in insects,
   following the house rule of reconciling a second domain before abstracting.
2. **A new identification bounded context** owning the vision call, stored answer, matching,
   evidence and recheck credits. Cleanest end state for three domains, but it moves the whole
   1,000-line pipeline out of insects before a second domain identifies, and the observation and
   the stored answer would reference each other across a domain boundary by surrogate id, which
   ADR-022 forbids.
3. **Everything in insects-core.** Quickest, but the command is already over 1,000 lines and
   plants would copy taxonomy matching that belongs to EOL.

## Decisions (Pat, 2026-12-09)

| # | Question | Decision |
|---|----------|----------|
| D1 | What does the student see when unsure or when sources disagree? | The findings and data, laid out so they reason on their own; shareable with a teacher later. |
| D2 | May the app change the model's answer by itself? | Only mechanically: a synonym or spelling variant becomes EOL's accepted name, with the original kept. Which organism it is stays the student's call. |
| D3 | What enters the shared catalogue when the ranks disagree or EOL does not know a name? | The most specific name EOL confirms, with order and family from EOL's lineage. The model's disagreeing or unknown names stay on the observation as "the model also suggested…". |
| D4 | Keep the model's answer? | Yes, all of it, so it can be rechecked and re-reasoned without a model call. |
| D5 | Does "ask again" use the allowance? | The first recheck per observation is free; after that it counts. |
| D6 | Parent-rank descriptions (PL-13)? | The model writes one per new parent rank, and the page shows the facts beside it. |
| D7 | GBIF | Through its API (a client), not imported. A local copy only on demand, where it models cleanly and clearly helps a young naturalist. |
| D8 | Where things live | Approach 1. |
| D9 | After "ask again", can the student act on the new answer? | Yes: the student chooses which stored answer stands, and choosing moves the observation to it ("re-identify"). Built as its own step after the evidence page. |

## Design

### 1. EOL placement (eol-api / eol-core)

A new read on `EolHierarchyQuery.TaxonQuery`:

```java
EolPlacement place(EolProposedLineage proposed);
```

- `EolProposedLineage` (value object): the domain's **anchor** (`EolPageId`, Insecta for insects),
  then the model's names by rank, each nullable below the first: order, family, genus, species
  (species as the full binomial). It carries plain strings because they are the model's text, not
  EOL identity.
- `EolPlacement` (read model):
  - `placed`: the deepest `EolTaxon` EOL confirms, or empty when nothing is confirmed.
  - `lineage`: the `EolLineage` of `placed` (root first, page ids included).
  - `findings`: one `EolFinding` per proposed rank, in rank order. Each finding has `rank`,
    `proposed` (the model's text), `kind`, and the EOL taxon it resolved to when there is one.
    Kinds:
    - `ACCEPTED`: the name is EOL's accepted name and sits in the placed lineage.
    - `SYNONYM`: the name is a synonym; the accepted name replaced it (D2).
    - `DISAGREES`: the name exists but is not in the placed lineage (the model said family
      Chrysomelidae, EOL puts *Hippodamia* in Coccinellidae).
    - `UNKNOWN`: no taxon of that name and rank under the anchor.
    - `AMBIGUOUS`: several accepted taxa match even within the anchor and the higher ranks.
  - `release`: the `EolReleaseName` the placement was made against.

**Rule.** Try the deepest proposed name first. Match it with the existing `matching(name, rank)`
(synonym-following, diacritic- and marker-insensitive), keep only matches whose lineage contains
the anchor, and if more than one remains, prefer the ones whose lineage contains the model's
higher names. One match left: that is `placed`; every higher proposed name is compared with the
placed lineage (`ACCEPTED`/`SYNONYM` if it is the taxon at that rank, `DISAGREES` otherwise). No
match (`UNKNOWN`) or several (`AMBIGUOUS`): record the finding and try the next name up. The
lineage is read once for the placed taxon (`lineage(EolPageId)`, one select).

The read is a pure function of the proposal and the current release; it writes nothing. It lives
in EOL because it is taxonomy, so plants and arachnids pass their own anchor and reuse it.

### 2. The stored model answer (kernels/observation + insects)

My call (Pat may overrule): **a record of its own beside the observation, not a change to
`Identification`.** Extending `Identification` would ripple into every place it is constructed
(three rdbms Dbos across insects, plants and arachnids, the insects command, three test sites and
two JSON catalogues) and could not hold more than one answer per observation, which recheck needs.

- Kernel: a generic `ModelAnswer<ID, OBS_ID>` entity in `kernels/observation`, the sibling of
  `OrganismImage` and `OrganismObservation` (same pattern: domain-supplied id types, nested ports
  bare, standalone adapters domain-prefixed per ADR-020). Insects gets `InsectModelAnswerId`, an
  `insect_model_answer` table, a repository, a mock and contract tests.
- An observation has **one or more** answers: the first from identification, more from rechecks.
  Answers are immutable once written.
- Each answer holds:
  - what the model said, typed: identified rank, proposed order/family/genus/species, common name,
    confidence, evidence, alternatives, field marks (features, in its order), suggested reference
    link, sighting notes;
  - what it was asked: the location text it was given, the model id, our **prompt version** (a
    constant in the command, bumped whenever the prompt or tool schema changes), and whether it was
    the first identification or a recheck;
  - the replies verbatim: turn 1's and, when it ran, turn 2's tool arguments JSON, for audit;
  - the placement it produced: the `EolReleaseName` and the findings, so the page can tell
    "at identification time" from "today";
  - when it was answered.
- The observation's existing `Identification` stays as it is: the summary of the answer that
  stands.

### 3. Identification (insects-core `InsectIdentificationCommandImpl`)

The vision call is unchanged. After it:

1. **Place.** Build `EolProposedLineage` from the parsed result with the Insecta anchor and call
   `place`. If `placed` is empty (not even the order is confirmed), the identification is
   **refused** (J2: a `state(...)` named for the reason, `throwWhenInvalid()`, counted at ERROR),
   the stored upload is discarded and the reservation is handled as other refusals after the store
   are. My call: with 30 insect orders this path should be close to impossible, and cataloguing an
   unplaceable name would break D3.
2. **Catalogue from the placement (D3).** The identified rank is the placed taxon's rank (which can
   be higher than the model's `identifiedRank`); order, family and genus names come from the EOL
   lineage's taxa at those ranks, slugged into the existing `InsectOrderName` / `InsectFamilyName`
   / `InsectGenusName` / `InsectSpeciesName`. Intermediate EOL ranks (superfamily, subfamily, tribe)
   are not catalogued. The model's own descriptions and features still describe the identified
   rank; if the placement moved it up a rank (species → genus), the model's species-level
   description is kept on the stored answer only, and the genus is described as a new parent rank
   would be (step 5).
3. **Link page ids.** Every catalogued rank records its `EolPageId` from the lineage, and the
   citation written for it is EOL's page for that id. This replaces the `ExternalAuthority.lookup`
   gate for insects; the model's suggested link stays on the stored answer.
4. **Place new ranks in the tree of life.** Each order, family, genus or species that is new to the
   catalogue gets its `placedIn`: the deepest clade on its own EOL lineage, the lineage `place`
   already read (no second lineage read). Walking that lineage from the rank up, the first node
   that a clade bookmarks wins, and at the same node a bookmark comes before a between-rungs clade
   whose lower set holds the node (the between-rungs clade sits above it); of two between-rungs
   clades holding one node, the one with the smaller lower set is the deeper. This is the rule the
   backfill migration used (`deploy/migrations/2026-12-10-insect-placements-from-eol.sql`). The
   clades live in the tree-of-life snapshot clades-core already holds, so the answer reads nothing:
   library's `TreeOfLifeQuery` gains a method answering the deepest clade on a list of EOL page
   ids, root last (the name is the builder's), and insects-core reaches it as it reaches the port
   today. A rank already catalogued keeps its placement (C1: nothing is re-placed). A new rank
   whose lineage meets no clade, or that was catalogued without a placement (no current release,
   C5, or a rung cut by C4), takes its catalogue parent's `placedIn` (as Bagrada took Hemiptera
   through Pentatomidae, Pat 2026-12-10), and failing that the Insecta floor; either is counted at
   WARN, since it is a placement our tree should have answered. Identification still creates no
   clades.
5. **Describe new parent ranks (D6, PL-13).** For each order, family or genus that is new to the
   catalogue, call the existing enrichment generation with EOL facts as its source: the taxon's
   lineage, its number of child genera or species, its common name if EOL has one, and TraitBank
   traits once that source exists and its facts carry per-resource attribution. The text is stored labelled as model-written. This removes
   `FALLBACK_DESCRIPTION` from the normal path and collapses it with
   `InsectCatalogIdentificationTransaction.PLACEHOLDER`. These calls are site cost, not the
   student's allowance, as enrichment is today.
6. **Store the answer** (section 2) in the same transaction as the observation.

**No current EOL release** (a fresh dev database, an import in progress): identification still
works. It catalogues as today (the model's names), places each new rank by its catalogue parent
(step 4), records on the answer that no placement was made, and observes that at WARN (something
is wrong, the code carries on). The evidence page says
"not checked against EOL".

### 4. The evidence page (insects-api query, insects-console page)

An `InsectEvidenceQuery` (or a method on the existing insects read port; builder's call) returns,
for one observation the viewer owns:

- the standing answer and any rechecks (section 2), with "the model also suggested…" for every
  finding that is not `ACCEPTED`;
- the placement **today**: `place` re-run against the current release from the stored answer, with
  any difference from the stored findings called out ("EOL has moved this genus since");
- a TraitBank section (habitat, and the countries where it is recorded) and GBIF records within a
  25–50 km neighbourhood of the observation's `GridCell`, each present only when its source is
  wired, the TraitBank one only once its facts carry per-resource attribution, and each saying
  "not available" when its source fails (the failure noticed, `Handling.SWALLOWED`; the page
  degrades, never throws);
- look-alikes: alternatives the model listed that GBIF records nearby, flagged for comparison
  (TraitBank's country-level distribution is too coarse for "nearby").

No model call. Location appears only as "within N km" counts, never the cell, coordinates or a
map. Only the observation's owner can open it until teacher sharing (row 20) designs otherwise.

Sketch:

```
Convergent lady beetle — Hippodamia convergens          model: fairly sure (0.82)
  Why the model thinks so: white converging lines on the pronotum, 13 spots …
  Other possibilities: Hippodamia parenthesis (0.10), Coccinella septempunctata (0.05)

  The tree (EOL 3.2)    Insecta › Coleoptera › Coccinellidae › Hippodamia › H. convergens  ✓
  The model also said   family Chrysomelidae — EOL places Hippodamia in Coccinellidae
  Near you (GBIF)       412 records within 50 km, most recent June 2026        [when row 21 lands]
  Lives in (TraitBank)  grassland, cropland; recorded in US, Canada, Mexico  [when TraitBank lands]

  [Ask again — free once]
```

### 5. Ask again (insects-core, usage)

- Re-sends the stored photo with a short summary of the standing answer and the evidence ("EOL
  places *Hippodamia* in Coccinellidae; *Coccinella septempunctata* is recorded nearby; compare the
  pronotum"). Same tool schema, same placement, same storage; the new answer is added to the
  observation.
- **Free once (D5).** The command counts the observation's stored rechecks: none yet, so this one is
  free of the student's allowance. A free recheck still counts toward the site-wide limits (daily,
  monthly, vendor credits), because it is real spend; only the per-user count skips it. That needs
  one new operation in `domains/usage` (shape: builder's call). After the free one, a recheck
  reserves like an identification.
- **Which answer stands (D9).** A recheck does not move the observation by itself. If its
  placement differs, the page shows both answers side by side, and the student chooses which one
  stands. Choosing is the "re-identify" write the insects-ports notes already list as planned:
  - It moves the observation and its photo to the chosen answer's placement, cataloguing any rank
    that placement needs exactly as identification does (section 3, C1, C4), and updates the
    observation's summary (`Identification`) from that answer.
  - It makes no model call and costs nothing against the allowance.
  - Ranks the earlier answer created stay in the catalogue; nothing is deleted or re-parented.
  - Every stored answer is kept, and the observation records which one stands, so the page can say
    "you chose the second answer" and the choice can be changed back.
  - Owner-only, like the evidence page. A refusal (the observation is not the student's, or the
    answer does not belong to it) throws at ERROR (J2).

### 6. Observability

Rubric: `docs/observability-standards.md`.

- Placement findings other than `ACCEPTED` are signal about the model, not defects: observed with
  `state(...)` named by kind at INFO, so `/metrics` shows how often the model invents or misplaces
  names.
- Unplaceable proposal: J2 refusal, `throwWhenInvalid()`, ERROR.
- No current EOL release: WARN, carry on (section 3).
- Lineage structure the importer guarantees but the read finds broken: J4's corrupt-stored-structure
  exception; the existing lineage read already throws at ERROR.
- Evidence sources (TraitBank, GBIF) failing: `noticeError(..., Handling.SWALLOWED)`, page degrades.
- The stored answer's Dbo read is permissive (J4): it observes its row at WARN and hands on.
- `place` and the new query methods open with `arguments(...)` checks (J7).

## Order of work

1. `place` in eol-api/eol-core, with contract tests on the seed slice (homonym, synonym, disagreeing
   family, unknown species, ambiguous genus).
2. `ModelAnswer` kernel entity; insects table, repository, mock, contract tests; rdbms migration.
3. Identification uses `place`: catalogue from the placement, page-id citations, refusal when
   unplaceable, the no-release fallback, answer stored.
4. Parent-rank descriptions from EOL facts (closes PL-13).
5. Evidence page with the EOL sections.
6. Ask again and the free-recheck rule in usage.
7. Re-identify: the student chooses which stored answer stands (D9).
8. TraitBank and GBIF sections, as those sources land.

Steps 3 onward need the DH 3.2 import on main for real data; tests run on the seed slice.

## Left to the builder

- Module placement of `EolProposedLineage` / `EolPlacement` / `EolFinding` inside the `hierarchy`
  package, and whether `place` is one rdbms select per tried name or a batched one.
- The shape of the usage operation for a free recheck, and its metric names.
- Whether the evidence query is new or a method on the existing insects read port.
- Route and template for the evidence page, and where the page links from.
- The prompt text for "ask again".
- How the observation records which answer stands (a reference on the observation, or a flag on
  the answer), within ADR-022's rule that the answer is never referenced across domains.
- A one-off report of existing catalogued ranks whose names are not EOL's accepted names (a
  placement could otherwise create a second rank beside an old synonym-named one); reconciling
  them is its own task.
- Backfilling descriptions for ranks already catalogued with the placeholder.
- Every gate in the root `CLAUDE.md`: scoped `mvn verify`, `mvn install -DskipTests && mvn
  rewrite:run`, the credential grep, the observability review.

## Calls made after the builder check (mine; Pat may overrule)

- **C1. A confirmed name meets an existing catalogue rank.** Ranks are reused by slug, as today. If
  the existing rank's parent differs from EOL's lineage, the observation still joins the existing
  rank, nothing is re-parented, and the disagreement is a finding on the page and a row in the
  one-off reconciliation report. If the accepted name is new but a rank exists under one of its
  synonyms, a new rank is created under the accepted name and the old one goes on the report. The
  30 genus names that repeat inside Insecta slug alike: the first one catalogued keeps the slug,
  and a later homonym is placed one rank higher (at its family) with an `AMBIGUOUS` finding.
  Identification never refuses over a catalogue collision.
- **C2. Where the page id lives.** On the EOL citation written for each rank (library), not as a
  new component on the insect rank records. That avoids a record-arity ripple through insects and a
  new eol-api edge on insects-api. insects-core depends on eol-api, which rule 2 already allows
  (core may import another domain's api). Ranks already in the catalogue get their citation from
  the reconciliation report task, not from this work.
- **C3. The kernel stays free of EOL.** `ModelAnswer` in `kernels/observation` stores the placement
  snapshot as plain values: the release name as text and each finding as rank, proposed text,
  kind (a kernel enum mirroring `EolFinding`'s kinds) and the resolved accepted name. The domain
  maps `EolPlacement` to it. No DAG change for the kernel.
- **C4. Missing rungs.** When the placed taxon's EOL lineage lacks an order, family or genus the
  catalogue needs (EOL has 61 insect genera with no family above them), the placement is cut to
  the deepest rank whose full chain exists, with a finding naming the missing rung. The model's
  name is never used to fill a rung.
- **C5. `place` itself fails** (a database error, or the J4 corrupt-lineage exception). The command
  notices it with `noticeError(..., Handling.SWALLOWED)` (the read's own ERROR count stands) and
  continues as when there is no current release: the model's names, no placement, "not checked
  against EOL" on the page. The vision call is already paid for, and the anti-goals say
  identification never fails because EOL is unavailable. Only an unplaceable proposal (no order
  confirmed against a working release) refuses.

## Open questions

None. Q1 (what the student can do with a recheck) is settled as D9.
