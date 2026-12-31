"""Extract the TraitBank test sample from a local Neo4j load of EOL's TraitBank dump.

Run by hand, once per sample refresh, with the dump loaded into a local neo4j:5.26 server (see
apps/eol-importer/src/main/neo4j/README.md). It reads through Neo4j's HTTP API on localhost, which needs no
driver, and writes the six seed files of eol-repository-test.

    python3 -I extract_trait_seed.py \
        --neo4j http://127.0.0.1:7474 \
        --allowed <resource id -> {licence, zenodoRecord}, CC0 and CC-BY sources only> \
        --eol-resources <EOL's resources.json, saved from eol.org> \
        --taxa external-authorities/eol/eol-repository-test/src/main/resources/eol/eol-taxa.json \
        --out external-authorities/eol/eol-repository-test/src/main/resources/eol

Only records from CC0 and CC-BY sources are taken: the repository is public under Apache-2.0. The ten
PARTNER_RECORDS are the one hand-made choice: see there. Every read
starts from Trait nodes or from a page id filter, never walks a whole relationship type: the June 2026
store has broken relationship chains (design, "Snapshot").
"""
import argparse
import hashlib
import json
import re
import sys
import urllib.request
from collections import OrderedDict

SEED_PAGES = OrderedDict([(1045608, 12), (2682739, 8), (396549, 6), (166, 4), (1151806, 6)])
# Global Biotic Interactions: no CC licence on Zenodo, so its records stay out, except PARTNER_RECORDS.
UNKNOWN_LICENCE_RESOURCE = 396
# Who is recorded with an organism (EolTraitQuery.traits().partners) can only be tested on page-valued records, and no
# CC0 or CC-BY resource has one about these pages. GloBI gathers its records from other databases, each under its own
# licence, so these ten were checked one by one at their source: nine are iNaturalist observations their observers
# published under CC0 or CC BY, and one is from the Natural History Museum's HOSTS database, which is CC0. Add no
# other record of resource 396 without the same check.
PARTNER_RECORDS = [
    "R20-PK130045329",  # Argiope aurantia preys on Battus philenor (CC BY)
    "R20-PK129204658",  # Battus philenor visits flowers of Raphanus sativus (CC BY)
    "R20-PK129481448",  # the same, a second observation (CC BY)
    "R20-PK128670744",  # Battus philenor visits flowers of Helianthus annuus (CC0)
    "R20-PK131170444",  # Battus philenor has host Aristolochia erecta (HOSTS, CC0)
    "R20-PK128703173",  # Battus philenor eats Aristolochia californica, whose page is in no EOL tree (CC0)
    "R20-PK129986681",  # Phidippus audax preys on Apis mellifera (CC0)
    "R20-PK129961977",  # Sceloporus occidentalis eats Apis mellifera (CC0)
    "R20-PK128657324",  # Apis mellifera visits flowers of Trifolium repens (CC BY)
    "R20-PK129861801",  # Apis mellifera preys on itself (CC0)
]
RELEASE = {
    "name": "traits-2026-06-26",
    "snapshot": "2026-06-26",
    "zenodoRecord": "22927080",
    "archiveMd5": "464bf234fe5170d42d5a726c71d91a95",
    "licence": "cc-by-4.0",
    "importedAt": "2026-12-10T00:00:00Z",
    "traitCount": 19640072,
    "metadataCount": 24031512,
    "inferredCount": 13335092,
    "resourceCount": 755,
}

TRAIT_FIELDS = """
  t.eol_pk AS pk, p.page_id AS page, r.resource_id AS resource,
  [(t)-[:predicate]->(x) | x.uri][0] AS predicate,
  [(t)-[:object_term]->(x) | x.uri][0] AS valueTerm,
  [(t)-[:object_page]->(x) | x.page_id][0] AS objectPage,
  [(t)-[:units_term]->(x) | x.uri][0] AS units,
  [(t)-[:normal_units_term]->(x) | x.uri][0] AS normalUnits,
  [(t)-[:sex_term]->(x) | x.uri][0] AS sex,
  [(t)-[:lifestage_term]->(x) | x.uri][0] AS lifeStage,
  [(t)-[:statistical_method_term]->(x) | x.uri][0] AS statisticalMethod,
  [(t)-[:compiler]->(x) | x.uri] AS compilers,
  [(t)-[:contributor]->(x) | x.uri] AS contributors,
  [(t)-[:determined_by]->(x) | x.uri] AS determinedBy,
  [(t)-[:metadata]->(m) | m.eol_pk] AS metadata,
  t.literal AS literal, t.measurement AS measurement, t.normal_measurement AS normal,
  t.scientific_name AS scientificName, t.source AS source, t.citation AS citation, t.method AS method,
  t.remarks AS remarks, t.sample_size AS sampleSize
"""


def cypher(url, statement, **params):
    body = json.dumps({"statements": [{"statement": statement, "parameters": params}]}).encode()
    request = urllib.request.Request(url + "/db/neo4j/tx/commit", body, {"Content-Type": "application/json"})
    answer = json.load(urllib.request.urlopen(request, timeout=1800))
    if answer["errors"]:
        raise SystemExit(answer["errors"])
    result = answer["results"][0]
    return [dict(zip(result["columns"], row["row"])) for row in result["data"]]


def strip_html(text):
    """The source's scientific name without markup, as the importer stores it (design: HTML stripped at import)."""
    return None if text is None else re.sub(r"<[^>]+>", "", text).strip() or None


def slug(pk):
    return pk.lower()


def term_name(uri):
    return "t-" + hashlib.sha256(uri.encode("utf-8")).hexdigest()[:20]


def value_of(row):
    if row.get("objectPage") is not None:
        return {"kind": "page", "page": str(row["objectPage"])}
    if row.get("valueTerm"):
        return {"kind": "term", "term": row["valueTerm"]}
    if row.get("measurement") is not None:
        return {"kind": "measurement", "measurement": str(row["measurement"]), "units": row.get("units"),
                "normal": None if row.get("normal") in (None, "") else str(row["normal"]),
                "normalUnits": row.get("normalUnits")}
    if row.get("literal") not in (None, ""):
        return {"kind": "literal", "text": row["literal"]}
    return None


def pick_traits(url, ok, slice_pages):
    chosen = OrderedDict()

    def take(rows, limit, why):
        taken = 0
        seen_predicates = set()
        for row in sorted(rows, key=lambda r: r["pk"]):
            if taken >= limit:
                break
            if row["pk"] in chosen or row["predicate"] is None or value_of(row) is None:
                continue
            if row["predicate"] in seen_predicates and len(rows) > limit:
                continue
            seen_predicates.add(row["predicate"])
            chosen[row["pk"]] = dict(row, why=why)
            taken += 1
        return taken

    whole = "MATCH (p:Page)-[:trait]->(t:Trait)-[:supplier]->(r:Resource) WHERE r.resource_id IN $ok AND "
    for page, limit in SEED_PAGES.items():
        rows = cypher(url, whole + "p.page_id = $page RETURN" + TRAIT_FIELDS, ok=ok, page=page)
        take(rows, limit, "seed page %d" % page)

    must = [
        ("life stage + normalised units", "EXISTS {(t)-[:lifestage_term]->()} AND EXISTS {(t)-[:normal_units_term]->()}"),
        ("sex", "EXISTS {(t)-[:sex_term]->()}"),
        ("literal", "t.literal IS NOT NULL AND t.measurement IS NULL"
                    " AND NOT EXISTS {(t)-[:object_term]->()} AND NOT EXISTS {(t)-[:object_page]->()}"),
        ("statistical method", "EXISTS {(t)-[:statistical_method_term]->()}"),
    ]
    for why, condition in must:
        rows = cypher(url, whole + "p.page_id IN $slice AND " + condition + " RETURN" + TRAIT_FIELDS + " LIMIT 50",
                      ok=ok, slice=slice_pages)
        if take(rows, 1, why) == 0:
            print("no %s record from an allowed source on a slice page" % why, file=sys.stderr)

    rows = cypher(url, "MATCH (t:Trait)-[:object_page]->(o:Page) WHERE o.page_id IN $slice"
                       " MATCH (t)-[:supplier]->(r:Resource) WHERE r.resource_id IN $ok"
                       " MATCH (p:Page)-[:trait]->(t) RETURN" + TRAIT_FIELDS + " LIMIT 50", ok=ok, slice=slice_pages)
    if take(rows, 1, "page value") == 0:
        print("no page-valued record from an allowed source points at a slice page", file=sys.stderr)

    rows = cypher(url, whole + "NOT p.page_id IN $slice AND p.page_id IS NOT NULL RETURN" + TRAIT_FIELDS
                  + " LIMIT 20", ok=ok, slice=slice_pages)
    take(rows, 1, "page outside the DH seed slice")

    inherited = cypher(url, "MATCH (p:Page)-[:inferred_trait]->(t:Trait)-[:supplier]->(r:Resource)"
                            " WHERE p.page_id IN $pages AND r.resource_id IN $ok"
                            " MATCH (home:Page)-[:trait]->(t)"
                            " RETURN p.page_id AS inheritedBy, " + TRAIT_FIELDS.replace("p.page_id AS page", "home.page_id AS page"),
                       ok=ok, pages=list(SEED_PAGES))
    links = []
    for row in inherited:
        if row["predicate"] is None or value_of(row) is None:
            continue
        chosen.setdefault(row["pk"], dict(row, why="inherited by %d" % row["inheritedBy"]))
        links.append((row["inheritedBy"], row["pk"]))

    partners = cypher(url, "MATCH (t:Trait) WHERE t.eol_pk IN $pks MATCH (t)-[:supplier]->(r:Resource)"
                           " MATCH (p:Page)-[:trait]->(t) RETURN" + TRAIT_FIELDS, pks=PARTNER_RECORDS)
    missing = set(PARTNER_RECORDS) - {row["pk"] for row in partners}
    if missing:
        raise SystemExit("partner records not in the graph: %s" % sorted(missing))
    for row in sorted(partners, key=lambda r: r["pk"]):
        chosen[row["pk"]] = dict(row, why="partner record")
    return chosen, links


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--neo4j", default="http://127.0.0.1:7474")
    parser.add_argument("--allowed", required=True)
    parser.add_argument("--eol-resources", required=True)
    parser.add_argument("--taxa", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    allowed = json.load(open(args.allowed, encoding="utf-8"))
    ok = sorted(int(k) for k in allowed)
    slice_pages = sorted({int(t["pageId"]) for t in json.load(open(args.taxa, encoding="utf-8")) if t.get("pageId")})
    eol_resources = {r["id"]: r for r in json.load(open(args.eol_resources, encoding="utf-8"))["resources"]}

    chosen, links = pick_traits(args.neo4j, ok, slice_pages)

    traits = []
    for pk, row in chosen.items():
        traits.append(OrderedDict([
            ("name", slug(pk)), ("page", str(row["page"])), ("resource", "resource-%d" % row["resource"]),
            ("predicate", row["predicate"]), ("value", value_of(row)),
            ("scientificName", strip_html(row["scientificName"])), ("source", row["source"]), ("citation", row["citation"]),
            ("method", row["method"]), ("remarks", row["remarks"]),
            ("sampleSize", None if row["sampleSize"] in (None, "") else str(row["sampleSize"])),
            ("sex", row["sex"]), ("lifeStage", row["lifeStage"]), ("statisticalMethod", row["statisticalMethod"]),
            ("compilers", sorted(set(row["compilers"]))), ("contributors", sorted(set(row["contributors"]))),
            ("determinedBy", sorted(set(row["determinedBy"]))),
            ("metadata", [slug(m) for m in row["metadata"]]),
        ]))

    metadata_pks = sorted({m for row in chosen.values() for m in row["metadata"]})
    metadata_rows = cypher(args.neo4j, "UNWIND $pks AS pk MATCH (m:MetaData {eol_pk: pk}) RETURN m.eol_pk AS pk,"
                                       " [(m)-[:predicate]->(x) | x.uri][0] AS predicate,"
                                       " [(m)-[:object_term]->(x) | x.uri][0] AS valueTerm,"
                                       " [(m)-[:units_term]->(x) | x.uri][0] AS units,"
                                       " m.literal AS literal, m.measurement AS measurement", pks=metadata_pks)
    metadata = []
    for row in metadata_rows:
        value = value_of(dict(row, objectPage=None, normal=None, normalUnits=None))
        if row["predicate"] is None or value is None:
            print("metadata %s is incomplete; its links are dropped" % row["pk"], file=sys.stderr)
            continue
        metadata.append(OrderedDict([("name", slug(row["pk"])), ("predicate", row["predicate"]), ("value", value)]))
    kept = {m["name"] for m in metadata}
    for trait in traits:
        trait["metadata"] = [m for m in trait["metadata"] if m in kept]

    uris = set()
    for trait in traits:
        uris.add(trait["predicate"])
        for key in ("sex", "lifeStage", "statisticalMethod"):
            if trait[key]:
                uris.add(trait[key])
        for key in ("compilers", "contributors", "determinedBy"):
            uris.update(trait[key])
        value = trait["value"]
        for key in ("term", "units", "normalUnits"):
            if value.get(key):
                uris.add(value[key])
    for row in metadata:
        uris.add(row["predicate"])
        for key in ("term", "units"):
            if row["value"].get(key):
                uris.add(row["value"][key])
    term_rows = cypher(args.neo4j, "UNWIND $uris AS u MATCH (t:Term {uri: u}) RETURN t.uri AS uri, t.name AS label,"
                                   " t.type AS kind, [(t)-[:parent_term]->(x) | x.uri] AS parents", uris=sorted(uris))
    found = {row["uri"] for row in term_rows}
    for missing in sorted(uris - found):
        print("term not in the graph, kept label-less: %s" % missing, file=sys.stderr)
        term_rows.append({"uri": missing, "label": None, "kind": None, "parents": []})
    kinds = {"value": "VALUE", "measurement": "MEASUREMENT", "metadata": "METADATA", "association": "ASSOCIATION"}
    terms = [OrderedDict([("name", term_name(row["uri"])), ("uri", row["uri"]), ("label", row["label"] or None),
                          ("kind", kinds.get(row["kind"])),
                          ("parents", sorted(p for p in row["parents"] if p in uris))]) for row in term_rows]

    resource_ids = sorted({int(t["resource"].split("-")[1]) for t in traits} | {UNKNOWN_LICENCE_RESOURCE})
    resource_rows = cypher(args.neo4j, "UNWIND $ids AS id MATCH (r:Resource {resource_id: id}) RETURN r.resource_id AS id,"
                                       " r.repository_id AS repositoryId, r.name AS name, r.description AS description",
                           ids=resource_ids)
    resources = []
    for row in resource_rows:
        partner = (eol_resources.get(row["id"]) or {}).get("partner") or {}
        home = partner.get("homepage_url")
        licence = allowed.get(str(row["id"]))
        resources.append(OrderedDict([
            ("name", "resource-%d" % row["id"]), ("resourceId", row["id"]), ("title", row["name"]),
            ("partner", partner.get("name")),
            ("partnerHome", home if home and home.startswith(("http://", "https://")) else None),
            ("description", row["description"] or None), ("repositoryId", row["repositoryId"]),
            ("zenodoRecord", licence["zenodoRecord"] if licence else None),
            ("licence", licence["licence"] if licence else "unknown"),
            ("licenceOrigin", "ZENODO" if licence else "NONE"),
        ]))

    inherited = [OrderedDict([("name", "%d-%s" % (page, slug(pk))), ("page", str(page)), ("trait", slug(pk))])
                 for page, pk in sorted(set(links))]

    def write(name, rows):
        rows = sorted(rows, key=lambda r: r["name"])
        with open(args.out + "/" + name, "w", encoding="utf-8") as f:
            json.dump(rows, f, ensure_ascii=False, indent=2)
            f.write("\n")
        print("%s: %d" % (name, len(rows)), file=sys.stderr)

    write("eol-traits.json", traits)
    write("eol-trait-metadata.json", metadata)
    write("eol-terms.json", terms)
    write("eol-trait-resources.json", resources)
    write("eol-inherited-traits.json", inherited)
    write("eol-trait-releases.json", [RELEASE])
    for pk, row in chosen.items():
        print("%-22s %s" % (pk, row["why"]), file=sys.stderr)


if __name__ == "__main__":
    main()
