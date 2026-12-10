# TraitBank export (Neo4j dump → CSV)

EOL publishes TraitBank as a Neo4j dump on Zenodo. `eol-importer traits load` reads CSVs, never Neo4j, so
each release is exported once, by hand, on a laptop. Neo4j runs here as an export tool only; it is never a
production database. Design: `docs/plans/2026-12-09-eol-traits-design.md`, "The export step".

## Run it

The EOL data (the downloaded dumps, the Neo4j store, the CSV exports and the research notes) lives outside
the repo, in `~/dev/eol-data`, and none of it is committed.

Needs Docker and Python 3 (standard library only). About 60 GB of disk for the loaded store, and about
15 GB for the CSVs.

```bash
apps/eol-importer/src/main/neo4j/export-traitbank.sh \
  --dump-dir ~/dev/eol-data/download-neo4j-2026-06 \
  --data-dir "$HOME/dev/eol-data/neo4j-data" \
  --out ~/dev/eol-data/export-2026-06-26
```

Steps:

1. Checks the dump's md5 against the release's `signatures-md5.txt`.
2. Loads it into `--data-dir` with `neo4j-admin database load` (skip with `--loaded`).
3. Runs `neo4j-admin database check` and keeps its summary (about 30 minutes). To skip it, give
   `--check-summary <file>` with the `check_errors=` and `check_relationship_records=` lines of an
   earlier run. The June 2026 summary is `src/test/neo4j/check-summary-2026-06-26.txt`.
4. Starts `neo4j:5.26-community` on `127.0.0.1` with authentication off, unless a server already
   answers at `--neo4j`. It stops the server again only if it started it.
5. Exports with `export_traitbank.py` and writes `source.txt`.

With the server already running and loaded:

```bash
apps/eol-importer/src/main/neo4j/export-traitbank.sh --loaded \
  --dump graph.db-20260626-170239-neo4j-v5.2.30.dump --md5 464bf234fe5170d42d5a726c71d91a95 \
  --check-summary apps/eol-importer/src/test/neo4j/check-summary-2026-06-26.txt \
  --out ~/dev/eol-data/export-2026-06-26
```

Then compress the folder and copy it to wherever the importer runs.

## What it writes

UTF-8, RFC 4180 quoting, a header row, and an empty field for null.

| File | Columns |
|------|---------|
| `traits.csv` | `eol_pk,page_id,resource_id,predicate,value_term,object_page_id,literal,measurement,units,normal_measurement,normal_units,scientific_name,source,citation,method,remarks,sample_size,sex,life_stage,statistical_method` |
| `trait_people.csv` | `eol_pk,role,term`, where role is `compiler`, `contributor` or `determined_by` |
| `metadata.csv` | `eol_pk,predicate,value_term,literal,measurement,units`, only for metadata a trait links to |
| `trait_metadata.csv` | `trait_pk,metadata_pk,position`, position from 0 in the order Neo4j returns |
| `inferred.csv` | `page_id,trait_pk` |
| `terms.csv` / `term_parents.csv` | `uri,label,kind` / `uri,parent_uri` |
| `resources.csv` | `resource_id,repository_id,name,description` |
| `unreadable.csv` | `node_id,eol_pk,error`: nodes whose read failed on the store's broken chains |
| `source.txt` | `dump=`, `md5=`, `snapshot=`, `neo4j=`, `check_errors=`, `check_relationship_records=`, then `rows.<file>=` for each CSV and `unreadable=` |

## How it reads a damaged store

The June 2026 store has about 384k broken relationships (`neo4j-admin database check`). A query that walks
from a page to its traits, or over a whole relationship type, can cross one and abort. So:

- Trait ids come from a label scan (`MATCH (t:Trait) RETURN id(t)`, streamed through `cypher-shell`).
  Every field is then read from the Trait end, 10,000 nodes per request.
- Metadata ids are the ones the trait pass met. Term and Resource nodes are few and read by id.
- A request that fails is split in halves until the failing node is alone. That node goes to
  `unreadable.csv`, and everything else is exported. This costs about 14 requests per bad node, not
  10,000.
- The export judges nothing. A trait with no page, resource or predicate is written as it is, and the
  importer rejects and counts it.

`src/test/neo4j/export-smoke.sh` exports two pages from a running server. It checks every file against its
header, checks every text field against Neo4j's value, and round-trips a value containing a quote, a comma
and a newline.
