# EOL TraitBank as its own model: design

**Date:** 2026-12-09
**Status:** Draft for Pat's review. Not approved. Uncommitted until Pat says so.
**Data research:** `~/dev/eol-data/profile.md` (the Feb 2024 CSV dump, every number from a full pass;
outside the repo in `~/dev/eol-data`, never committed), `~/dev/eol-data/neo4j-june-2026.md` (the June 2026 Neo4j dump: counts,
consistency check, half-loaded sources), `~/dev/eol-data/eol-attribution-findings.md` (what eol.org shows).
**Related:** `docs/plans/2026-12-08-eol-dynamic-hierarchy-design.md` (the DH; this design follows its
shape), the eol-identification design (how identification uses traits; out of scope here),
`docs/hosting-readiness.md` (two items added by this effort).

## Why

EOL's TraitBank (the "Data" tab on eol.org pages) holds structured facts about organisms: where they
are recorded, their habitat, body size, growth form, trophic guild, conservation status, and about 500
other kinds of fact, each from a named source. Pat wants the whole of it in the app, modelled in EOL's
own terms, and browsable:

- "I think the trait data would be interesting to browse and would like to suggest we download the
  entire dataset and model it."
- Browsing starts **from taxa**, and from **any EOL taxon, the whole tree**, not only the ones in our
  catalogue.
- "We should be able to browse both EOL and Taxon. This will be a new UX console; they should also be
  part of the search index."
- On licences: "this should be a concern we can resolve. The entire purpose of this app is to present
  data with citations and references."

The eol-identification design will also give TraitBank habitat and recorded countries to the model as
context when it writes descriptions. That use is its design, not this one; this one makes the data
available through read ports.

## Pat's rulings (2026-12-09)

- The **whole dataset** is imported, not a subset. Trimming is looked at before production (hosting
  checklist).
- A taxon page shows its **own facts plus inherited ones** (EOL's inferred records). No summaries of
  what lies below a higher taxon, for now.
- **Everything goes into the Docker stack's Postgres** for now, as the DH does, and **the trait data is
  hosted on the server** ("host the trait data on the server"), so the browser, search and
  identification work on the public app.
- **Snapshot: the June 2026 Neo4j dump** ("use the June 2026 Neo4j dump"), replacing the Feb 2024
  CSVs. Neo4j runs only on the laptop as an export step; it is not a production database. See
  "Snapshot". **TRY's facts, missing from that dump, are lost for this release** ("accept the loss");
  no mixing of snapshots.
- **Search: option S1** (below).
- **The repository is an anti-corruption layer between the database and the model:** "the database
  should be optimized for storage and performance while the entity model is designed for the
  [ubiquitous language]". So `citation` and `source` get their own de-duplicated tables now, decided in
  the design rather than left to measurement; the schema is shaped for storage and query speed, and the
  records in `eol-api` for EOL's vocabulary. The rdbms DBOs and mappers translate; no table shape leaks
  into an api record. See "Model and storage differ on purpose".
- **One entity may decompose into several database objects** ("one entity may decompose into multiple
  database objects"): `EolTrait` is stored across `trait`, `source`, `citation`, `remark`, `method`,
  `subject_name` and `literal`, and the repository assembles it on read and decomposes it on write.
  One table per entity is not a constraint.
- **Numeric keys inside the database** ("the database can choose numeric keys over guids if they are
  able to reduce storage"): internal primary and foreign keys are `BIGINT`/`INT`/`SMALLINT` identities,
  chosen by table size. They live only in the DBOs and mappers and never appear in an api record
  (ADR-022 holds: no `PersistenceId` in Java). Each record's `EntityName` is stored once, as a unique
  column, where a lookup by name needs it.
- **No EOL data is committed to the repo**, only the process and structure (and a small test sample,
  below).
- **Licence and attribution are a requirement the design delivers:** every fact shown names its source,
  links back, and states the licence.
- Neo4j: curiosity, not a production store. Postgres serves the app (Claude's recommendation; Pat agreed
  the split).

## Goals

1. A domain model of TraitBank in EOL's vocabulary: trait records, their metadata, the term
   vocabulary, source resources with licence, inherited records, and the release.
2. An importer that loads a TraitBank release into Postgres and swaps it in whole, as the DH importer
   does.
3. Per-source attribution and licence for every record.
4. A console of its own to browse EOL: search a name, open any EOL taxon, walk its lineage and
   children, and read its facts with their sources. Reachable from our catalogue taxa too.
5. EOL taxa findable from the app's search.
6. A notice when EOL publishes a newer TraitBank, without the app downloading anything.

## Non-goals

- How identification uses traits (the eol-identification design).
- Summaries of descendants on higher taxa ("recorded in 87 countries across 412 species").
- Editing, correcting or curating EOL's facts. Licence overrides are the one thing we curate (below).
- Browsing by kind of fact across taxa ("all forest-dwelling insects"). The model keeps the term
  hierarchy so this can come later.
- Vernacular names.

## Anti-goals

- Any fact shown without its source.
- Copying trait facts into our curated domains (insects, plants, arachnids), or our data into EOL's.
- A per-fact or per-page walk that the N+1 gate would catch: a taxon page is a handful of selects.
- The app downloading a release by itself. It only reads Zenodo's small record metadata.

## What the data is (summary of the profile)

- **Feb 2024 CSV dump** (Zenodo concept 13253972; records 13253973, 13305577 and 22129810 are the same
  bytes, re-uploaded): 11,394,558 trait records on 1,223,586 EOL pages, 517 predicates, 751 resources (17 records carry no
  resource id);
  6,567,571 metadata rows (1,119,172 distinct metadata records, mostly references shared by many
  records); 12,077,007 inherited links from 39,467 records; 11,298 terms with a parent hierarchy.
  7.8 GB of CSV.
- **June 2026 Neo4j dump, the one imported** (Zenodo 22927080, CC-BY-4.0,
  `graph.db-20260626-170239-neo4j-v5.2.30.dump`, 15 GB, md5 `464bf234…`; made by Neo4j 5.26.30, standard
  record format; 57 GB once loaded). 23.5M trait nodes, of which **19.64M are whole** (on a page, from a
  resource, with a predicate) across 755 resources; 13.3M inherited links; 47.5M metadata nodes, 24.0M of
  them attached to records through 32.7M links; 11,308 terms; 8.2M pages; 3.5M vernacular names (not
  imported). Against Feb 2024: 749 resources in both, 6 new (GloBI interactions 2.98M, GBIF data coverage
  1.40M, iNaturalist data coverage 0.52M, GGBN 0.16M, …), 3 gone; page-valued facts grow from 4.6k to
  5.7M, mostly GloBI's "eats", "pollinates", "parasite of". New per-record links: sex (409k), life stage
  (469k), statistical method (2.77M), and people (compiler 3.1M, contributor 218k, determined by 59k,
  each a term, usually an ORCID). **The dump is damaged and partly half-loaded**: see "Snapshot".
- Records key to taxa by **EOL page id**. 96.5% of Feb 2024 pages exist in DH 3.2 (insects 99.9%,
  arachnids 96%, plants 91%).
- Value kinds: a term URI (8.5M), a measurement with units (2.1M; normalised to EOL's standard units on
  1.9M), free text (0.8M), another page (4.6k, e.g. "eats").
- Record ids (`eol_pk`) are unique and are valid slugs once lowercased (max 32 characters):
  `R573-PK211621440` (R = the resource's *repository* id, not its resource id) or a 32-hex hash.
- Distribution is country level (geonames), plus realms, ocean basins and some states; habitat is ENVO
  terms. No range maps.
- Records per page: median 4, 99th percentile 84, maximum 2,348; one kind of fact on one page reaches
  1,901. Inherited links per page: median 5, maximum 26. So a page shows the first few of each kind and
  pages the rest.
- The DH seed slice's pages have records: *Apis mellifera* 356 (+3 inherited), *Quercus agrifolia* 155,
  *Danaus plexippus* 78, Araneae 7, *Stagmomantis californica* 6 (+8 inherited), several from CC0 or
  CC-BY sources (Wikipedia 413, national checklists 239, 54), enough for the test sample.
- **No licence on any record or resource** in either dump. The June dump as a whole is CC-BY-4.0 on Zenodo.

## Approaches considered

**Where the model lives:**

| | Approach | Trade-off |
|---|---|---|
| **A** | **A `traits` sub-package in the existing EOL modules (`eol-api`, `eol-core`, `eol-repository-test`, `eol-repository-rdbms`), its own Postgres schema `eol_traits`, its own release** | **Picked** (Claude's call, following the DH design's approach A). TraitBank is EOL's data, keyed by `EolPageId`, which lives in `eol-api`. A separate package and schema keep it a bounded context of its own: its own vocabulary, its own release lifecycle, no table shared with the hierarchy. The traits query impl reads the hierarchy only through `EolHierarchyQuery`. |
| B | A separate `eol-traits-*` module family | Four more modules and a second api for one external source, for no rule it satisfies. |

**Which store serves the app:**

| | Approach | Trade-off |
|---|---|---|
| **P** | **Postgres, loaded by the importer** | **Picked** (Pat agreed 2026-12-09). One database to host, back up and monitor; the existing repository, contract-test, seeding and drift patterns; the page reads are indexed lookups. |
| N | Neo4j in production, loading EOL's dump as-is | No import step, EOL's model untouched, Cypher. But a second database server (JVM, memory, disk, backups, security), a join with the DH in Java on every page, and no adapter or test patterns to follow. Kept as a laptop tool for extraction and exploring. |

**What a new release does to the old one:** replace, by schema swap, exactly as the DH (R1 there).

**How storage relates to the model** (Pat's ruling, 2026-12-09):

| | Approach | Trade-off |
|---|---|---|
| **L** | **Tables shaped for storage and speed (integer ids, de-duplicated text, link tables); records shaped for the ubiquitous language; the rdbms repository translates** | **Picked by Pat.** The model reads as EOL's domain (a record has a predicate URI, a value, a source, a citation), and the 11M-row table stays narrow. Costs a few joins in the mappers and a de-duplication step in the importer. |
| M | Tables mirror the records one to one | Simplest mappers, but every repeated citation, method and subject name is stored millions of times: about 2.4 GB more for `citation`, `method`, `remarks`, `literal` and `scientific_name` alone. |

**Search:** S1, below (Pat). **Snapshot:** June 2026 Neo4j dump (Pat), below.

## Snapshot: the June 2026 Neo4j dump (Pat, 2026-12-09)

The importer reads **one input format, the TraitBank CSV set** (`traits.csv`, `metadata.csv`,
`trait_metadata.csv`, `inferred.csv`, `terms.csv`, `term_parents.csv`, `resources.csv`), mapped by
header name. For June 2026 an **export step** makes that set from the dump; the importer never talks to
Neo4j. The Feb 2024 CSVs stay a fallback the same importer can read, with an adapter for their column
names.

### The export step (laptop only, by hand, once per release)

`apps/eol-importer/src/main/neo4j/export-traitbank.sh` (with its Cypher beside it):

1. Check the dump's md5 against Zenodo's `signatures-md5.txt`.
2. Load it into a throwaway `neo4j:5.26-community` container whose data folder is under `temp/` (57 GB),
   `neo4j-admin database load --from-stdin` after the dump's 11-line text header. No format migration
   happens (checked: the store opens as-is, `standard-1.1`).
3. Run `neo4j-admin database check` and keep its summary with the export: the counts of inconsistent
   records are the release's damage baseline (below).
4. Start the server bound to `127.0.0.1`, authentication off, and export with Cypher, **reading every
   relationship from the `Trait` end**, in batches by node id, with `CALL { … } IN TRANSACTIONS OF n ROWS
   ON ERROR CONTINUE REPORT STATUS`. A batch that fails is retried one node at a time; a node that still
   fails is written to `unreadable.csv` with the error, not exported. *Builder:* page → trait traversals
   (and `MATCH ()-[r:type]->()` over a whole type) cross broken chains and abort, so no export query may
   start from `Page`.
5. Write `source.txt` (dump file name, md5, snapshot date `2026-06-26`, Neo4j version, check summary,
   counts exported per file, unreadable count) beside the CSVs. Compress for the copy to the VM.

The snapshot date comes from the dump's file name and is the release version (`traits-2026-06-26`).
A broken chain shows up in one of two ways: Neo4j throws ("NOT PART OF CHAIN", "neither first nor
second node"), or a link is simply not seen from one end (most of the damage is "the target node does
not have a relationship chain", so a resource or term cannot see its traits, while the trait still sees
its resource). Neo4j checks endpoints as it walks, so a walk never hands back another node's link.
Reading from the `Trait` end avoids most of it: a full pass over every trait node checking its page,
resource and predicate links ran to the end without an error. A link missed this way makes the fact
incomplete, so it is rejected and counted, never imported wrong.

### What the dump holds that the importer must not trust

**Store damage** (`neo4j-admin database check`, the same with the producing release 5.26.30 and with
5.26.35, so it is in the dump, not in our load): 499,858 inconsistent relationship records (about 384k
relationships, on about 16k nodes) and 8 wrong count-store entries, out of about 190M relationships. By
type: resource links 323k, metadata links 56k, page → trait 8k, the rest under 4k each. Effect: some
traversals abort, and counts read from the count store disagree with counts by traversal.

**Half-loaded sources** (data, not damage: the pattern follows whole resources, far beyond the damaged
records). 19.64M of 23.5M trait nodes are whole; the rest:

| Resource (repository) | Trait nodes | Whole | What the rest lacks |
|---|---|---|---|
| Global Biotic Interactions 396 (R20) | 5.82M | 2.98M | 2.83M on a page with no resource and no predicate |
| TRY summarized records 504 (R578) | 481k | 5k | 377k no page; 99k nothing |
| GBIF data coverage 1178 (R1220) | 1.52M | 1.40M | 118k missing one or more links |
| iNaturalist data coverage 1177 (R1219) | 651k | 522k | 129k no page |
| North American Flora 1070 (R1124) | 196k | 96k | 100k no resource, no predicate |
| BHL data coverage 1181, TRY database summary 1183 | 99k each | 0 | attached to nothing |
| GGBN 1180, Wikipedia inferred 413, two small ones | | | under 5k each |

Unattached metadata (23.4M nodes) is mostly references and occurrence fields no record points to,
left over from records EOL removed. Nothing is lost by skipping it.

**What follows for the import.** Only whole facts are imported. Every other trait node is rejected and
counted by reason and resource (`no-page`, `no-resource`, `no-predicate`, `unreadable`), and the report
lists, per resource, records exported against records whole. Expected on 2026-06-26: 19.64M imported,
about 3.87M rejected (the table above), unreadable no more than the ~16k damaged nodes. A count far from
those means the export is wrong: stop and look before promoting, as the DH's repair counts do.

**What the June snapshot costs against Feb 2024.** TRY's 527k plant trait facts (resource 504) drop out:
in June they sit on no page. Wikipedia inferred falls from 193k to 109k and North American Flora is half
there. **Pat accepted the loss (2026-12-09).** No mixing of snapshots: a release is one Zenodo record,
or the release story and the report stop meaning anything. The report names the losses, and the
release watch picks up a later dump that repairs them.

## The model (`eol-api`, package `com.naturalist.authority.eol.traits`)

All in EOL's language. Standalone types carry the `Eol` prefix (ADR-020 §5).

| Type | Kind | Components / meaning |
|---|---|---|
| `EolTraitName` | `EntityName` (max 32) | `eol_pk` lowercased: `r573-pk211621440` or 32 hex. `EolTrait.traitPk()` gives EOL's form back (`R573-PK211621440`; hex unchanged) for record links |
| `EolTrait` | `NamedEntity<EolTraitName>` | one trait record: `name`, `EolPageId page`, `EolResourceName resource`, `EolTermUri predicate`, `EolTraitValue value`, `@Nullable String scientificName` (the source's name for the subject, HTML stripped at import), `@Nullable String source` (the source's own link; usually a URL, sometimes free text), `@Nullable String citation`, `@Nullable String method`, `@Nullable String remarks`, `@Nullable String sampleSize`, `@Nullable EolTermUri sex`, `@Nullable EolTermUri lifeStage`, `@Nullable EolTermUri statisticalMethod`, `Set<EolTermUri> compilers`, `Set<EolTermUri> contributors`, `Set<EolTermUri> determinedBy` (people, as terms whose URI is usually an ORCID; new in June 2026) |
| `EolTraitValue` | sealed `ValueObject` | `TermValue(EolTermUri term)`; `Measurement(String measurement, @Nullable EolTermUri units, @Nullable BigDecimal normal, @Nullable EolTermUri normalUnits)` (the source's value kept verbatim; the normalised one parsed); `Literal(String text)`; `PageValue(EolPageId page)` |
| `EolMetadataName` | `EntityName` (max 32) | metadata `eol_pk` lowercased: `reference-145775814`, `metatrait-…`, `trait-…`, `occurrencemetadatum-…` |
| `EolTraitMetadata` | `NamedEntity<EolMetadataName>` | extra facts about records, shared across records: `EolTermUri predicate`, `EolTraitValue value` (no `PageValue`). References (5.5M links, ~1M distinct) are the main use; also measurement date, locality, contributor, body part, life stage |
| `EolTermUri` | `NamedValue<String>` | a term's URI, EOL's own identifier for it (predicates, values, units). Records refer to terms by URI, as they refer to taxa by page id |
| `EolTermName` | `EntityName` (max 24) | *Claude's call:* `t-` + the first 20 hex of SHA-256 of the URI. A URI cannot be a slug, and terms need a stable `NamedEntity` key for the repository machinery; the URI stays the reference everything uses |
| `EolTerm` | `NamedEntity<EolTermName>` | `name`, `EolTermUri uri` (`@EntityIdentifier`), `String label` (terms.csv `name`), `@Nullable Kind kind` (`MEASUREMENT`, `ASSOCIATION`, `VALUE`, `METADATA`; blank on 30 terms), `Set<EolTermUri> parents` (from term_parents; a term can have several, e.g. an ecoregion → biome and continent) |
| `EolResourceName` | `EntityName` (max 24) | `resource-` + EOL's numeric resource id (`resource-499`) |
| `EolResource` | `NamedEntity<EolResourceName>` | a source dataset: `name`, `int resourceId`, `String title` (EOL's resource name; the dump's `Resource.name`), `@Nullable String partner`, `@Nullable WebAddress partnerHome`, `@Nullable String description`, `@Nullable Integer repositoryId`, `@Nullable String zenodoRecord`, `EolLicence licence`, `EolLicence.Origin licenceOrigin` |
| `EolLicence` | `NamedValue<String>` | an open vocabulary of SPDX-style ids: `cc0-1.0`, `cc-by-4.0`, `cc-by-sa-4.0`, `cc-by-nc-4.0`, `public-domain`, `unknown`. `Origin` is `ZENODO` (from the resource's Zenodo record), `CURATED` (our overrides file), `NONE` |
| `EolTraitReleaseName` | `EntityName` | `traits-2026-06-26` |
| `EolTraitRelease` | `NamedEntity<EolTraitReleaseName>` | `name`, `LocalDate snapshot`, `String zenodoRecord`, `String archiveMd5`, `@Nullable EolLicence licence` (the release's own, CC-BY-4.0 for June 2026), `Instant importedAt`, `long traitCount`, `long metadataCount`, `long inferredCount`, `long resourceCount` |
| `EolAttribution` | `ReadModel` | what a page shows under a fact: resource title and partner, licence (label and link to the licence deed), the source link (`source` when it is a URL), the EOL record link (`https://eol.org/records/<traitPk>`; *builder: confirm the hex-pk form resolves too*), and the reference texts from the record's metadata |
| `EolPageTraits` | `ReadModel` | one taxon's facts for the browser: `EolPageId page`, `List<Group> groups`, one per predicate, each `Group(EolTerm predicate, int ownCount, int inheritedCount, List<Entry> first)` where `Entry(EolTrait trait, @Nullable EolPageId inheritedFrom, EolAttribution attribution)`; `first` holds the first few entries of each group, the rest are paged |

**Inherited records.** `inferred.csv` says "record R also applies to page P". It is stored as links
(`inferred(page_id, trait_id)`), never as copies of the record, and the page view shows such an entry
with `inheritedFrom` set to the page the record sits on.

**Pages missing from the DH.** A record whose page is not in the live DH (3.5% of Feb 2024 pages) is
still imported. The report counts those pages. The browser reaches them only by direct address, and
shows the source's scientific name as the heading with a note that EOL's current tree no longer has the
page.

## Licence and attribution

EOL's terms say every contributor shares under "at least one of the creative commons licenses that allow
re-use", but neither the dump, eol.org's record pages, nor `resources.json` (rights fields null on all
1,102) names the licence per source. So the licence comes from three inputs, in order:

1. **EOL's resource list**, `resources.json` from eol.org (1,102 resources: id, name, partner, homepage,
   repository id). eol.org is behind a bot check, so Pat saves it from a browser once per release
   (already done once: `~/dev/eol-data/eol-resources.json`). It covers 750 of the 751 resources the
   Feb 2024 records use. The June dump's own `resources.csv` (1,058 resources, 755 used) gives each
   used resource a name and repository id, so `resources.json` adds only partner and homepage.
2. **Each resource's Zenodo record** (EOL's Zenodo community, related identifier
   `https://eol.org/resources/<id>`). Of the 751: 742 have one; licence CC0 on 271, CC-BY-4.0 on 123,
   "not specified" on 348 (52% of records), none on 9 (6% of records, including TRY, 504).
3. **Our overrides file**, `licences.tsv`: resource id, licence, origin note (e.g. "USDA work: US public
   domain", "TreatmentBank: CC0 per Plazi"). This is our curation, not EOL's data, so it is committed
   (with the importer's resources). *Pat to confirm.*

A script (`apps/eol-importer/src/main/python/resource_licences.py`, run by hand) reads 1, queries 2 over
Zenodo's public API, and writes a proposal for 3 listing every resource still `unknown` with its title
and partner, so Pat can fill it in. The importer itself still downloads nothing: it reads
`resources.json`, the Zenodo answers the script saved, and `licences.tsv`.

**Two licences on every fact.** The June 2026 dump is published on Zenodo under **CC-BY-4.0**, as
EOL's compilation; each source dataset inside it keeps its own licence (above), and the dump's
`Resource` nodes carry none (only name, description, resource id and repository id), so the three
inputs above still decide it. Both are honoured: the per-source licence on each fact's attribution, as
designed, and EOL's compilation credit once per page and on `/eol` and `/eol/resources`:
"Trait data from EOL TraitBank, snapshot 2026-06-26, CC BY 4.0", linking to the Zenodo record and the
licence deed. `EolTraitRelease` carries `@Nullable EolLicence licence` (`cc-by-4.0` for this release,
read from the Zenodo record by the export step's notes, not guessed) for that line. *Claude's call:*
CC-BY-4.0 on the compilation does not relicense a source whose own licence is unknown; such a source
still shows "licence not stated by EOL". It may be shown with that credit (Pat, 2026-12-31).

What the app shows: every fact carries its `EolAttribution`. A resource whose licence is `unknown` is
shown with "licence not stated by EOL" until the overrides file settles it. That does not block going public (Pat,
2026-12-31); the [hosting checklist](../hosting-readiness.md) says what does.

**Where this meets the citation model.** Trait facts are not stored as library `Citation`s (11M of
them). The browser renders `EolAttribution` through one shared fragment. When identification folds a
fact into a description, it cites it as an `OnlineSource` pointing at the EOL record link; `Citation` has
no licence today, so that design decides whether `OnlineSource` gains one.

## Read ports (`EolTraitQuery`, public namespace interface)

Nested per ADR-020, in `com.naturalist.authority.eol.traits`.

| Port | Returns | Notes |
|---|---|---|
| `PageTraitsQuery.forPage(EolPageId)` | `Optional<EolPageTraits>` | own + inherited, grouped by predicate, the first few of each group. Empty when the page has no records at all. A fixed number of selects: group counts, first entries, their resources, terms and metadata, each batched |
| `TraitQuery.forPage(EolPageId, EolTermUri predicate, PageRequest)` | `Page<EolTrait>` | one kind of fact on one page, own then inherited, paged |
| `TraitQuery.attributions(Set<EolTraitName>)` | `AttributionCollection` | batched |
| `TermQuery.byUris(Set<EolTermUri>)` | `TermCollection` | batched |
| `ResourceQuery.getByName(EolResourceName)` | `Optional<EolResource>` | inherited from `EntityQuery` |
| `ResourceQuery.all(PageRequest)` | `Page<EolResource>` | for the sources page |
| `ReleaseQuery.current()` | `Optional<EolTraitRelease>` | |
| `ReleaseStatusQuery.status()` | `EolTraitReleaseStatus` | the watch, below (not built yet: order-of-work item 9) |

For identification (its design will name exactly what it needs; not built yet): `TraitQuery.forPages(Set<EolPageId>,
Set<EolTermUri> predicates)` returning a collection, batched, so it can ask for habitat and distribution
of a few candidate taxa in one call.

**Repositories** (`EolTraitRepository`, package-private namespace class): `TraitRepository`,
`MetadataRepository`, `TermRepository`, `ResourceRepository`, `ReleaseRepository`, each reading only its
own tables (domains/CLAUDE.md). The query impls compose them. Production never writes through them: the
importer bulk-loads with `COPY`.

## Storage (`eol-repository-rdbms`, `schema/eol-traits.sql`, schema `eol_traits`)

Its own schema, swapped as a unit like `eol_hierarchy`. Shaped for storage and query speed (Pat's
ruling, approach L): the 11M-row `trait` table holds only fixed-width columns and integer references;
every text that repeats lives once in a table of its own.

```
resource        id INT PK (EOL's resource id), slug UNIQUE, title, partner NULL, partner_home NULL,
                description NULL, repository_id NULL, zenodo_record NULL, licence, licence_origin
term            id INT identity PK, slug UNIQUE, uri UNIQUE, label NULL, kind NULL
term_parent     term_id FK, parent_id FK, PK (term_id, parent_id)
source          id INT identity PK, text            — the source's own link, one row per distinct value
citation        id INT identity PK, text
remark          id INT identity PK, text
method          id SMALLINT/INT identity PK, text
subject_name    id INT identity PK, text            — the source's scientific name, HTML stripped
literal         id INT identity PK, text            — free-text values, only on records whose value is text
trait           id BIGINT identity PK, trait_pk VARCHAR(32) UNIQUE (the slug), page_id BIGINT,
                resource_id INT FK, predicate_id INT FK term, value_kind CHAR(1) (T, M, L, P),
                value_term_id INT NULL, object_page_id BIGINT NULL, literal_id INT NULL,
                measurement VARCHAR NULL (verbatim), units_id INT NULL,
                normal_measurement NUMERIC NULL, normal_units_id INT NULL,
                subject_name_id INT NULL, source_id INT NULL, citation_id INT NULL,
                remark_id INT NULL, method_id INT NULL, sample_size VARCHAR NULL,
                sex_id INT NULL, life_stage_id INT NULL, statistical_method_id INT NULL
                index (page_id, predicate_id)
trait_person    trait_id FK, role CHAR(1) (C compiler, N contributor, D determined by),
                term_id FK, PK (trait_id, role, term_id)
metadata        id INT identity PK, metadata_pk VARCHAR(32) UNIQUE, predicate_id FK, value_kind,
                value_term_id NULL, literal_id NULL, measurement NULL, units_id NULL
trait_metadata  trait_id FK, metadata_id FK, PK (trait_id, metadata_id)
inferred        page_id BIGINT, trait_id FK, PK (page_id, trait_id)
release         id identity PK, name UNIQUE, snapshot, zenodo_record, archive_md5, imported_at,
                trait_count, metadata_count, inferred_count, resource_count
```

**Keys.** Every table's primary key is a numeric identity sized to the table: `BIGINT` for `trait`
(19.6M); `INT` for `source`, `subject_name`, `metadata`, `citation`, `remark`, `literal` and `term`;
`SMALLINT` for `method`; and EOL's own number for `resource`. The 11M-row tables (`trait`, `inferred`,
`trait_metadata`) carry only numeric foreign keys: 4 bytes for a term, resource or text reference
instead of a URI or a 24-character slug, and 8 for a record reference instead of its 32-character slug.
The `EntityName` slugs (`trait_pk`, `metadata_pk`, `term.slug`, `resource.slug`) are stored once each,
unique, for `getByName` and record links. *Claude's call:* `trait_pk` stays a `VARCHAR(32)` slug.
Packing it into numbers (repository id + `INT`, record number + `BIGINT`, or 16 bytes for the hex
form) was considered: it saves about 0.15 GB (2–3%), and costs a second key shape in the mapper and
the importer.

**Why each text table** (measured on the Feb 2024 dump, `~/dev/eol-data/profile.md`):

| Column | Records with it | Stored per record | Distinct values | Stored once |
|---|---|---|---|---|
| `citation` | 3.9M | 1,514 MB | 117k | 20 MB |
| `source` | 10.0M | 1,974 MB | 5.3M | 1,698 MB |
| `remarks` | 3.2M | 326 MB | 110k | 28 MB |
| `method` | 1.5M | 156 MB | 2.4k | <1 MB |
| `scientific_name` | 11.4M | 345 MB | 2.5M | 78 MB |
| `literal` | 9.3M | 344 MB | 6.0k | <1 MB |

- `citation`, `remarks`, `method`, `scientific_name` and `literal` shrink 4 to 300 times: tables of their
  own. `remarks` follows the same rule (Claude's call; Pat asked that it be considered).
- `source` saves only 15%: most sources are per-record links ending in a unique id
  (`http://www.gbif.org/occurrence/<n>`). It still gets its table, per Pat's ruling, which keeps `trait`
  narrow. Splitting links into a shared prefix and a tail was measured and rejected: the tails are 1.3 GB
  of the 1.7 GB, so it saves another ~10% for an extra join.
- `literal` on records whose value is a term only repeats the term's URI (8.5M records): it is not
  stored at all. Only text values (0.8M records) keep one, through `literal`.
- `resource_pk` is empty on every Feb 2024 record; in June it is set (e.g. a hash plus `_GGBN`) but
  means nothing outside the source's own harvest, so it is not stored. Units are term links in June
  (`units_term`, `normal_units_term`), as the model already has them.
- The text tables carry no unique index on the text: the importer de-duplicates in staging (by hash,
  then by exact text), and nothing at run time looks a text up by value.

**Size estimate (June 2026, with the text tables and numeric keys):** scaled from the Feb 2024
measurements to June's counts: `trait` (19.6M) about 4.5 GB with its indexes, `source` about 3.5 GB,
`inferred` (13.3M) about 1 GB, `metadata` (24M) and `trait_metadata` (32.7M) about 3 GB,
`trait_person` (3.4M) about 0.2 GB, the other text tables about 0.6 GB, so **about 11–14 GB** (Feb 2024
would have been 6–8 GB). The text-table shrink ratios were measured on Feb 2024 only. *Builder:* measure after the
local import and write the real number here and in the hosting checklist.

`page_id` is not a foreign key to `eol_hierarchy`: the two release independently, and 3.5% of pages
miss.

## Model and storage differ on purpose

The records in `eol-api` say what EOL means; the tables say how it is stored. The rdbms repository's
DBOs and mappers translate, and nothing below leaks into an api record:

| In the model (`eol-api`) | In the database (`eol_traits`) |
|---|---|
| a record refers to terms by `EolTermUri` (predicate, value, units) | integer `term.id` columns; the mapper joins `term` for the URI |
| a record refers to its source dataset by `EolResourceName` (`resource-499`) | `resource_id INT`, EOL's own number |
| `EolTraitValue` is a sealed type: `TermValue`, `Measurement`, `Literal`, `PageValue` | one `value_kind` letter and nullable columns; the mapper builds the right permit and rejects an inconsistent row (observed, J4: handed on, the consumer decides) |
| `source`, `citation`, `remarks`, `method`, `scientificName` are plain strings on `EolTrait` | integer ids into de-duplicated text tables, joined by the mapper |
| a text value is `Literal(String text)` | `literal_id` into `literal`; term values keep no literal |
| `EolTerm.parents` is a `Set<EolTermUri>` | the `term_parent` link table |
| an inherited fact is an `Entry` with `inheritedFrom` set | the `inferred (page_id, trait_id)` link table; the record itself is stored once, on its own page |
| `EolAttribution.references` lists reference texts | `trait_metadata` links to `metadata` rows whose predicate is the reference term |
| `EolTraitName` is the slug, `traitPk()` gives EOL's form | `trait_pk` stores the slug |
| `EolTerm.name` is the hashed slug | `term.slug`, kept only so the repository machinery has a key |

`EolTrait` is one record in the model and seven tables in the database: the repository assembles it
on read (one select with joins to the text tables, batched by page) and decomposes it on write (the
seeder's inserts go through it; the importer bulk-loads the same shape with `COPY`).

The mock repositories (`eol-repository-test`) hold the records as the model has them; only the rdbms
adapter knows the table shape. The contract tests run against both, so the translation is tested by
the same tests as the reads.

## The importer (`apps/eol-importer`, new commands beside the DH's)

Same shape and lifecycle as the DH: `load` builds `eol_traits_next` in one transaction and touches
nothing live; `promote`, `rollback`, `drop-previous` rename schemas. *Builder:* the DH commands take
`--schema`; add a `traits` subcommand family (`eol-importer traits load …`) or a `--dataset traits`
switch, whichever reads better in `EolImporter`.

```
eol-importer traits load --archive <the file downloaded from Zenodo> --md5 <its md5 on Zenodo>
                         --dir <TraitBank CSV set> --snapshot 2026-06-26 --zenodo-record 22927080
                         --resources <resources.json>
                         --zenodo-resources <saved answers> --licences <licences.tsv>
eol-importer traits promote | rollback | drop-previous
```

`load`:
1. Digest `--archive` (the Zenodo file as downloaded: the Neo4j dump, or the CSV zip) and refuse if it
   differs from `--md5`; that md5 is the release's `archive_md5`, and the watch compares Zenodo's file
   checksums with it. The CSVs themselves come from `--dir` (exported from the dump, or unzipped); read
   each file's header and refuse if a required column is missing. *Claude's call:* the importer cannot
   prove the exported CSVs came from that archive; the export script writes the archive's md5 into a
   `source.txt` beside the CSVs, and `load` refuses when it disagrees with `--md5`.
2. Load resources (with licences) and terms first, then stream `traits.csv`, `metadata.csv`,
   `trait_metadata.csv` and `inferred.csv` through `COPY` into unkeyed staging tables; resolve ids by join, as the DH does.
   Never hold a file in memory.
3. Validate each row and count rejections by reason through the Observer, first examples in the report:
   bad `eol_pk`, non-numeric page id, no page, no resource, no predicate (the half-loaded sources),
   unreadable in the export (from `unreadable.csv`), unparseable normal
   measurement, metadata pointing at a missing record, inferred link to a missing record. Metadata no
   imported record points to is not loaded, and counted.
4. Structure checks, any failure aborts with nothing promoted: record ids unique; every predicate, value
   term and unit term exists (unknown URIs are added as label-less terms and counted, not rejected:
   EOL's vocabulary is open); every metadata link and inferred link reaches a record. *Claude's call:* a
   resource id that `resources.json` lacks (1 in Feb 2024) gets a placeholder resource, titled "EOL
   resource <id>", licence `unknown`, linked to `eol.org/resources/<id>`, and is counted and listed in the
   report; so every fact still names a source and links back. A record with no resource id at all (17
   in Feb 2024) is rejected and counted: it cannot be attributed.
5. Write the report to `temp/eol-import/traits-<snapshot>-report.md`: the export's `source.txt`
   (dump, md5, consistency-check summary); counts by value kind, by predicate (top 50) and by resource,
   with exported against whole per resource; pages not in the live DH; resources by licence and origin, with
   every `unknown` one listed; rejections; and, against the live release, records added, removed and
   changed, and resources added and removed.
6. Write the release row last.

After `promote`, nothing is cached to refresh: trait reads are not snapshotted.

**Importer IT:** as the DH's, in scratch schemas `eol_traits_it_<random>` on the standing test database,
from a fixture CSV set built from the seed slice with **columns shuffled** and one row of each rejection
reason, compared column by column with the standing database's `eol_traits`, which the seeder wrote
through MyBatis from the same slice.

## Test data (`eol-repository-test`)

Real records, but **only from CC0 and CC-BY sources**, each carrying its attribution, because the repo is
public under Apache-2.0 and share-alike or non-commercial sources would not sit well in it. Extracted by a
one-off script kept with the importer's test sources, into `eol/eol-traits.json`,
`eol-trait-metadata.json`, `eol-terms.json`, `eol-resources.json`, `eol-trait-releases.json`, and an
inherited-links file. About 50 records, taken from the June 2026 export, on the pages already in the DH seed slice (*Apis mellifera*
1045608, *Danaus plexippus* 2682739, *Stagmomantis californica* 396549, Araneae 166, *Quercus
agrifolia* 1151806), covering: a term value, a measurement with normalised units, a literal, a page
value (a GloBI interaction, if its source is CC0 or CC-BY), metadata references, an inherited record,
sex and life stage, a person link, and a record on a page missing from the DH. The importer IT's
fixture adds one row of each half-loaded shape (no page, no resource, no predicate) and one
`unreadable.csv` entry. Resources
cover each licence origin; the `NONE` (licence unknown) case is a real resource row from
`resources.json`. Of its records only ten are committed (2026-12-30): page-valued ones, each checked at its own
source to be CC0 or CC BY (`extract_trait_seed.py`, `PARTNER_RECORDS`).
Declare `foreignKeyConstraints()`: record → resource, record → terms, metadata link →
record and metadata, inherited link → record.

Contract tests follow ADR-002 for every port.

## The browser (`external-authorities/eol/eol-console`, new)

Its own console module, as Pat asked ("a new UX console"), under the EOL context. Pages are public, like
the catalogue's: every fact carries its attribution. Path prefix `/eol`.

| Page | Shows |
|---|---|
| `/eol` | a search box (see "Search" below) and the live releases (DH and TraitBank) |
| `/eol/pages/{pageId}` | the taxon: canonical name, rank, authorship; the lineage to Life as links; the children, paged; a link to eol.org; then its facts grouped by kind, own first, inherited marked "from *Insecta*", each with its value (term label, or number and units, or text, or a linked page) and its attribution line; "show all n" per group |
| `/eol/pages/{pageId}/traits/{predicate}` | every fact of one kind on that page, paged (`predicate` is the term slug) |
| `/eol/lookup?name=&rank=` | resolves a name through `TaxonQuery.matching`: one match redirects to its page, several list for choosing, none says so |
| `/eol/resources` and `/eol/resources/{id}` | the sources: title, partner, licence and where it came from, record count, link to eol.org/resources/{id} |

Sketch of a taxon page:

```
Apis mellifera Linnaeus, 1758 · species                                   [EOL page ↗]
Life › Cellular › Eukaryota › … › Insecta › Hymenoptera › Apidae › Apis
Children (3): Apis mellifera carnica · Apis mellifera ligustica · …

Geographic distribution (41)
  United States · Mexico · Brazil · …                                      show all 41
  ↳ GBIF national checklists: United States Species List · CC0 · record ↗
Habitat (6)
  forest · meadow · …
Body length (2)
  12 mm (sample size 1)  ↳ American Insects (Cresswell 2010–2014) · licence not stated · source ↗
Locomotion (inherited from Insecta)
  flight ↳ …
```

**From our catalogue.** Our insects, plants and arachnids carry no EOL page id (only clades do). So
their rank pages link to `/eol/lookup?name=<scientific name>&rank=<rank>`, which resolves through the DH
by name. Each organism console only builds that URL; none depends on the traits model. Clade pages
already link to EOL nodes and can link to `/eol/pages/{pageId}` instead of eol.org.

**Wiring:** a dependency in `apps/management-console/pom.xml`; the `gather-templates` line for
`external-authorities/eol/eol-console/src/main/jte`; and `JteConfiguration`'s dev-mode discovery, which
only scans `domains/*/*-console`, extended to this module. `PackagedJarIT` gains one EOL page.

## Search (Pat chose S1, 2026-12-09)

Pat wants EOL taxa in the search index. The app's index (`kernels/catalog-inmem`) is built in memory at
startup and scans every token on each prefix query; it holds a few hundred entries today. 2.5M taxa plus
2.2M synonyms would not fit that design. Options:

| | Approach | Trade-off |
|---|---|---|
| **S1** | **Picked by Pat.** **The search page asks two places: the catalogue index as today, and EOL's name lookup (prefix on the DH's `match_key`, capped at 20, accepted names and synonyms), shown as a second "On EOL" section** | Claude's pick. Small: one new read port on the DH (`TaxonQuery.startingWith(EolSearchName, int limit)`) and a section on the search page. EOL's 4.7M names stay in Postgres where they are indexed. Catalogue taxa keep their ranking. |
| | *Builder:* the DH's `match_key` indexes use the default collation, which a `LIKE 'prefix%'` cannot use; add `text_pattern_ops` indexes on `taxon.match_key` and `synonym.match_key` (schema file, migration, drift). The section shows each name with its rank and the accepted name for a synonym, linking to `/eol/pages/{pageId}`; it runs only for a query of 3 or more characters. | |
| S2 | Switch the app to the Postgres catalogue adapter (`kernels/catalog-rdbms`, built, not wired) and let EOL contribute to its `catalog_search_token` view | One index for everything, but it switches the whole app's search to a different adapter, and the view would union 4.7M EOL names into every search. A view binds to tables, not names, so after `promote` it would keep reading `eol_hierarchy_previous` unless promote and rollback rebuild it. Bigger, riskier, and better done as its own effort. |
| S3 | Load EOL into the in-memory index | Ruled out: heap and per-query cost. |

## Watching for a new release

As the DH's watch (`ReleaseWatch`), in the same modules: a `TraitBankPublications` port beside
`EolHierarchyPublications`, a Zenodo adapter, a mock, and a `TraitReleaseWatch` in `eol-core` that runs on
the same daily `EolReleaseCheckJob` schedule.

- **Which Zenodo series:** the Neo4j dump's concept **22883904** (Pat chose the June 2026 dump). A new
  dump there with a later date in its file name is `NEWER_SNAPSHOT`; Pat runs the export step, then
  `load`.
- **Verdicts:** `CURRENT`, `NEW_UPLOAD`, `NEWER_SNAPSHOT`, `NOT_IMPORTED`, `UNKNOWN`. The CSV series
  re-uploads unchanged data (Aug 2026 was byte-identical to Feb 2024), so a new record alone is only
  `NEW_UPLOAD`. A snapshot date newer than the live one (from the Neo4j dump's file name) is
  `NEWER_SNAPSHOT`.
- Degrade, never throw; metrics `eol.traits.release.newer`, `.upload`, `.check`, `.last_success`,
  `.live`, as the DH's.
- The release card goes on the existing admin page, renamed in spirit to "EOL releases"
  (`/admin/eol-hierarchy` gains a TraitBank section; *Claude's call*, rather than a second admin page).
- Egress: `zenodo.org` is already allowed.

## Deployment

- `deploy/migrations/<date>-add-eol-traits.sql`: creates schema `eol_traits` and its empty tables and
  indexes, mirroring `schema/eol-traits.sql` without DROPs, idempotent, one transaction, as
  `2026-12-09-add-eol-hierarchy.sql` does; a runbook entry in `docs/runbooks/local-stack.md`.
- `DeploymentDbInitializer` creates `eol_traits` like `eol_hierarchy`, and its drift check covers it.
- `TestDbSeeder` seeds `eol_traits` from the seed slice (`EolTraitsSeeding`).
- The nightly `pg_dump` leaves `eol_traits*` out, as it does `eol_hierarchy*`: the importer rebuilds it.

### On the hosted VM (Pat, 2026-12-09: "host the trait data on the server")

The trait data goes into the hosted Postgres, so the browser, search and identification work on the
public app. The VM is a DigitalOcean 4 GiB Droplet (launch plan 2.3), whose base disk is 80 GB, shared by
Postgres, the photos, logs and Prometheus.

**Disk.** Estimates until the local import measures them (order of work, step 10):

| | Live | During a load (live + next) |
|---|---|---|
| `eol_hierarchy` | ~5 GB | ~10 GB |
| `eol_traits` | 11–14 GB | 22–28 GB |
| WAL while loading (final tables are logged; staging is `UNLOGGED`) | — | a few GB, released after checkpoints |

`load` drops any leftover `_previous` first, so the disk never holds three releases, but a load still
needs room for two. A traits load then peaks at about 28 GB beside the live hierarchy's 5 GB, plus WAL,
on an 80 GB disk that also holds the photos, logs, Prometheus and the rest of Postgres. That is likely
past the 60% line below, so expect the block volume. *Claude's call:* measure first; if the measured peak plus today's
other use passes 60% of the disk, put Postgres's data on a DigitalOcean block volume (resizable online)
mounted at `/data/database` rather than buying a larger Droplet. The decision is a hosting-checklist
item.
After `promote` and a check, run `drop-previous` promptly to give back half the space.

**Load time.** *Builder:* measure the local load (COPY of 19.6M records, 32.7M metadata links and 13.3M
inherited links, then indexes) and write it here. With 4 GiB of RAM, the importer sets
`maintenance_work_mem` (about 512 MB) for its own session so index builds don't spill. The load touches
nothing live, so readers are unaffected however long it takes, apart from the I/O it uses; run it at a
quiet hour.

**Where the importer runs.** Not over an SSH tunnel from the laptop: that streams 7.8 GB of CSV through
the tunnel and dies with the connection. *Claude's call:* produce and check the CSV set on the laptop
(the Neo4j export step, above), copy it to the VM compressed (`scp`/`rsync`, resumable, a few GB), and run the importer there as a one-off container on the compose network against the
production database, with the same `naturalist.db.*` settings and secret file as the deployment. The
runbook entry says how. The DH importer can move to the same routine.

**Swap.** As the DH: `promote` renames `eol_traits` → `eol_traits_previous` and `eol_traits_next` →
`eol_traits` in one transaction; readers wait milliseconds and see the new release whole. `rollback` is
the reverse. Nothing caches trait reads, so no refresh is needed after either.

**Memory.** Page reads are indexed lookups touching a few hundred rows, so the 11–14 GB stays on disk;
Postgres's shared buffers need no change for it. *Builder:* confirm with `EXPLAIN (ANALYZE, BUFFERS)` on
the largest page (2,348 records) after the local import.

## Module and DAG changes

```
external-authorities/eol/
  eol-api               — + traits sub-package (model, ports, EolTraitRepository, TraitBankPublications)
  eol-core              — + traits query impls, TraitReleaseWatch
  eol-repository-test   — + traits mocks, TestEntitySources, seed JSON, contract interfaces
  eol-repository-rdbms  — + traits DBOs, mappers, repositories, schema/eol-traits.sql
  eol-client            — + ZenodoTraitBankPublications
  eol-client-mock       — + TraitBankPublicationsMock and its fixture
  eol-console           — new: the browser
apps/eol-importer       — + traits commands, the resource-licence script, the Neo4j export script
```

Root `CLAUDE.md` DAG gains `eol-console → eol-api, catalog, spring-web …` (like other consoles) and the
module layout line. `external-authorities/eol/CLAUDE.md` gains the traits vocabulary and data facts.

## Order of work (one concern per PR, ADR-019)

1. api types and names
2. TestEntitySources and the seed JSON, with the extraction script
3. repositories, mocks and contract tests
4. queries and impls (page traits composition, attribution)
5. rdbms: schema, DBOs, mappers, repositories, drift IT; seeder, initializer, migration
6. the Neo4j export script; importer commands and IT; the resource-licence script
7. the console module and its wiring; catalogue rank pages link to `/eol/lookup`
8. search: `TaxonQuery.startingWith` on the DH and the "On EOL" section on the search page (S1)
9. the release watch
10. an export of the June 2026 dump and a full import into the local database, report reviewed by Pat (the
    rejection counts against "Snapshot"); licence overrides filled in; size
    measured and written into the hosting checklist

## Left to the builder

- Column widths, index names, `COPY` batching, staging tables `UNLOGGED` or not.
- Observer names for rejection reasons and import phases (observability standards; the reviewer runs on
  every PR).
- The page view's "first few" per group (start at 5) and paging size.
- How HTML in `scientific_name` and reference literals is stripped (count it in the report).
- The export's CSV writer: `cypher-shell` output, or a small script on the official Neo4j driver.
  Whichever, quoting must survive commas, quotes and newlines in literals; the export check reads its
  own CSVs back and compares counts.
- The batch size for the export, and whether `trait_person` roles have more than one person per record
  (model them as sets either way).
