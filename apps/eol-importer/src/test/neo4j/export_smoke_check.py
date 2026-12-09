"""Checks an export made by export-smoke.sh: every file parses as CSV under its header; every text field of
every exported trait and metadata record reads back equal to the value Neo4j holds; a value with a quote, a
comma and a newline round-trips through the exporter's own writer; source.txt names the dump and its md5."""
import argparse
import csv
import importlib.util
import json
import os
import sys
import tempfile
import urllib.request

TEXT_FIELDS = {"traits.csv": ("literal", "scientific_name", "source", "citation", "method", "remarks"),
               "metadata.csv": ("literal",)}
LABEL = {"traits.csv": "Trait", "metadata.csv": "MetaData"}


def fail(message):
    print("FAIL: " + message, file=sys.stderr)
    sys.exit(1)


def cypher(url, statement, **params):
    body = json.dumps({"statements": [{"statement": statement, "parameters": params}]}).encode()
    request = urllib.request.Request(url + "/db/neo4j/tx/commit", body, {"Content-Type": "application/json"})
    answer = json.load(urllib.request.urlopen(request, timeout=600))
    if answer["errors"]:
        fail(str(answer["errors"]))
    result = answer["results"][0]
    return [dict(zip(result["columns"], row["row"])) for row in result["data"]]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", required=True)
    parser.add_argument("--neo4j", required=True)
    parser.add_argument("--exporter", required=True)
    args = parser.parse_args()

    sys.dont_write_bytecode = True  # no __pycache__ beside the exporter in the source tree
    spec = importlib.util.spec_from_file_location("export_traitbank", args.exporter)
    exporter = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(exporter)

    for name, header in exporter.FILES.items():
        with open(os.path.join(args.out, name), encoding="utf-8", newline="") as f:
            reader = csv.reader(f)
            if next(reader) != header:
                fail("%s: header is not %s" % (name, header))
            for row in reader:
                if len(row) != len(header):
                    fail("%s: a row has %d fields, not %d: %s" % (name, len(row), len(header), row[:3]))
    print("every file parses under its header")

    for name, fields in TEXT_FIELDS.items():
        with open(os.path.join(args.out, name), encoding="utf-8", newline="") as f:
            rows = list(csv.DictReader(f))
        if not rows:
            fail("%s is empty" % name)
        held = {}
        pks = [r["eol_pk"] for r in rows]
        for start in range(0, len(pks), 5000):
            for r in cypher(args.neo4j, "UNWIND $pks AS pk MATCH (n:%s {eol_pk: pk}) RETURN n.eol_pk AS pk, %s"
                            % (LABEL[name], ", ".join("n.%s AS %s" % (f, f) for f in fields)),
                            pks=pks[start:start + 5000]):
                held[r["pk"]] = r
        compared = 0
        for row in rows:
            for field in fields:
                expected = exporter.text(held[row["eol_pk"]][field])
                if row[field] != expected:
                    fail("%s %s.%s: read %r, Neo4j holds %r" % (name, row["eol_pk"], field, row[field], expected))
                compared += 1
        print("%s: %d text fields equal Neo4j's" % (name, compared))

    awkward = 'He said "no, not here",\nthen left; ünïcödé'
    scratch = tempfile.mkdtemp()
    writers = exporter.Writers(scratch)
    writers.write("metadata.csv", ["Reference-1", None, None, awkward, None, None])
    writers.close()
    with open(os.path.join(scratch, "metadata.csv"), encoding="utf-8", newline="") as f:
        if list(csv.DictReader(f))[0]["literal"] != awkward:
            fail("roundTrip_keepsQuotesNewlinesAndCommas")
    print("roundTrip_keepsQuotesNewlinesAndCommas")

    with open(os.path.join(args.out, "source.txt"), encoding="utf-8") as f:
        source = dict(line.rstrip("\n").split("=", 1) for line in f if "=" in line)
    if source.get("dump") != "graph.db-20260626-170239-neo4j-v5.2.30.dump":
        fail("source.txt does not name the dump")
    if source.get("md5") != "464bf234fe5170d42d5a726c71d91a95":
        fail("source.txt does not carry the md5")
    print("source.txt names the dump and md5")
    print("PASS")


if __name__ == "__main__":
    main()
