# Correct a sighting to an EOL page — design

Status: Approved by Pat, 2026-12-16. Project 1 of 2; project 2 (EOL-proposed ecology links that
sightings confirm, feeding the relationship graph) is brainstormed after this one.

## Intent

A naturalist often settles an identification outside the app, on EOL, iNaturalist and BugGuide, and ends
with an EOL page that names the organism. Pat's case: a sighting identified by vision as the genus
*Polistes* (`/insects/genera/polistes`) is, by his research, *Polistes aurifer*, EOL page
[985049](https://eol.org/pages/985049). The app should let him say so on the sighting: the sighting, its
photo tags and any shared photo move to that species, and the species joins the catalogue if it is not
there yet.

**Pat's ruling: a refinement is a correction.** It is one more way to "Correct the identification" on the
sighting page, not a separate feature, catalogue screen or admin flow. Narrowing (genus → species), widening
and moving sideways are all the same correction; the only new thing is that the target is named by an EOL
page instead of picked from the catalogue.

Why now: the species is what the ecology hangs on. Project 2 draws *P. aurifer*'s links (EOL: it visits
laurel sumac, California buckwheat, desertbroom) on the home-page graph; that needs the sighting and the
species to exist first.

## Today

- `JournalCommand.SightingCommand.correctIdentification(viewer, id, from, to)` already moves one participant,
  its interactions, its photo tags and a shared photo's public listing (share with `to`'s domain, then
  withdraw from `from`'s, same stored photo, no second review). `to` may be any rank in any domain, but
  **must be catalogued** (`UnknownParticipantException`).
- The sighting page (`ecology/sighting.jte`, "Correct the identification") offers the participant's
  catalogued ancestors and an organism search over the catalogue. *P. aurifer* is not catalogued, so the
  correction has nowhere to go.
- The identification pipeline (`IdentificationCommandImpl`) places a vision answer on EOL's Dynamic
  Hierarchy and routes it by EOL lineage to the `IdentificationReceiver` whose anchor holds it (insects,
  arachnids, plants). The receiver's `prepare`/`commit` creates the missing ranks (parents described in the
  background from EOL facts) and returns the identified rank's `EntityRef`. The receiver expects a model's
  `ProposedAnswer` (common name, description, features, confidence).
- The local EOL import knows page 985049 (`/eol/pages/985049`): *Polistes aurifer* de Saussure, 1853,
  species, lineage … Hymenoptera › Vespoidea › Eumenidae › Polistes.

## Goals

1. On the sighting page, under "Correct the identification", the owner can enter an EOL page — the URL
   `https://eol.org/pages/985049` or the bare number — and submit.
2. The app reads the page from the local EOL import, places it, routes it to the receiver that keeps that
   part of the tree, and catalogues it (with any missing ranks above it) when the catalogue does not hold it.
3. Then the existing `correctIdentification` moves the participant to it, photo and all.
4. The same works for plants and arachnids, because routing is by EOL lineage, not by insects.
5. Submitting the same page again finishes a correction that failed part way (both steps are idempotent).
6. **The naturalist may give several links** (Pat, 2026-12-16): the EOL page that names the organism, plus
   the other sources the research used (iNaturalist, BugGuide, …). The other links are kept as citations of
   the identification. **My call:** exactly one EOL page per correction names the target; two different EOL
   pages are refused; links that are not EOL pages are citations only; a correction with no EOL page and no
   picked organism is refused. Where the citations live is open question 1.

## Non-goals

- Ecology links, TraitBank "visits"/"eats" proposals, the graph (project 2).
- Searching EOL by name. The input is a page id the naturalist researched. (The genus page's "Facts from
  EOL" link, by name, lands on 31072, which is EOL's genus *Polistes* and the species' parent: there is one
  *Polistes* in the import.)
- Re-parenting catalogued ranks to match EOL. See "Existing ranks win".
- A catalogue-only admin screen. The cataloguing step is one command; a screen can call it later.

## Anti-goals

- A vision call for a correction: the naturalist already did the research. (Text-generation calls that creating a
  rank needs are allowed, gated and charged; see "Who may do it".)
- Any new path that moves a photo. The photo moves only through `correctIdentification`.
- Catalogue text that claims the vision model identified it ("Identified via vision") when it did not.

## Approaches

- **A. An EOL page field inside "Correct the identification" (picked).** Catalogue from the page through the
  identification receivers, then the existing correction. One step for the naturalist; reuses placement,
  routing, rank creation and the correction.
- **B. An admin "Add species from EOL page" screen, then the existing correction.** Same parts, two steps
  every time, and a refinement would not read as a correction. Rejected by Pat's ruling; the command A adds
  is the one B would call.
- **C. Organism search over EOL as well as the catalogue.** Rejected: searching EOL by name is what picked the
  wrong *Polistes* page; Pat's process ends in a page id.

## Design

### Flow

```
POST /journal/sightings/{id}/correct   from=<domain|rank|name>  links=<EOL page url or number, plus other source urls>
  → parse EolPageId (URL path /pages/{n} or digits; anything else refused, shown on the sighting page)
  → IdentificationCommand.catalogue(viewer, EolPageId)  → EntityRef to   (no transaction of its own across domains)
  → JournalCommand.sightings().correctIdentification(viewer, id, from, to)
```

`to` from a picked organism and `to` from an EOL page are mutually exclusive on one post; the form is a third
form in the same `<details>`, labelled "Or give its EOL page".

### Cataloguing from a page (identification)

A new method on `IdentificationCommand` (name is the builder's): given the naturalist and an `EolPageId`,
return the `EntityRef` of the catalogued rank for that page, cataloguing it first when needed.

1. Read the page from the EOL import (`EolHierarchyQuery`): canonical name, rank, lineage. Unknown page →
   refused (`IdentificationRefused` or a typed refusal; counted).
2. The rank must be one the receivers identify to: order, family, genus or species (`ProposedAnswer
   .IDENTIFIABLE_RANKS`). Anything else (subspecies, unranked clade) → refused with a message.
3. Route by the page's lineage with `ReceiverRouting` (placement is exact: it is EOL's own page, no homonym
   guess). No receiver's anchor in the lineage → refused ("EOL places this outside insects, arachnids and
   plants").
4. Hand it to the receiver through a **second entry point** that takes an EOL-placed taxon with no model
   answer (the shape is the builder's: an overload of `prepare`, or a sealed input to it). It reuses the
   receiver's rank creation and its "existing ranks win" lookups, and writes:
   - no features, no `Identification` (confidence/evidence), no follow-up turn, no extras;
   - no common name: the EOL import carries no vernaculars (`EolTaxon` has no such field), and display falls
     back to the scientific name, as `displayName()` already does. **My call**; importing vernaculars is a
     separate EOL task;
   - the identified rank is **described inline in `prepare`** from its EOL page's facts through the domain's own
     rank describer: one text-generation call, charged (see "Who may do it"). It is not queued for background
     description: the background queue takes orders, families and genera only (rule committed 0a203c334, after
     this design was first drafted). The insects and arachnids describers learn the species rank for this; the
     plants receiver already describes a species inline for its habit and cycle, and that same call now also
     gives the description. New parent ranks above it are queued as today.
5. When the catalogue already holds the rank, nothing is written and its `EntityRef` is returned.

No vision call, staging space or photo. A correction that creates a rank reserves budget for the calls it sets off (see "Who may do it").

### Existing ranks win

Only ranks below the deepest rank the catalogue already holds on the page's lineage are created; the
catalogue's own ancestors are used above it. For *P. aurifer*: genus *Polistes* is catalogued (family
Vespidae), so only the species is created, under our *Polistes*. EOL's Eumenidae is not created and nothing
is re-parented. **My call**, agreed in conversation: EOL's Dynamic Hierarchy contradicts itself here (it puts
*Eumenes* under Vespidae but *Polistes* under Eumenidae), current sources put *Polistes* in Vespidae, and a
sighting correction should not rewrite the catalogue's tree.

Builder check found the insects transaction does **not** do this today:
`InsectCatalogIdentificationTransaction.resolveParentRanks` resolves order, family, genus top-down and
inserts any family it does not find (`:150`, `:160`, `:258`), so it would insert an orphan Eumenidae and queue
it for description. Plants already uses the deepest-catalogued rule (`PlantIdentificationReceiver.java:290-313`).
**My call:** the EOL-page entry point builds the taxonomy it hands the transaction from the catalogue's own
ancestors of the deepest catalogued rank (EOL names only below it), so vision identifications keep today's
behaviour; giving vision identifications the same rule is a separate decision. Genus lookup is by slug
(`:265-267`), so no second *Polistes* arises.

### Who may do it

**Pat, 2026-12-16: VISION, charged.**

- Correcting to a page whose rank is already catalogued: the sighting's owner, as for any correction (a
  verified naturalist). No model call, nothing charged. Citations are still written.
- Correcting to a page that **creates** a rank: the owner must also hold VISION, else refused before anything
  is written (counted, with a message). The correction reserves one unit of the naturalist's usage budget
  (`IdentificationBudget.reserve`, as one identification does) immediately before the receiver's inline description
  call, after the receiver's checks of the page: a page it refuses on its data (a lineage that does not reach the
  page's rank, a binomial outside its genus, a catalogued rank missing its parent) is charged nothing. The receiver
  runs the reservation it is handed (`prepare(PagePlacement, Runnable beforeModelCall)`); a refused budget refuses the
  correction before any model call, and before anything is written. New parent ranks queued for background
  description are not charged, as with a vision identification today.

### Console

- `ecology/sighting.jte`: inside "Correct the identification", after the organism search, a small form:
  a textarea `links` (one per line; placeholder "EOL page, e.g. https://eol.org/pages/985049, then any other sources"), hidden `from`, button
  "Correct". Pico nav/details traps apply (memory: declare display/margin on new list/summary markup).
- `JournalController.correctIdentification` accepts either `to` or `links`. Refusals come back as the
  existing `?error=correct` with a message naming why (not a number, unknown page, rank not supported,
  outside the app's organisms); part-way failure as `?error=correctFailed`, "submit the same page again".
- ecology-console depends on the `identification` kernel, not `identification-api`
  (`ecology-console/pom.xml:64`). The new method on identification-api's `IdentificationCommand` adds
  ecology-console → identification-api (no cycle) and the CLAUDE.md DAG line changes with it.

### Observability

Per `docs/observability-standards.md`: each refusal counted where thrown (unknown page, rank, unroutable);
"already catalogued" observed at INFO as a decision; the background description queued as for parents.

### Tests

- Identification: a page in the test EOL hierarchy under each receiver's anchor catalogues one species
  (and missing parents), is idempotent, refuses unknown pages, unsupported ranks and unroutable lineages.
- Insects receiver: an EOL-page species under an existing genus whose EOL family differs is created under
  the existing genus; no new family.
- Journal console slice: the EOL form posts, a refused page returns to the sighting with the message, a
  success redirects to the sighting showing the species.
- Test data: no *Polistes* exists in any fixture. The test EOL hierarchy gains *Polistes* (31072) and
  *Polistes aurifer* (985049) with their real ancestry (Eumenidae, as EOL has it), and the insects catalogue
  fixture gains genus *Polistes* under Vespidae, so the "existing ranks win" test is the real case.

## Pat's rulings

1. ~~Where the citation links live.~~ **Pat, 2026-12-16: on the species page.** The links (the EOL page
   included) become library `Citation`s associated with the catalogue rank the correction lands on, shown
   publicly in its Citations list, as the vision path's "Identified via vision" EOL citation is today. Not on
   the sighting. A link already cited for that rank is not cited twice. **My call:** the citation note says it
   came from a naturalist's correction (not "Identified via vision"), and it is written whether the rank was
   new or already catalogued.
2. ~~Model calls and who may set them off.~~ **Pat, 2026-12-16: VISION, charged** (see "Who may do it").

**Ordering:** the species description uses the describers of the
[redescribe and D6 design](2026-12-16-redescribe-and-d6-design.md) (TraitBank-grounded source, citations),
which is on main.

**My call on where citations are written:** identification-core writes them through library-api's
`LibraryCommand.attributeCitation` once the receiver returns the rank, so the three receivers carry no copy of
it (identification-core → library-api is a new DAG edge, allowed by rule 2).

## Left to the builder

Method and type names; the receiver's second entry point shape; where EOL page parsing lives (a static
factory on `EolPageId` is natural); how the vernacular is read from the import; exact messages.

## Follow-ups (not this project)

- Project 2: EOL-proposed ecology links (TraitBank visits/eats → proposed life-stage links), confirmed by the
  naturalist's sightings, drawn on the graph.
- The genus page's "Facts from EOL" link resolves *Polistes* by name to page 31072; a catalogued rank could
  remember its EOL page.
- The Vespidae/Eumenidae disagreement, if Pat wants the catalogue to show EOL's family.
