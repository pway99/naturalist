#!/usr/bin/env bash
# Smoke test of the TraitBank export, run by hand (not by Maven): it needs Docker and a local Neo4j server
# that already holds the dump (see src/main/neo4j/README.md). It exports two seed pages and checks the
# files.
#
#   apps/eol-importer/src/test/neo4j/export-smoke.sh [--neo4j http://127.0.0.1:7474] [--out <dir>]
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
main="$here/../../main/neo4j"
neo4j="http://127.0.0.1:7474"
out="$HOME/dev/eol-data/export-smoke"
while [ $# -gt 0 ]; do
  case "$1" in
    --neo4j) neo4j="$2"; shift 2 ;;
    --out) out="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done

rm -rf "$out"
"$main/export-traitbank.sh" --loaded --neo4j "$neo4j" --out "$out" --pages 1045608,2682739 \
  --check-summary "$here/check-summary-2026-06-26.txt" --dump graph.db-20260626-170239-neo4j-v5.2.30.dump \
  --md5 464bf234fe5170d42d5a726c71d91a95
python3 -I "$here/export_smoke_check.py" --out "$out" --neo4j "$neo4j" --exporter "$main/export_traitbank.py"
