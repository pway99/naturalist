"""Export TraitBank from a local Neo4j server into the CSV set eol-importer's `traits load` reads.

Called by export-traitbank.sh, which loads the dump and starts the server; run it directly only against a
server that already holds the dump. It talks to Neo4j's HTTP API on localhost, so it needs no driver, and
to the server's container (`docker exec ... cypher-shell`) only to stream id lists.

The export judges nothing (design, "The export step"): every Trait node is written whole or not, and the
importer decides. Each read starts from a Trait, MetaData, Term or Resource node, found by id; nothing walks
a whole relationship type or goes page-first, because the June 2026 store has broken relationship chains.
A batch that fails is split in halves until the node that fails is alone; that node goes to
unreadable.csv with the error, and the rest are exported.

    python3 -I export_traitbank.py --out <dir> [--neo4j http://127.0.0.1:7474] [--container <name>]
                                   [--pages 1045608,2682739] [--batch 10000]
"""
import argparse
import csv
import json
import os
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))

FILES = {
    "traits.csv": ["eol_pk", "page_id", "resource_id", "predicate", "value_term", "object_page_id", "literal",
                   "measurement", "units", "normal_measurement", "normal_units", "scientific_name", "source",
                   "citation", "method", "remarks", "sample_size", "sex", "life_stage", "statistical_method"],
    "trait_people.csv": ["eol_pk", "role", "term"],
    "metadata.csv": ["eol_pk", "predicate", "value_term", "literal", "measurement", "units"],
    "trait_metadata.csv": ["trait_pk", "metadata_pk", "position"],
    "inferred.csv": ["page_id", "trait_pk"],
    "terms.csv": ["uri", "label", "kind"],
    "term_parents.csv": ["uri", "parent_uri"],
    "resources.csv": ["resource_id", "repository_id", "name", "description"],
    "unreadable.csv": ["node_id", "eol_pk", "error"],
}
PEOPLE = (("compilers", "compiler"), ("contributors", "contributor"), ("determined_by", "determined_by"))


class BatchFailed(Exception):
    pass


class Neo4j:
    def __init__(self, url):
        self.url = url.rstrip("/") + "/db/neo4j/tx/commit"

    def run(self, statement, **params):
        body = json.dumps({"statements": [{"statement": statement, "parameters": params}]}).encode()
        request = urllib.request.Request(self.url, body, {"Content-Type": "application/json"})
        try:
            answer = json.load(urllib.request.urlopen(request, timeout=3600))
        except urllib.error.URLError as e:
            raise BatchFailed(str(e))
        if answer["errors"]:
            raise BatchFailed("; ".join(e.get("message", e.get("code", "")) for e in answer["errors"]))
        result = answer["results"][0]
        return [dict(zip(result["columns"], row["row"])) for row in result["data"]]


def cypher(name):
    with open(os.path.join(HERE, name), encoding="utf-8") as f:
        return f.read()


def text(value):
    """A CSV field: empty for null, numbers as Neo4j gave them, everything else as text."""
    if value is None:
        return ""
    if isinstance(value, bool):
        return "true" if value else "false"
    if isinstance(value, float) and value.is_integer():
        return str(int(value)) if abs(value) < 1e15 else repr(value)
    return str(value)


class Writers:
    def __init__(self, out):
        self.handles = {}
        self.writers = {}
        self.rows = {}
        for name, header in FILES.items():
            handle = open(os.path.join(out, name), "w", encoding="utf-8", newline="")
            writer = csv.writer(handle, quoting=csv.QUOTE_MINIMAL, lineterminator="\n")
            writer.writerow(header)
            self.handles[name], self.writers[name], self.rows[name] = handle, writer, 0

    def write(self, name, values):
        self.writers[name].writerow([text(v) for v in values])
        self.rows[name] += 1

    def close(self):
        for handle in self.handles.values():
            handle.close()


def read_ids(neo4j, query, ids, on_rows, writers, eol_pk_of):
    """Runs `query` for `ids`; on failure splits the batch until a lone failing node is left."""
    try:
        on_rows(neo4j.run(query, ids=ids))
    except BatchFailed as e:
        if len(ids) == 1:
            try:
                pk = eol_pk_of(ids[0])
            except BatchFailed:
                pk = None
            writers.write("unreadable.csv", [ids[0], pk, str(e).replace("\n", " ")[:500]])
            return
        half = len(ids) // 2
        read_ids(neo4j, query, ids[:half], on_rows, writers, eol_pk_of)
        read_ids(neo4j, query, ids[half:], on_rows, writers, eol_pk_of)


def batches(path, size):
    batch = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            line = line.strip()
            if line.isdigit():
                batch.append(int(line))
                if len(batch) == size:
                    yield batch
                    batch = []
    if batch:
        yield batch


def stream_ids(container, statement, path):
    """Writes the ids a label scan returns, one per line, through cypher-shell so nothing is held in memory."""
    with open(path, "w", encoding="utf-8") as out:
        subprocess.run(["docker", "exec", container, "cypher-shell", "--format", "plain", statement],
                       stdout=out, check=True)


def progress(label, done, started):
    elapsed = time.time() - started
    print("%s: %d in %.0f s" % (label, done, elapsed), file=sys.stderr, flush=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", required=True)
    parser.add_argument("--neo4j", default="http://127.0.0.1:7474")
    parser.add_argument("--container", default="eol-traitbank-neo4j")
    parser.add_argument("--pages", help="comma-separated page ids: export only their traits (smoke test)")
    parser.add_argument("--batch", type=int, default=10000)
    args = parser.parse_args()

    os.makedirs(args.out, exist_ok=True)
    neo4j = Neo4j(args.neo4j)
    writers = Writers(args.out)
    work = tempfile.mkdtemp(prefix="traitbank-ids-", dir=args.out)
    trait_ids = os.path.join(work, "trait-ids.txt")
    metadata_ids = os.path.join(work, "metadata-ids.txt")

    if args.pages:
        pages = [int(p) for p in args.pages.split(",")]
        with open(trait_ids, "w", encoding="utf-8") as f:
            for row in neo4j.run(cypher("slice-traits.cypher"), pages=pages):
                f.write("%d\n" % row["node_id"])
    else:
        stream_ids(args.container, "MATCH (t:Trait) RETURN id(t)", trait_ids)

    def trait_pk(node_id):
        return neo4j.run("MATCH (t) WHERE id(t) = $i RETURN t.eol_pk AS pk", i=node_id)[0]["pk"]

    seen_metadata = open(metadata_ids, "w", encoding="utf-8")

    def on_traits(rows):
        for r in rows:
            pk = r["eol_pk"]
            writers.write("traits.csv", [pk, r["page_id"], r["resource_id"], r["predicate"], r["value_term"],
                                         r["object_page_id"], r["literal"], r["measurement"], r["units"],
                                         r["normal_measurement"], r["normal_units"], r["scientific_name"],
                                         r["source"], r["citation"], r["method"], r["remarks"],
                                         r["sample_size"], r["sex"], r["life_stage"], r["statistical_method"]])
            for key, role in PEOPLE:
                for term in r[key]:
                    writers.write("trait_people.csv", [pk, role, term])
            for position, metadata_pk in enumerate(r["metadata"]):
                writers.write("trait_metadata.csv", [pk, metadata_pk, position])
            for node_id in r["metadata_node_ids"]:
                seen_metadata.write("%d\n" % node_id)
            for page in r["inferred_by"]:
                writers.write("inferred.csv", [page, pk])

    started, done = time.time(), 0
    query = cypher("traits.cypher")
    for ids in batches(trait_ids, args.batch):
        read_ids(neo4j, query, ids, on_traits, writers, trait_pk)
        done += len(ids)
        if done % (args.batch * 50) == 0:
            progress("traits", done, started)
    seen_metadata.close()
    progress("traits", done, started)

    unique_metadata = metadata_ids + ".unique"
    with open(unique_metadata, "w", encoding="utf-8") as out:
        subprocess.run(["sort", "-n", "-u", "-S", "1G", metadata_ids], stdout=out, check=True)

    def on_metadata(rows):
        for r in rows:
            writers.write("metadata.csv", [r["eol_pk"], r["predicate"], r["value_term"], r["literal"],
                                           r["measurement"], r["units"]])

    started, done = time.time(), 0
    query = cypher("metadata.cypher")
    for ids in batches(unique_metadata, args.batch):
        read_ids(neo4j, query, ids, on_metadata, writers, trait_pk)
        done += len(ids)
        if done % (args.batch * 50) == 0:
            progress("metadata", done, started)
    progress("metadata", done, started)

    def on_terms(rows):
        for r in rows:
            writers.write("terms.csv", [r["uri"], r["label"], r["kind"]])
            for parent in r["parents"]:
                writers.write("term_parents.csv", [r["uri"], parent])

    def on_resources(rows):
        for r in rows:
            writers.write("resources.csv", [r["resource_id"], r["repository_id"], r["name"], r["description"]])

    def no_pk(node_id):
        return None

    for label, name, handler in (("Term", "terms.cypher", on_terms), ("Resource", "resources.cypher", on_resources)):
        ids = [row["i"] for row in neo4j.run("MATCH (n:%s) RETURN id(n) AS i" % label)]
        for start in range(0, len(ids), args.batch):
            read_ids(neo4j, cypher(name), ids[start:start + args.batch], handler, writers, no_pk)

    writers.close()
    for path in (trait_ids, metadata_ids, unique_metadata):
        os.remove(path)
    os.rmdir(work)
    with open(os.path.join(args.out, "rows.txt"), "w", encoding="utf-8") as f:
        for name in FILES:
            key = "unreadable" if name == "unreadable.csv" else "rows." + name
            f.write("%s=%d\n" % (key, writers.rows[name]))
    print(json.dumps(writers.rows), file=sys.stderr)


if __name__ == "__main__":
    main()
