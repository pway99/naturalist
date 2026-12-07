#!/bin/sh
# One-off, after 2026-12-06-move-spiders-to-arachnids.sql has committed: moves each moved image's photo and tile from
# <images root>/insects/ to <images root>/arachnids/ (FilesystemImageStore keeps a photo at <space>/<name> and its tile
# at <space>/tiles/<name>). Runbook: docs/runbooks/local-stack.md, "Moving the spiders to arachnids (one-off)".
#
# Usage: 2026-12-06-move-spider-photos.sh [--check] <images root> <psql output of the SQL step>
#
# The names are the SQL step's "move-photo <resource_name>" NOTICE lines. It refuses (exit 1, nothing moved) unless
# the psql output shows the transaction committed: no ERROR line, and its last non-empty line is DO.
#
# --check moves nothing: it reports every named photo or tile missing from insects/ and every target already in
# arachnids/, and exits 1 if there is any.
#
# Without --check it checks every name before it moves anything, and refuses (exit 1, nothing moved) if a name is not a
# plain file name, if a photo is missing from insects/, or if a photo or tile already exists in arachnids/. A missing
# tile is reported and skipped: the photo still moves, and db-init writes its tile on the next start
# (Seeding.conformPhotos). Each photo moves before its tile, and a "moved <name>" line follows both, so after a failure
# midway the names without that line are the ones still to move. POSIX sh, so it runs in any of the stack's containers.
set -eu
set -f

check=0
if [ "${1:-}" = "--check" ]; then
    check=1
    shift
fi
if [ "$#" -ne 2 ]; then
    echo "Usage: $0 [--check] <images root> <psql output of the SQL step>" >&2
    exit 2
fi
root=$1
log=$2
from="$root/insects"
to="$root/arachnids"

[ -d "$from" ] || { echo "No such directory: $from" >&2; exit 1; }
[ -f "$log" ] || { echo "No such file: $log" >&2; exit 1; }

if grep -q 'ERROR' "$log"; then
    echo "Refusing: $log has an ERROR line, so the SQL step changed nothing. Nothing was moved." >&2
    exit 1
fi
last=$(sed -n '/[^[:space:]]/h; ${x;p;}' "$log" | sed 's/[[:space:]]*$//')
if [ "$last" != "DO" ]; then
    echo "Refusing: the last line of $log is not DO, so it does not show the SQL step committed. Nothing was moved." >&2
    exit 1
fi

names=$(sed -n 's/.*NOTICE:  *move-photo \([^ ]*\) *$/\1/p' "$log")
if [ -z "$names" ]; then
    echo "No move-photo lines in $log: nothing to move."
    exit 0
fi

refused=0
for name in $names; do
    case "$name" in
        .* | */* | *[!A-Za-z0-9._-]*)
            echo "Refusing: not a plain file name: $name" >&2; refused=1; continue ;;
    esac
    [ -f "$from/$name" ] || { echo "Refusing: no photo $from/$name" >&2; refused=1; }
    if [ "$check" -eq 1 ] && [ ! -f "$from/tiles/$name" ]; then
        echo "Missing: no tile $from/tiles/$name" >&2; refused=1
    fi
    [ -e "$to/$name" ] && { echo "Refusing: $to/$name already exists" >&2; refused=1; }
    [ -e "$to/tiles/$name" ] && { echo "Refusing: $to/tiles/$name already exists" >&2; refused=1; }
done
if [ "$check" -eq 1 ]; then
    if [ "$refused" -ne 0 ]; then
        echo "Check failed. Nothing was moved." >&2
        exit 1
    fi
    echo "Check passed: every photo and tile is in $from, and none is in $to yet. Nothing was moved."
    exit 0
fi
if [ "$refused" -ne 0 ]; then
    echo "Nothing was moved." >&2
    exit 1
fi

mkdir -p "$to/tiles"
moved=0
for name in $names; do
    mv "$from/$name" "$to/$name"
    if [ -f "$from/tiles/$name" ]; then
        mv "$from/tiles/$name" "$to/tiles/$name"
    else
        echo "No tile $from/tiles/$name: moved the photo only." >&2
    fi
    moved=$((moved + 1))
    echo "moved $name"
done
echo "Moved $moved photos to $to."
