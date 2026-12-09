#!/usr/bin/env bash
# Exports EOL TraitBank from its Neo4j dump into the CSV set `eol-importer traits load` reads.
# Laptop only, by hand, once per release (design: docs/plans/2026-12-09-eol-traits-design.md,
# "The export step"). Neo4j runs here as an export tool, never as a production database. See README.md.
#
#   export-traitbank.sh --dump-dir <dir with the .dump and signatures-md5.txt> --data-dir <neo4j /data>
#                       --out <dir> [--loaded] [--check-summary <file>] [--pages 1045608,2682739]
#                       [--neo4j http://127.0.0.1:7474] [--container eol-traitbank-neo4j]
#   export-traitbank.sh --loaded --dump <file name> --md5 <md5> --out <dir> ...   (server already up)
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
image="neo4j:5.26-community"
neo4j="http://127.0.0.1:7474"
container="eol-traitbank-neo4j"
dump_dir="" data_dir="" out="" loaded=false check_summary="" pages="" dump="" md5=""

while [ $# -gt 0 ]; do
  case "$1" in
    --dump-dir) dump_dir="$2"; shift 2 ;;
    --data-dir) data_dir="$2"; shift 2 ;;
    --out) out="$2"; shift 2 ;;
    --loaded) loaded=true; shift ;;
    --check-summary) check_summary="$2"; shift 2 ;;
    --pages) pages="$2"; shift 2 ;;
    --neo4j) neo4j="$2"; shift 2 ;;
    --container) container="$2"; shift 2 ;;
    --dump) dump="$2"; shift 2 ;;
    --md5) md5="$2"; shift 2 ;;
    *) echo "unknown argument: $1" >&2; exit 2 ;;
  esac
done
[ -n "$out" ] || { echo "--out is required" >&2; exit 2; }
mkdir -p "$out"

up() { curl -s -o /dev/null "$neo4j"; }

# 1. The dump and its md5, checked against the release's signatures-md5.txt.
if [ -n "$dump_dir" ]; then
  dump="$(cd "$dump_dir" && ls graph.db-*-neo4j-v5*.dump | head -1)"
  expected="$(grep -F "  $dump" "$dump_dir/signatures-md5.txt" | sed 's|^hash://md5/||; s| .*||')"
  if [ -z "$md5" ]; then
    echo "md5 of $dump ..." >&2
    md5="$(md5 -q "$dump_dir/$dump" 2>/dev/null || md5sum "$dump_dir/$dump" | cut -d' ' -f1)"
  fi
  [ "$md5" = "$expected" ] || { echo "md5 $md5 is not the release's $expected" >&2; exit 1; }
fi
[ -n "$dump" ] && [ -n "$md5" ] || { echo "give --dump-dir, or --dump and --md5" >&2; exit 2; }
snapshot="$(echo "$dump" | sed -E 's/^graph\.db-([0-9]{4})([0-9]{2})([0-9]{2}).*/\1-\2-\3/')"

# 2. Load, unless the data folder already holds this dump.
if ! $loaded; then
  [ -n "$data_dir" ] && [ -n "$dump_dir" ] || { echo "loading needs --dump-dir and --data-dir" >&2; exit 2; }
  if up; then echo "a server answers at $neo4j: stop it before loading" >&2; exit 1; fi
  docker run --rm -i -v "$data_dir:/data" "$image" \
    neo4j-admin database load neo4j --from-stdin --overwrite-destination=true < "$dump_dir/$dump"
fi

# 3. The consistency check's summary: given, or run now (about 30 minutes, server stopped).
if [ -n "$check_summary" ]; then
  cp "$check_summary" "$out/check-summary.txt"
else
  [ -n "$data_dir" ] || { echo "the check needs --data-dir, or give --check-summary" >&2; exit 2; }
  if up; then echo "a server answers at $neo4j: stop it before the check, or give --check-summary" >&2; exit 1; fi
  mkdir -p "$out/check-report"
  docker run --rm -v "$data_dir:/data" -v "$(cd "$out" && pwd)/check-report:/report" "$image" \
    neo4j-admin database check neo4j --report-path=/report > "$out/check-output.txt" 2>&1 || true
  errors="$(grep -Eio '[0-9,]+ (inconsistenc|errors?)' "$out/check-output.txt" | head -1 | tr -dc '0-9')"
  records="$(grep -Ei 'relationship' "$out/check-output.txt" | grep -Eo '[0-9,]+' | head -1 | tr -dc '0-9')"
  printf 'check_errors=%s\ncheck_relationship_records=%s\n' "${errors:-see check-output.txt}" \
    "${records:-see check-output.txt}" > "$out/check-summary.txt"
fi

# 4. The server: bound to 127.0.0.1, authentication off. Started here only if none answers.
started=false
if ! up; then
  if docker container inspect "$container" > /dev/null 2>&1; then
    docker start "$container" > /dev/null
  else
    [ -n "$data_dir" ] || { echo "starting a server needs --data-dir" >&2; exit 2; }
    docker run -d --name "$container" -p 127.0.0.1:7474:7474 -p 127.0.0.1:7687:7687 \
      -v "$data_dir:/data" -e NEO4J_AUTH=none -e NEO4J_server_memory_heap_max__size=3g \
      -e NEO4J_server_memory_pagecache_size=3g -e NEO4J_dbms_usage__report_enabled=false "$image" > /dev/null
  fi
  started=true
  until up; do sleep 3; done
fi
version="$(curl -s "$neo4j" | python3 -I -c 'import json,sys; print(json.load(sys.stdin).get("neo4j_version",""))')"

# 5. The export.
python3 -I "$here/export_traitbank.py" --out "$out" --neo4j "$neo4j" --container "$container" \
  ${pages:+--pages "$pages"}

{
  echo "dump=$dump"
  echo "md5=$md5"
  echo "snapshot=$snapshot"
  echo "neo4j=$version"
  cat "$out/check-summary.txt"
  cat "$out/rows.txt"
} > "$out/source.txt"
rm "$out/rows.txt" "$out/check-summary.txt"

if $started; then docker stop "$container" > /dev/null; fi
echo "wrote $out" >&2
