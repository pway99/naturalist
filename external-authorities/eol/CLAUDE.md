# EOL (Encyclopedia of Life)

Two things live here. The **hierarchy** (`com.naturalist.authority.eol.hierarchy`) is EOL's Dynamic
Hierarchy (DH): the backbone taxonomy, held in our own Postgres schema and read through
`EolHierarchyQuery`. The app's `ExternalAuthority` is `EolHierarchyAuthority` (eol-core), answered from that
import: `lookup` cites the page `TaxonQuery.pageFor` finds for a name. Parent-rank descriptions are written
from `EolRankSource` (eol-api), which every organism core may read directly (Pat, 2026-12-16): one
`factsFor` call answers a rank's name, lineage, child count and TraitBank facts, with a citation for each
fact, for any number of pages. Each fact line names the dataset its values come from and says when it shows only some
of the records, since a dataset may cover one region only. `fetchContent` has no production caller since then. There is no live EOL client. Design: `docs/plans/2026-12-08-eol-dynamic-hierarchy-design.md`.

The **traits** (`com.naturalist.authority.eol.traits`) are EOL TraitBank's facts about taxa, in their own
schema `eol_traits`, read through `EolTraitQuery`. `pageTraits().forPage` gives one page's facts grouped by
predicate (own and inherited, the first `EolPageTraits.FIRST_PER_GROUP` of each, each with its
`EolAttribution`) in a fixed seven selects; `traits().forPage` pages one predicate, own then inherited;
`traits().partners` counts who is recorded with a page, those its records name (SUBJECT) and those whose records name it
(OBJECT) in one select, at most `PARTNERS_PER_PREDICATE` (2,500) of each side and predicate; the OBJECT side needs the index
`trait_object_page`;
`EolAttribution.citation()` is the same attribution as a library `OnlineSource` on EOL's record page.
EOL's data itself (the TraitBank dumps, the Neo4j store, the CSV exports, the resource and licence lists, the
research notes) lives outside the repo, in `~/dev/eol-data`, and is never committed; only a CC0/CC-BY test
sample is. Design: `docs/plans/2026-12-09-eol-traits-design.md`; plans `2026-12-09-eol-traits-plan.md` and
`2026-12-10-eol-traits-queries-plan.md`.

```
eol-api               — the hierarchy and traits models, EolHierarchyQuery, EolTraitQuery,
                        and their repositories
eol-core              — the query implementations and EolHierarchyAuthority (@DomainService)
eol-repository-test   — mocks, TestEntitySources, the seed slice, contract interfaces
eol-repository-rdbms  — DBOs, mappers, rdbms repositories, schema/eol.sql
eol-client            — the Zenodo release watch (ZenodoHierarchyPublications, ZenodoRecordReader)
eol-client-mock       — EolClientMock, a fixture ExternalAuthority for tests
eol-test-context      — EolTestContext: the hierarchy and traits queries over the seed slice, for tests
eol-console           — the /eol pages (an adapter): taxon pages with their attributed facts, one
                        predicate paged, name lookup, the sources; plan 2026-12-10-eol-traits-console-plan.md.
                        A taxon page carries the catalogue's two-row context bar (EolContextBar), read off
                        library's TreeOfLifeQuery.outlineOf(lineage): our clades link back to their clade pages,
                        plain nodes to /eol/pages. Links out to eol.org and partners open in a new tab
                        A page the imported hierarchy does not hold but TraitBank has facts for (the bird orders)
                        shows those facts alone (EolUnplacedPage); one with neither is a 404
apps/eol-importer     — loads a release into Postgres; see apps/CLAUDE.md
```

## Vocabulary

**taxon** — an accepted DH node, `EolTaxon`, a `NamedEntity<EolTaxonName>`. The DH's own `taxonID`
(`EOL-` + 12 digits) lowercased is the slug. `parent` is null only for Life.

**synonym** — a name EOL does not accept, `EolSynonym`, keyed `syn-` + 12 digits, pointing at its
accepted taxon. It never has a page id, a parent or a path.

**page id** — `EolPageId`, the numeric id of EOL's web page for a taxon. It is not the key: about 68k
accepted taxa have none, and synonyms never do. A page id is unique where present.

**landmark** — `EolLandmark` 1 to 3, higher is more prominent (Life is 3). EOL uses it to pick the nodes
worth showing in a shortened lineage. Blank on most rows.

**release** — `EolHierarchyRelease`, one imported DH version (`dh-3-2`: Zenodo record, archive md5,
counts, import time). Each schema carries its own release row.

## Data facts the importer relies on

- Columns are mapped **by header name**. 3.2 reordered them and renamed `authority` to
  `scientificNameAuthorship`.
- `taxonID` is `EOL-` + 12 digits for accepted rows and `SYN-` + 12 digits for synonyms.
  `taxonomicStatus` is exactly `accepted` or `not accepted`.
- `eolID` on an accepted row is numeric (unique), blank or the literal `new`; the last two mean no page id.
- `taxonRank` is free text from EOL's vocabulary (38 terms, e.g. `species group`, `epifamily`), and blank
  for unranked clades such as Endopterygota. `EolRank` is an open vocabulary, never an enum.
- DH 3.2 has 4,716,439 rows: 2,551,661 accepted taxa and 2,164,778 synonyms. Stream it; never hold it.
- Page ids and `taxonID`s carry over between releases at 99.99%.
- `higherClassification` is not stored. The parent chain holds the same information.

## Repair rules (`CanonicalNameRepair`, at import and nowhere else)

EOL's canonical forms are kept as they are (rank markers and subgenera dropped, diacritics folded, quotes
removed). Only two parsing bugs are repaired, on accepted taxa and synonyms alike, because both are
matched by name:

1. `scientificName` starts with `× ` and `canonicalName` does not: prefix it with `× `.
2. The authorship starts with `(` + `canonicalName` + `)`, and `scientificName` ends with the authorship:
   the canonical name is `scientificName` without that trailing authorship.

On 3.2 rule 1 fires on 3,820 rows (2,770 accepted) and rule 2 on 11 (3 accepted). The import report counts
each. A count far from those means a rule is wrong: stop and look before promoting.

`match_key` is `EolSearchName.matchKey()` of the repaired canonical name. That function is the only place
the normalisation lives; matching a name goes through it too.

## Schema-swap lifecycle

The hierarchy has a Postgres schema of its own, `eol_hierarchy`, so a release swaps as a unit. Mappers
name tables schema-qualified; `schema/eol.sql` names them unqualified and is applied with `search_path`
set to the target schema.

1. `load` builds `eol_hierarchy_next` in one transaction and touches nothing live. Rejected rows are counted
   and reported, never dropped silently. A failed structure check (one root, parents and accepted taxa exist, every lineage reaches the
   root, page ids unique) or missing column rolls it all back. The `release` row is written last.
2. `promote` renames `eol_hierarchy` to `eol_hierarchy_previous` and `_next` to `eol_hierarchy`, in one
   transaction. Readers wait milliseconds and then see the new release whole.
3. `rollback` is the same rename the other way; `drop-previous` frees the space once the new release is
   trusted.

The standing test database's `eol_hierarchy` is a fixed fixture seeded from the seed slice; the importer
IT works in scratch `eol_it_<random>` schemas it always drops. Nothing here touches `public`.

## Never

- **Never put a live EOL client behind `ExternalAuthority`, or a placeholder in `fetchContent`.** Pat ruled
  on 2026-12-12 that the full Dynamic Hierarchy import replaces the planned HTTP client (`EolClient` was
  deleted): the authority reads the import through `EolHierarchyQuery`. Description generation is given
  `EolRankSource`'s text and nothing else, so that text carries facts from the import only.
