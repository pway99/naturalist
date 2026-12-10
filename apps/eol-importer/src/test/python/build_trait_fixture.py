"""Build the traits importer IT's fixture: the TraitBank CSV set the export writes, made from the test sample.

Run by hand from the repository root whenever the sample changes, and commit what it writes:

    python3 -I apps/eol-importer/src/test/python/build_trait_fixture.py \
        --seed external-authorities/eol/eol-repository-test/src/main/resources/eol \
        --out apps/eol-importer/src/test/resources/traits-fixture

It writes the nine CSVs, source.txt, the EOL resource list (resources.json) and a licences file
(licences.tsv), and beside the folder the stand-in for the Zenodo archive (traits-fixture-archive.txt) whose
md5 source.txt names. Every CSV has its columns in a shuffled order, so the importer must read them by name.

Beside the sample's records it adds one row for each rejection reason and each counted change, and record R9-PK7, whose texts carry
quotes, commas, newlines, tabs and HTML (Review Focus 2). Neither leaves a trace in the tables the sample's
seeder wrote, apart from R9-PK7 itself and R9-PK9 (a normalised measurement written as a fraction), which the IT leaves out of
the comparison.
"""
import argparse
import csv
import hashlib
import json
import os
import random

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
ROLES = (("compilers", "compiler"), ("contributors", "contributor"), ("determinedBy", "determined_by"))
ARCHIVE = "traits-fixture-archive.txt"
ARCHIVE_TEXT = "Stands in for the TraitBank dump in the traits importer IT; only its md5 matters.\n"

PREDICATE = "http://eol.org/schema/terms/FossilFirst"
UNITS = "http://eol.org/schema/terms/paleo_megaannum"
EXTANT = "http://eol.org/schema/terms/extant"
TRICKY = 'He wrote "never", then, on a new line:\nsee <b>Table 2</b>,\tcolumn 3; ""quoted"" twice'


def trait_pk(slug):
    """EOL's form of a record slug: R573-PK211621440, or the 32 hex unchanged."""
    return slug.upper() if slug.startswith("r") else slug


def metadata_pk(slug):
    """A metadata slug in a mixed-case form, as the dump spells some (the importer lowercases it)."""
    return slug[0].upper() + slug[1:]


def load(seed, name):
    with open(os.path.join(seed, name), encoding="utf-8") as f:
        return json.load(f)


def trait_row(trait):
    value = trait["value"]
    row = {"eol_pk": trait_pk(trait["name"]), "page_id": trait["page"],
           "resource_id": trait["resource"].split("-")[1], "predicate": trait["predicate"],
           "scientific_name": trait["scientificName"], "source": trait["source"], "citation": trait["citation"],
           "method": trait["method"], "remarks": trait["remarks"], "sample_size": trait["sampleSize"],
           "sex": trait["sex"], "life_stage": trait["lifeStage"], "statistical_method": trait["statisticalMethod"]}
    if value["kind"] == "term":
        row["value_term"] = value["term"]
        row["literal"] = value["term"]  # the dump repeats the term's URI as the literal; it is not stored
    elif value["kind"] == "measurement":
        row.update(measurement=value["measurement"], units=value["units"], normal_measurement=value["normal"],
                   normal_units=value["normalUnits"])
    elif value["kind"] == "literal":
        row["literal"] = value["text"]
    else:
        row["object_page_id"] = value["page"]
    return row


def metadata_row(metadata):
    value = metadata["value"]
    row = {"eol_pk": metadata_pk(metadata["name"]), "predicate": metadata["predicate"]}
    if value["kind"] == "term":
        row["value_term"] = value["term"]
    elif value["kind"] == "measurement":
        row.update(measurement=value["measurement"], units=value["units"])
    else:
        row["literal"] = value["text"]
    return row


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--seed", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()

    traits = load(args.seed, "eol-traits.json")
    metadata = load(args.seed, "eol-trait-metadata.json")
    terms = load(args.seed, "eol-terms.json")
    resources = load(args.seed, "eol-trait-resources.json")
    inherited = load(args.seed, "eol-inherited-traits.json")

    rows = {name: [] for name in FILES}
    for trait in traits:
        rows["traits.csv"].append(trait_row(trait))
        for key, role in ROLES:
            for term in trait[key]:
                rows["trait_people.csv"].append({"eol_pk": trait_pk(trait["name"]), "role": role, "term": term})
        for position, slug in enumerate(trait["metadata"]):
            rows["trait_metadata.csv"].append({"trait_pk": trait_pk(trait["name"]), "metadata_pk": metadata_pk(slug),
                                               "position": position})
    # The source's scientific name may carry markup; the importer strips it (this one reads back as the sample's).
    marked = next(r for r in rows["traits.csv"] if r.get("scientific_name"))
    marked["scientific_name"] = "<i>" + marked["scientific_name"] + "</i> "
    rows["metadata.csv"] = [metadata_row(m) for m in metadata]
    rows["inferred.csv"] = [{"page_id": link["page"], "trait_pk": trait_pk(link["trait"])} for link in inherited]
    for term in terms:
        rows["terms.csv"].append({"uri": term["uri"], "label": term["label"],
                                  "kind": term["kind"].lower() if term["kind"] else None})
        for parent in term["parents"]:
            rows["term_parents.csv"].append({"uri": term["uri"], "parent_uri": parent})
    for resource in resources:
        rows["resources.csv"].append({"resource_id": resource["resourceId"], "repository_id": resource["repositoryId"],
                                      "name": resource["title"], "description": resource["description"]})

    # Review Focus 2: texts that must round-trip byte for byte (the scientific name loses its markup).
    rows["traits.csv"].append({"eol_pk": "R9-PK7", "page_id": "1045608", "resource_id": "452", "predicate": PREDICATE,
                               "literal": TRICKY, "scientific_name": "<i>Apis</i>\tmellifera, \"honey\" bee",
                               "source": "https://example.org/r9?a=1,b=\"2\"", "citation": TRICKY,
                               "remarks": "line one\r\nline two\n\nline four", "method": "a,b"})

    # One row per rejection reason.
    sample = rows["traits.csv"][0]
    reject = lambda pk, **cells: dict(sample, eol_pk=pk, **cells)
    rows["traits.csv"] += [
        reject("X9-BAD"),                                                    # bad-pk
        reject("R9-PK1", page_id="12ab"),                                    # bad-page-id
        reject("R9-PK2", page_id=None),                                      # no-page
        reject("R9-PK3", resource_id=None),                                  # no-resource
        reject("R9-PK4", predicate=None),                                    # no-predicate
        {"eol_pk": "R9-PK5", "page_id": "1045608", "resource_id": "452", "predicate": PREDICATE},  # no-value
        {"eol_pk": "R9-PK6", "page_id": "1045608", "resource_id": "452", "predicate": PREDICATE,
         "measurement": "3", "normal_measurement": "three"},                 # unparseable-normal-measurement
    ]
    # A normalised measurement written as a fraction is read as its decimal value, and the record kept.
    rows["traits.csv"].append({"eol_pk": "R9-PK9", "page_id": "1045608", "resource_id": "452", "predicate": PREDICATE,
                               "measurement": "4288", "units": UNITS, "normal_measurement": "67/15625000000",
                               "normal_units": UNITS})
    rows["unreadable.csv"].append({"node_id": 424242, "eol_pk": "R9-PK8",
                                   "error": "NOT PART OF CHAIN! Relationship[1234]"})  # unreadable
    rows["metadata.csv"].append({"eol_pk": "MetaTrait-999", "predicate": PREDICATE, "literal": "nobody's"})
    rows["inferred.csv"].append({"page_id": "1045608", "trait_pk": "R9-PK404"})  # inferred-without-record
    rows["trait_metadata.csv"].append({"trait_pk": "R9-PK405", "metadata_pk": metadata_pk(metadata[0]["name"]),
                                       "position": 0})  # link-without-record
    rows["trait_people.csv"].append({"eol_pk": sample["eol_pk"], "role": "author",
                                     "term": "https://orcid.org/0000-0002-0000-0000"})  # bad-role
    rows["resources.csv"].append({"resource_id": "abc", "name": "No number"})  # bad-resource-id
    rows["term_parents.csv"].append({"uri": terms[0]["uri"], "parent_uri": "http://example.org/terms/nowhere"})

    # One row per change the importer counts and keeps the row for. Each repeats a row the sample already has, so
    # the first row wins and the tables stay the sample's.
    rows["terms.csv"].append({"uri": terms[0]["uri"], "label": "a second row", "kind": "gibberish"})  # unknown-term-kind
    linked = next(t for t in traits if t["metadata"])
    rows["trait_metadata.csv"].append({"trait_pk": trait_pk(linked["name"]), "metadata_pk": metadata_pk(linked["metadata"][0]),
                                       "position": "first"})  # bad-position

    shuffle = random.Random(20261209)
    os.makedirs(args.out, exist_ok=True)
    for name, header in FILES.items():
        columns = list(header)
        shuffle.shuffle(columns)
        with open(os.path.join(args.out, name), "w", encoding="utf-8", newline="") as f:
            writer = csv.writer(f, quoting=csv.QUOTE_MINIMAL, lineterminator="\n")
            writer.writerow(columns)
            for row in rows[name]:
                writer.writerow(["" if row.get(c) is None else str(row.get(c)) for c in columns])

    archive = os.path.join(os.path.dirname(os.path.normpath(args.out)), ARCHIVE)
    with open(archive, "w", encoding="utf-8", newline="") as f:
        f.write(ARCHIVE_TEXT)
    md5 = hashlib.md5(ARCHIVE_TEXT.encode("utf-8")).hexdigest()
    with open(os.path.join(args.out, "source.txt"), "w", encoding="utf-8", newline="") as f:
        f.write("dump=graph.db-fixture.dump\nmd5=%s\nsnapshot=2026-06-26\nneo4j=5.26.30\n" % md5)
        f.write("check_errors=0\ncheck_relationship_records=0\n")
        for name in FILES:
            key = "unreadable" if name == "unreadable.csv" else "rows." + name
            f.write("%s=%d\n" % (key, len(rows[name])))

    eol_resources = {"resources": [
        {"id": r["resourceId"], "name": r["title"],
         "partner": {"name": r["partner"], "homepage_url": r["partnerHome"] or "not a link"}}
        for r in resources] + [{"name": "An entry without an id"}]}  # resource-entry-without-id
    with open(os.path.join(args.out, "resources.json"), "w", encoding="utf-8") as f:
        json.dump(eol_resources, f, ensure_ascii=False, indent=2)
        f.write("\n")
    with open(os.path.join(args.out, "licences.tsv"), "w", encoding="utf-8", newline="") as f:
        f.write("note\tlicence\tresource_id\tzenodo_record\torigin\n")
        for r in resources:
            if r["licenceOrigin"] != "NONE":
                f.write("from the sample\t%s\t%d\t%s\t%s\n" % (r["licence"], r["resourceId"], r["zenodoRecord"] or "",
                                                              r["licenceOrigin"]))


if __name__ == "__main__":
    main()
