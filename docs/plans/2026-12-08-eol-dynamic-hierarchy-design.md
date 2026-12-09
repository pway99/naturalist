# EOL's Dynamic Hierarchy as its own model: design

**Date:** 2026-12-08
**Status:** Approved by Pat 2026-12-08. Plan: `docs/plans/2026-12-08-eol-dynamic-hierarchy-plan.md`. Uncommitted until the work lands with it.
**Data research:** `temp/eol-dh/compare-2.1-vs-3.2.md` (DH 2.1 vs 3.2; not committed, `temp/` is scratch).
**Related:** `docs/plans/2026-08-23-eol-client-design.md` (the live-API client),
`docs/plans/2026-12-08-clades-domain-design.md` (Part 2 depends on this), parking-lot PL-13.

## Why

Identification needs EOL's tree of life: the accepted name for whatever the model proposes, its rank,
its lineage up to Life, and the EOL page id that links it to eol.org. EOL's live "classic" API cannot
supply that. It ignores every documented filter, its search is fuzzy, several pages can share a title,
and it has no lineage endpoint. EOL publishes the whole hierarchy on Zenodo instead, and keeps it
maintained (DH 3.2, January 2026).

Pat's rulings:

- EOL's data gets **its own model and schema**, separate from our curated taxonomy and clades. It uses
  EOL's vocabulary, so the API describes EOL's domain: taxa, lineage, ranks, synonyms, page ids and
  landmarks.
- It lives **hosted, in Postgres**, and identification queries it live.
- The clades redesign makes EOL **the source of truth for the tree's shape**. Our clades become bookmarks
  on EOL nodes. That effort needs two reads from this one: a node's lineage by EOL page id, and a name
  lookup that follows synonyms ("Animalia" → Metazoa).

## Goals

1. A domain model of the DH under `external-authorities/eol/`, in EOL's terms, with read ports for
   name-plus-rank lookup that follows synonyms, the lineage of a taxon in one read, children of a taxon
   (paged), page-id resolution, and the synonyms of a taxon.
2. An importer that loads a DH release (3.2 first) into hosted Postgres and replaces the live release in
   one step, so readers never see a half-loaded tree.
3. A notice when EOL publishes a newer DH, without the app ever downloading anything.

## Non-goals

- Changing `kernels/clades`, `CladeName` or anything in the clades effort. It meets this one only through
  the read ports.
- Wiring identification to the new ports, or changing `ExternalAuthority` / `EolClient` (see "The
  existing EOL client" below).
- Mapping EOL ranks onto our `LinealRank` ladders. That is the consumer's call.
- Any console page for browsing the DH. (The release-status page below is in scope.)
- Vernacular names (Zenodo record 14975540, iNaturalist vernaculars mapped to EOL, is a possible later
  source).

## Anti-goals

- Copying EOL's data into our curated taxonomy tables, or our curation into EOL's.
- Correcting EOL's tree. The importer repairs only the two known parsing bugs in `canonicalName`
  (below), and the report counts both repairs.
- A per-level walk to build a lineage. The N+1 gate would catch it, and it would cost about 25 selects for
  each species.
- An app that downloads or imports a release on its own. The app only reads Zenodo's small record
  metadata to say whether a newer release exists; loading one stays a deliberate importer run.

## Constraints

- **DAG.** `eol-api` depends only on `framework` and `authority`, as today. No domain api depends on it
  except where the root `CLAUDE.md` rule-1 allow-list says so (the clades effort adds "`eol-api` in
  clades"). This effort adds the module lines below to the root `CLAUDE.md` DAG section. The clades
  effort edits only the clade lines there.
- **Patterns.** Insects is the reference for the repository, query and TestEntitySource shapes. Use the
  `entity-repository`, `entity-query` and `test-entity-source` skills. Namespaces follow ADR-020;
  queries follow ADR-010; reads check their arguments and hand on what they read (J4).
- **Size.** DH 3.2 `taxon.tsv`: 4,716,439 rows, 1.6 GB, of which 2,551,661 are accepted taxa and
  2,164,778 are synonyms. Insects, arachnids and plants alone would keep 3.2M of the 4.7M rows. Synonyms
  carry no path, so each one was attributed through its accepted taxon. Importing everything costs about
  30% more than those three groups, so we import everything.
- **Data facts the importer relies on** (from the research):
  - Map columns **by header name**. 3.2 reordered them, and renamed `authority` to
    `scientificNameAuthorship`.
  - `taxonID` is `EOL-` + 12 digits for accepted rows and `SYN-` + 12 digits for synonyms.
  - `taxonomicStatus` is exactly `accepted` or `not accepted`.
  - Synonyms have `acceptedNameUsageID` and never a page id, parent or path. Some have a rank.
  - `eolID` on an accepted row is numeric, blank (64,431 rows) or the literal `new` (3,484 rows). The
    numeric ids are unique.
  - `taxonRank` is free text from EOL's vocabulary: 38 terms, including `species group`,
    `infraspecies` and `epifamily`. It is blank on 677 rows, which are unranked clades such as
    Endopterygota.
  - `Landmark` is blank, 1, 2 or 3, and set on 836 rows. Life is 3.
  - `canonicalName` has two parsing bugs. Nothotaxa lose their `×` (`× Pleuriditrichum …` → `Pleuriditrichum`):
    3,820 rows, 2,770 of them accepted. And 11 rows (3 accepted) take the parenthesised basionym author
    as the name: Cystopteridaceae's canonical name reads `Payer`, from `Cystopteridaceae (Payer) Shmakov`.
    Everything else that differs from `scientificName` is EOL's normal canonical form, not a bug: rank
    markers dropped (`var.`, `subsp.`), subgenera dropped, diacritics folded (`bütschlii` →
    `butschlii`), quotes removed. About 628k rows differ that way.
  - Page ids and `taxonID`s carry over between releases at 99.99%.
- **Hosting.** The production VM is not created yet (tracker row 8). The DH adds several GB to Postgres,
  and up to twice that during a swap. The droplet's disk must allow for it. The nightly `pg_dump`
  (launch 3.5) should leave the DH schemas out, because the importer can rebuild them from Zenodo.
- **Secrets.** The importer reads the database credential the way `DeploymentDbInitializer` does:
  `FileSecretProvider`, `SecretName.of("database-credential")`, and connection settings from system
  properties with no defaults (ADR-028).

## Approaches considered

**Where the model lives:**

| | Approach | Trade-off |
|---|---|---|
| **A** | **One EOL context: the DH model goes into the existing `eol-api` (sub-package `hierarchy`), with new `eol-core`, `eol-repository-test` and `eol-repository-rdbms` beside `eol-client` and `eol-client-mock`** | **Picked** (Claude's call; Pat handed over the how on 2026-12-08). The DH and the page-text client are one bounded context: EOL. `EolPageId` stays where the clades draft already points. The module family matches every domain's api/core/repository-test/repository-rdbms. The cost is that `clades-api` sees the `authority` kernel through `eol-api`. That kernel is already on the rule-1 allow-list. |
| B | A separate `eol-hierarchy-*` module family, with `EolPageId` moved into it | Keeps the client and the hierarchy apart, but adds a second api for one external source, moves a type that the client and the clades draft both use, and adds four modules for no rule it satisfies. |
| C | Load the DH into our taxonomy tables | Ruled out by Pat: EOL gets its own model. |

**What a new release does to the old one:**

| | Approach | Trade-off |
|---|---|---|
| **R1** | **Replace: load into a staging schema, then swap it in with one transaction. The previous release is kept until you drop it.** | **Picked** (Claude's call). One live release, no version filter in any query, and rollback is a second swap. |
| R2 | Releases side by side, every row carrying its release | Rollback and diffs in SQL, but storage doubles, and every query takes a "current release" filter forever. |

## The model (`eol-api`, package `com.naturalist.authority.eol.hierarchy`)

All in EOL's language. Standalone types carry the `Eol` prefix (ADR-020 §5).

**Identity.** The DH's own `taxonID` is the natural key. It becomes an `EntityName` slug by lowercasing,
which is reversible: `EOL-000001071526` ↔ `eol-000001071526`. The record exposes `taxonId()` to give it
back in EOL's form. There are no UUIDs and no surrogate ids in Java (ADR-022). `EolPageId` is not the
key, because 67,915 accepted taxa have none and synonyms never do.

| Type | Kind | Components / meaning |
|---|---|---|
| `EolTaxonName` | `EntityName` (max 16) | `eol-` + 12 digits |
| `EolSynonymName` | `EntityName` (max 16) | `syn-` + 12 digits |
| `EolTaxon` | `NamedEntity<EolTaxonName>` | an accepted DH node: `name`, `@Nullable EolTaxonName parent` (null only for Life), `String scientificName` (verbatim), `String canonicalName` (repaired, see below), `@Nullable String authorship`, `@Nullable EolRank rank` (null = unranked clade), `@Nullable EolPageId pageId`, `@Nullable EolLandmark landmark`, `EolProvenance provenance` |
| `EolSynonym` | `NamedEntity<EolSynonymName>` | a name EOL does not accept: `name`, `EolTaxonName acceptedTaxon`, `scientificName`, `canonicalName`, `@Nullable authorship`, `@Nullable EolRank rank`, `EolProvenance provenance` |
| `EolRank` | `NamedValue<String>` | EOL's rank term verbatim (`genus`, `species group`). An open vocabulary, not an enum: a new term in a later release must not break the import |
| `EolLandmark` | `NamedValue<Integer>` | 1–3; higher is more prominent (Life is 3). EOL uses it to pick the nodes worth showing in a shortened lineage. *Builder: confirm the meaning of each level from EOL's DH notes and put it in the Javadoc* |
| `EolProvenance` | `ValueObject` | `String datasetId` (`COL-2232`, `patch3.2`), `String source` (`COL:7Q8L8`), `@Nullable WebAddress furtherInformation` |
| `EolSearchName` | `NamedValue<String>` | a name as a person or a model writes it, without authorship. `of(...)` keeps the text; `matchKey()` normalises it: Unicode NFD with combining marks removed (so `bütschlii` = `butschlii`), lowercase (`Locale.ROOT`), quotes removed, the hybrid sign `×` (and a lone `x` token before another word, so `Rosa x hybrida` meets `Rosa × hybrida`) removed, a parenthesised word removed (subgenus), the rank markers `var.`, `subvar.`, `subsp.`, `ssp.`, `f.`, `forma`, `subf.`, `sect.`, `subsect.`, `ser.`, `subgen.` removed, whitespace collapsed and trimmed. So `Quercus agrifolia var. oxyadenia` and EOL's canonical `Quercus agrifolia oxyadenia` meet on one key. The importer stores `matchKey()` of each repaired `canonicalName` as `match_key`. That function is the only place the rule lives |
| `EolLineage` | `ReadModel` | `List<Step> steps`, root first, the asked-for taxon last. `Step(EolTaxonName taxon, @Nullable EolPageId pageId, String canonicalName, @Nullable EolRank rank, @Nullable EolLandmark landmark)` nested |
| `EolNameMatch` | `ReadModel` | `EolTaxon accepted`, `Via via` (`ACCEPTED_NAME`, `SYNONYM`), `@Nullable EolSynonym synonym` (set when `via == SYNONYM`) |
| `EolHierarchyRelease` | `NamedEntity<EolReleaseName>` | the release that is live: `name` (`dh-3-2`), `String version` (`3.2`), `String zenodoRecord` (`18341714`), `String archiveMd5`, `Instant importedAt`, `long taxonCount`, `long synonymCount` |

`EolPageId` stays at `com.naturalist.authority.eol.EolPageId`, shared by the client and the hierarchy.
*Claude's call:* tighten `isValid()` to "positive decimal digits", because every DH and live-API page id
is numeric. Its one fixture file already holds numeric ids.

**Repairing `canonicalName` at import** (and nowhere else). EOL's canonical forms are kept as they are;
only the two parsing bugs are repaired, on accepted taxa and synonyms alike, because both are matched by
name:

1. If `scientificName` starts with `× ` and `canonicalName` does not, prefix `canonicalName` with `× `.
2. If `scientificNameAuthorship` starts with `(` + `canonicalName` + `)`, the canonical name is the
   author: use `scientificName` with the trailing ` ` + authorship removed (`Cystopteridaceae`).
3. Otherwise keep it.

Measured on DH 3.2 (Claude, 2026-12-08): rule 1 fires on 3,820 rows (2,770 accepted, 1,050 synonyms),
rule 2 on 11 (3 accepted: Cystopteridaceae, *Hexaphylla*, *Parogonum*). The import report counts each
rule. A count far from these on 3.2 means the rule is wrong; stop and look before promoting. Later
releases will differ, and the report shows by how much.

## Read ports (`EolHierarchyQuery`, public namespace interface)

Nested per ADR-020. `TaxonQuery extends EntityQuery<EolTaxonName, EolTaxon, TaxonCollection>`, and
likewise `SynonymQuery`. Collections nest in `EolHierarchyEntityCollections`.

| Port | Returns | Notes |
|---|---|---|
| `TaxonQuery.byPageId(EolPageId)` | `Optional<EolTaxon>` | |
| `TaxonQuery.byPageIds(Set<EolPageId>)` | `TaxonCollection` | batched; ids not found are simply absent |
| `TaxonQuery.lineage(EolPageId)` / `lineage(EolTaxonName)` | `Optional<EolLineage>` | **one select** (recursive CTE in rdbms). Clades read 1. A node without a page id is still a step |
| `TaxonQuery.children(EolTaxonName, PageRequest)` / `children(EolPageId, PageRequest)` | `Page<EolTaxon>` | ordered by `canonicalName`. Clades read 2 |
| `TaxonQuery.matching(EolSearchName, @Nullable EolRank)` | `NameMatchCollection` | accepted-name matches first, then taxa reached through synonyms, each accepted taxon at most once (via its accepted name if both match). Rank filters both sides. Homonyms across kingdoms come back as several matches, and the caller chooses. Input-bounded, so no `PageRequest`. Clades read 3; identification's name-plus-rank lookup |
| `SynonymQuery.forTaxon(EolTaxonName, PageRequest)` | `Page<EolSynonym>` | some plants carry hundreds |
| `ReleaseQuery.current()` | `Optional<EolHierarchyRelease>` | empty before the first import |

`matching` is three selects, never a loop: accepted taxa by `match_key`, synonyms by `match_key`, then
the synonyms' accepted taxa by name set. The query impl composes them; each repository reads only its own
table (domains/CLAUDE.md: no cross-repository queries).

**Repositories** (`EolHierarchyRepository`, package-private namespace class): `TaxonRepository`,
`SynonymRepository`, `ReleaseRepository`, each with the reads above as `getBy…` methods. They keep the
inherited `insert` / `update`, because the contract tests and the seeder need them. Production never
writes through them: the importer bulk-loads with `COPY`.

## Storage (`eol-repository-rdbms`, `schema/eol.sql`)

A Postgres schema of its own, `eol_hierarchy`, so a release can be swapped as a unit. *Claude's call:*
the first module to use a non-`public` schema. Mappers name tables schema-qualified
(`eol_hierarchy.taxon`). The DDL file names them unqualified and is applied with `search_path` set to
the target schema, so the importer can build `eol_hierarchy_next` from the same file.

```
taxon     id BIGINT identity PK, taxon_id VARCHAR(16) UNIQUE (the slug), parent_id BIGINT FK → taxon(id) NULL,
          scientific_name TEXT, canonical_name TEXT, authorship TEXT NULL, rank VARCHAR(32) NULL,
          page_id BIGINT NULL UNIQUE, landmark SMALLINT NULL, dataset_id, source, further_information NULL,
          match_key TEXT
          indexes: parent_id, match_key, (partial unique) page_id
synonym   id identity PK, synonym_id VARCHAR(16) UNIQUE, accepted_id BIGINT FK → taxon(id),
          scientific_name, canonical_name, authorship NULL, rank NULL, dataset_id, source,
          further_information NULL, match_key
          indexes: accepted_id, match_key
release   id identity PK, name UNIQUE, version, zenodo_record, archive_md5, imported_at, taxon_count, synonym_count
```

`higherClassification` is not stored: the parent chain holds the same information, and the column is
about a third of the file. Lineage is a `WITH RECURSIVE` over `parent_id` from the asked-for node, ordered
root first. The CTE stops at depth 200 as a guard. The import has already proved there are no cycles.

`DeploymentDbInitializer` gains `eol` in its schema list, so a new deployment starts with empty
`eol_hierarchy` tables and the drift check covers them. *Builder: its column query filters on one
`table_schema`; extend it to `eol_hierarchy`.* `TestDbSeeder` loads the seed slice (below) through the
repositories. A `EolSchemaDriftIT` follows the existing `*SchemaDriftIT` pattern.

## The importer (`apps/eol-importer`)

A plain `main()` (no Spring), as `apps/CLAUDE.md` anticipates. It reads a local archive. It never
downloads anything: you fetch the zip from Zenodo by hand and check its md5 against the record.

```
eol-importer load    --archive <eolDH32a.zip | extracted dir> --version 3.2 --zenodo-record 18341714 --md5 <md5>
eol-importer promote
eol-importer drop-previous
```

**`load`** (minutes; touches nothing live):
1. Recreate `eol_hierarchy_next` from `schema/eol.sql`, and drop any `eol_hierarchy_previous` left over.
2. Check the md5, read the header row, and refuse if a required column is missing.
3. Stream rows. Validate each against the data facts above, repair `canonicalName`, compute `match_key`,
   and `COPY` accepted rows and synonyms into unkeyed staging tables (text ids). Count every rejected row
   by reason through the Observer, and write the first examples of each reason to the report. Never drop
   a row silently.
4. Insert into `taxon` and `synonym`, resolving `parent_id` and `accepted_id` by join. Then build the
   indexes.
5. Structural checks, any failure aborts with nothing promoted: exactly one root; every parent and
   accepted taxon exists; no cycle (every lineage reaches the root within 200 steps); page ids unique.
6. Write the report to `temp/eol-import/<version>-report.md`: counts by status and rank, repairs, accepted
   taxa without a page id, rejected rows, and a diff against the live release. The diff covers page ids
   lost, changed and new, taxa re-parented (by parent page id), and canonical names changed on the same
   page id. This is the same analysis as `compare-2.1-vs-3.2.md`, in SQL.

**`promote`**, in one transaction: rename `eol_hierarchy` → `eol_hierarchy_previous` and
`eol_hierarchy_next` → `eol_hierarchy`. (`load` already wrote the `release` row into `eol_hierarchy_next`, so each schema carries its own release.) Renames take a brief exclusive
lock, so readers wait milliseconds and then see the new release whole. *Builder: prove in the importer IT
that a pooled connection's prepared lineage statement answers correctly after the swap.* Postgres
re-analyses cached plans after DDL, so it should.

**`drop-previous`** drops `eol_hierarchy_previous` once you are happy with the new release. Until then,
rollback is the same rename the other way round. *Builder: add it as `rollback` only if it costs a few
lines.*

Connection: `naturalist.db.url`, `naturalist.db.username` and `naturalist.secrets.directory`, exactly as
`DeploymentDbInitializer` takes them. You run it from your machine against the local database, or
against production through an SSH tunnel.

**Importer IT.** The schema names are parameters of the importer (default `eol_hierarchy`,
`eol_hierarchy_next`, `eol_hierarchy_previous`; a `--schema` option sets the base name). *Claude's call:*
the IT runs on the standing test database in scratch schemas (`eol_it_<random>` and its `_next` /
`_previous`), and drops all three in a `finally`. The standing database's own `eol_hierarchy` is never
touched, and no `public` table changes, so the checksum guard on that fixture still holds. Rejected:
Testcontainers (a new dependency and Docker on every build) and a second database (new rights and a new
credential). It cannot use `RdbmsTestExtension`'s rollback, because `COPY`, the rename and the
second-connection check must all commit. The fixture is a small TSV: the seed slice below, with its **columns shuffled** to prove the
mapping by header name, plus one row of each rejection reason. It is loaded into the scratch schemas and
promoted. The result is then compared column by column (`EXCEPT` both ways) with the standing database's
`eol_hierarchy`, which the seeder wrote through MyBatis from the same slice. That proves `COPY`, the repairs,
`matchKey()` and the MyBatis mapping agree on every column. (The repositories cannot read the scratch schema:
their mappers name `eol_hierarchy` tables.)

## Test data (`eol-repository-test`)

Real rows from DH 3.2, extracted by a one-off script into `eol/eol-taxa.json`, `eol/eol-synonyms.json` and
`eol/eol-releases.json`, with one TestEntitySource each. Declare `foreignKeyConstraints()`: parent → taxon
and accepted → taxon (mock/rdbms FK parity). About 150 taxa:

- the full lineages to Life of *Apis mellifera* (1045608), *Stagmomantis californica* (396549),
  *Danaus plexippus* (2682739), Araneae (166) and *Quercus agrifolia* (1151806), plus a few siblings at
  each lowest level, for `children`;
- Endopterygota (unranked, 3016961) and Metazoa (1), which come in with those lineages anyway;
- the synonyms "Animalia" (→ Metazoa) and "Plantae" (→ Archaeplastida), and a few species synonyms;
- one nothogenus (`× Pleuriditrichum`) and Cystopteridaceae, after repair;
- accepted taxa with a blank page id and with `new` (stored as no page id);
- a homonym pair, one genus name used in both plants and animals, for an ambiguous `matching`.

Contract tests follow ADR-002: argument validation, not found, and expected result for every port.

## The existing EOL client

`ExternalAuthority` and `EolClient` are unchanged in this effort. Later, when the real client lands
(Phase 4 of the client design), `lookup` should resolve through `TaxonQuery.matching` and the page id,
not through the live search, and only `fetchContent` should go over the network.

Do **not** switch `lookup` to the DH now. `EolClientMock.fetchContent` returns stub text, and once
`lookup` hits for parent ranks, PL-13's enrichment would reshape that stub into stored descriptions. That
would be worse than today's placeholder.

Seen on the way: the client fixture's page ids for *Apis mellifera* (328821) and *Danaus plexippus*
(795451) are not the DH's (1045608, 2682739). Leave them for now; the real client replaces the fixture.

## Watching for a new release

Revised 2026-12-08 at Pat's request: the running app watches, and shows the answer in the console and in
metrics. This replaces the launchd job of the first draft.

**What Zenodo offers (verified 2026-12-08).** Every DH upload belongs to one Zenodo concept record,
13239662, from the 2.2.3 test upload to 3.2. `GET https://zenodo.org/api/records/<record>/versions/latest`
on any member returns the newest upload, a few KB of JSON: its record id, `metadata.title`
(`EOL Dynamic Hierarchy version 3.2`), `publication_date`, and each file's name, size and md5. Today it
returns 18341714, the record we import. The concept is noisy: besides new versions it carries re-uploads
of the same version (3.2 → 3.2a, records 18341629 → 18341714) and "with higher classification" variants.
So the check reads the version out of the title as well as comparing record ids.

**Where it lives.** eol.org's own API says nothing about DH releases, so this is not part of the
`ExternalAuthority` lookup. It is a second outward port beside it, in the same client modules:

| Piece | Module | What it does |
| --- | --- | --- |
| `EolHierarchyPublications` (port) | `eol-api`, `hierarchy` package | `PublishedRelease latest(String zenodoRecord)` |
| `PublishedRelease` (`ValueObject`) | `eol-api` | `zenodoRecord`, `title`, `@Nullable String version` (parsed from the title), `LocalDate published`, `archiveName`, `archiveMd5`, `long archiveSize` |
| `ZenodoHierarchyPublications` | `eol-client` | the HTTP adapter, on the JDK `HttpClient` as `TurnstileChallengeVerifier` does, with a connect and a request timeout |
| `EolHierarchyPublicationsMock` | `eol-client-mock` | answers from a captured fixture; used by tests and the `mock-data` profile |
| `ReleaseWatch` (`ReleaseStatusQuery` impl) | `eol-core` | compares `ReleaseQuery.current()` with `latest(...)` and keeps the last answer |
| `EolReleaseStatus` (`ReadModel`) | `eol-api` | `@Nullable EolHierarchyRelease live`, `@Nullable PublishedRelease published`, `Verdict verdict`, `Instant checkedAt`, `@Nullable Instant lastSuccessAt` |

`Verdict` is `CURRENT` (same record), `NEW_UPLOAD` (another record of the same version, a re-upload or a
variant: worth a look, rarely worth an import), `NEWER_VERSION` (a higher version: import it),
`NOT_IMPORTED` (no live release yet; the concept id 13239662 is used as the record to ask about), or
`UNKNOWN` (the check failed, or the title has no version we can parse).

**When it runs.** Once at startup and then once a day, on a Spring `@Scheduled` task in the
management-console app (my call: DH releases come months apart, and one small request a day is well inside
Zenodo's rate limits). The console page and the metrics read the last answer; no page view calls Zenodo.

Timeout 2 s (request-path ceiling); a BACKGROUND timeout class is a possible follow-up (coordinator, 2026-12-09).

**Failure.** Degrade, never throw (the metrics-page ruling). A failed request or an unparsable answer is
noticed through the Observer (`noticeError`, `Handling.SWALLOWED`), the verdict becomes `UNKNOWN`, and
the last good `published` and `lastSuccessAt` are kept, so the page can say "last checked successfully on
…". A run of failures shows as a stale `lastSuccessAt`, not as an error page.

**Metrics (Micrometer, so they reach the `/metrics` page and Prometheus).**
- `eol.hierarchy.release.newer` gauge: 1 when the verdict is `NEWER_VERSION`, else 0.
- `eol.hierarchy.release.upload` gauge: 1 when the verdict is `NEW_UPLOAD`, else 0.
- `eol.hierarchy.release.check` counter, tagged `outcome` = `ok` | `failed`.
- `eol.hierarchy.release.last_success` gauge: epoch seconds of `lastSuccessAt`, so "has not checked for
  three days" is visible.
- `eol.hierarchy.release.live` gauge: 1, tagged with the live `version` and `zenodo_record`, so the
  metrics show which release is loaded.

**Console.** An admin-only page, `/admin/eol-hierarchy` (my call on the path and on a page of its own
rather than a card on `/metrics`, which is a Prometheus explorer). It shows the live release (version,
record, imported date, taxon and synonym counts), the newest published one with its date, file and a link
to its Zenodo page, the verdict, and when it last checked. With `NEWER_VERSION` it shows the importer
commands to run, filled in with the new record id and md5. It has no button that imports or downloads.

**Egress.** `zenodo.org:443` joins `https_hosts` in `deploy/egress-proxy/squid.conf.template`, with a row in
ADR-029's host table naming `ZenodoHierarchyPublications`, and `check.sh` / `probe.sh` gain it in the
same PR. The request carries nothing of ours: no key, no user data, only the public record id.

**Tests.** The adapter's test parses a captured `versions/latest` response (saved in the eol-client fixtures
beside the ones from `7d5e9749`) and one of a variant title. `ReleaseWatch` gets a contract test over the
mock for each verdict, including a failure after a success.

## Module and DAG changes

```
external-authorities/eol/
  eol-api                — + hierarchy sub-package (model, ports, EolHierarchyRepository)
  eol-core               — new: query impls (@DomainService)
  eol-repository-test    — new: mocks, TestEntitySources, seed JSON, contract interfaces
  eol-repository-rdbms   — new: DBOs, mappers, rdbms repositories, schema/eol.sql
  eol-client             — + ZenodoHierarchyPublications (the first real HTTP adapter here)
  eol-client-mock        — + EolHierarchyPublicationsMock and its fixture
apps/eol-importer        — new
```

Root `CLAUDE.md` DAG gains `eol-core → eol-api`, `eol-repository-* → eol-api`, `eol-importer → eol-api,
eol-repository-rdbms (for the schema file), persistence`, and an `external-authorities/` entry in the
module layout. `apps/management-console` depends on `eol-core` and `eol-repository-rdbms`; its `mock-data`
profile gets `@MockDomainService` doubles (console mock persistence pattern). `apps/test-db-seeder` depends
on `eol-repository-test`. A new `external-authorities/eol/CLAUDE.md` holds the vocabulary and the data facts
above.

## Order of work (one concern per PR, ADR-019)

1. api types and names, plus the tightened `EolPageId`
2. TestEntitySources and the seed JSON (with the extraction script)
3. repositories, mocks and contract tests
4. queries, impls and contract tests (the `lineage` and `matching` composition)
5. rdbms: schema, DBOs, mappers, repositories, drift IT; seeder and deployment initializer
6. importer and its IT
7. app wiring, the `mock-data` doubles and the DAG docs
8. the release watch: port, Zenodo adapter and fixtures, `ReleaseWatch`, the daily task, the metrics,
   the admin page, and the egress allowlist row
9. a full 3.2 import into the local database, with the report reviewed by Pat;
   `pg_dump --exclude-schema 'eol_hierarchy*'` in the backup script; disk sizing noted for the VM

## Left to the builder

- **Measured on 3.2 (2026-12-09, local stack):** the full load, checks included, takes 182 s, and the
  schema is 1,924 MB of tables and indexes. The lineage check materializes the taxa the root reaches
  into an analyzed temporary table: run as one anti-join over the recursive query, Postgres misjudged
  its size and did not finish in over an hour.
- Exact column widths, index names, the CTE's SQL, `COPY` batching and the importer's memory budget
  (stream; never hold 4.7M rows).
- Whether the importer's staging tables are `UNLOGGED`.
- The extraction script for the seed slice (keep it with the importer's test sources).
- Observer names for rejection reasons and import phases (observability standards apply; the
  observability reviewer runs on every PR).
- Measuring the real on-disk size after the local import, and writing it into this doc and the hosting
  readiness checklist.
