"""One-off extraction of the DH 3.2 seed slice.

Streams the raw taxon.tsv and writes, from one selection of rows:
  <out>/eol-taxa.json, eol-synonyms.json, eol-releases.json  (TestEntitySource files; repair rules applied)
  <out>/dh-fixture/taxon.tsv        (the same rows as raw DH lines, canonical names unrepaired, columns shuffled)
  <out>/dh-fixture/rejections.tsv   (one hand-written line per importer Rejection, same header)

Run: python3 -I extract_seed_slice.py --taxon-tsv <taxon.tsv> --out <dir>
"""
import argparse
import csv
import json
import os
import sys

csv.field_size_limit(10 ** 9)

LIFE = 'EOL-000000000001'
PAGES = ['1045608', '1', '396549', '2682739', '166', '1151806', '3016961']
# page ids the clades domain names (clades.json placements): lineages only, no siblings, no children
CLADE_PAGES = ['284', '413', '462', '539', '679', '744', '884', '4075', '4188', '4199', '4205', '4207', '4276',
               '4300', '4311', '4430', '733739', '733824', '2515513', '6349111', '8772139', '46807741', '46559499', '46947847',
               '47105706', '47127779']
# page ids of the organisms the trait sample's interaction records name or are about (extract_trait_seed.py,
# PARTNER_RECORDS): lineages only. The California pipevine's page, 596608, is in no EOL tree, so it is not here.
PARTNER_PAGES = ['130502', '468106', '596606', '703436', '790717', '1194666', '1213655', '51600284']
SPECIES_PAGES = ['1045608', '396549', '2682739', '1151806']
ALL_PAGES = PAGES + CLADE_PAGES + PARTNER_PAGES
LIFE_PAGE = '2913056'
APIS_PAGE = '1045608'
SIBLINGS = 4
HOMONYM_ID_PLANT = 'EOL-000000438417'   # Morus L. (plants)
HOMONYM_ID_ANIMAL = 'EOL-000000690046'  # Morus Vieillot (gannets)
PAGELESS_BLANK = ['EOL-000003410856', 'EOL-000003410863']  # Anthoceroites, Anthoceroites deccani
PAGELESS_NEW = ['EOL-000003317374']      # Corallomyxa multipara
NOTHOGENUS = 'EOL-000003414942'
CYSTOPTERIDACEAE = 'EOL-000000508545'
SYNONYM_KINGDOMS = ('Animalia', 'Plantae')
SPECIES_SYNONYMS = 5
# invented, test-only: DH 3.2 holds no genus synonym with the homonym's name; appended to eol-synonyms.json only
# (not to the DH fixture, which is raw DH rows), so a rerun reproduces the committed JSON
TEST_ONLY_SYNONYM = {
    'name': 'syn-100000000001',
    'acceptedTaxon': 'eol-000000438417',
    'scientificName': 'Morus Tourn. ex L.',
    'canonicalName': 'Morus',
    'authorship': 'Tourn. ex L.',
    'rank': 'genus',
    'provenance': {'datasetId': 'test-only', 'source': 'test:100000000001', 'furtherInformation': None},
}

# column order of the importer fixture (a fixed shuffle: the importer must read by header name)
FIXTURE_COLUMNS = ['scientificName', 'taxonID', 'eolID', 'taxonRank', 'parentNameUsageID', 'canonicalName',
                   'taxonomicStatus', 'higherClassification', 'acceptedNameUsageID', 'source', 'Landmark',
                   'scientificNameAuthorship', 'datasetID', 'furtherInformationURL']


def repair(row):
    sci, canon, auth = row['scientificName'], row['canonicalName'], row['scientificNameAuthorship']
    if sci.startswith('× ') and not canon.startswith('× '):
        return '× ' + canon
    if auth.startswith('(' + canon + ')') and sci.endswith(' ' + auth):
        return sci[:-len(' ' + auth)]
    return canon


def rows(path):
    with open(path, encoding='utf-8', newline='') as f:
        yield from csv.DictReader(f, delimiter='\t', quoting=csv.QUOTE_NONE)


def provenance(row):
    return {'datasetId': row['datasetID'], 'source': row['source'],
            'furtherInformation': row['furtherInformationURL'] or None}


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--taxon-tsv', required=True)
    ap.add_argument('--out', required=True)
    args = ap.parse_args()

    # pass 1: parent of every accepted taxon, page id -> taxon id
    parent = {}
    by_page = {}
    children = {}
    for r in rows(args.taxon_tsv):
        tid = r['taxonID']
        if tid.startswith('EOL-'):
            parent[tid] = r['parentNameUsageID']
            if r['eolID'] in ALL_PAGES + [LIFE_PAGE]:
                by_page[r['eolID']] = tid
            children.setdefault(r['parentNameUsageID'], []).append((tid, r['eolID']))
    missing = [p for p in ALL_PAGES if p not in by_page]
    if missing:
        sys.exit('pages not found: %s' % missing)

    def chain(tid):
        out = []
        while tid:
            out.append(tid)
            tid = parent.get(tid, '')
        return out

    selected = set()
    seeds = [by_page[p] for p in ALL_PAGES] + [HOMONYM_ID_PLANT, HOMONYM_ID_ANIMAL, NOTHOGENUS, CYSTOPTERIDACEAE] \
        + PAGELESS_BLANK + PAGELESS_NEW
    for s in seeds:
        selected.update(chain(s))
    assert LIFE in selected

    for p in SPECIES_PAGES:
        tid = by_page[p]
        sibs = [t for t, e in sorted(children[parent[tid]]) if t != tid and e not in ('', 'new')]
        selected.update(sibs[:SIBLINGS])
    araneae = by_page['166']
    selected.update([t for t, e in sorted(children[araneae]) if e not in ('', 'new')][:SIBLINGS])

    # pass 2: take the rows; pick the synonyms
    taxa, synonyms = [], []
    apis = by_page[APIS_PAGE]
    species_syns = []
    for r in rows(args.taxon_tsv):
        tid = r['taxonID']
        if tid in selected:
            taxa.append(r)
        elif tid.startswith('SYN-'):
            acc = r['acceptedNameUsageID']
            if acc in selected and r['canonicalName'] in SYNONYM_KINGDOMS and r['taxonRank'] == 'kingdom':
                synonyms.append(r)
            elif acc == apis and len(species_syns) < SPECIES_SYNONYMS:
                species_syns.append(r)
    synonyms.extend(species_syns)
    assert len(taxa) == len(selected), (len(taxa), len(selected))

    def depth(tid):
        return len(chain(tid))

    taxa.sort(key=lambda r: (depth(r['taxonID']), r['taxonID']))
    synonyms.sort(key=lambda r: r['taxonID'])

    def taxon_json(r):
        page = r['eolID']
        return {
            'name': r['taxonID'].lower(),
            'parent': r['parentNameUsageID'].lower() or None,
            'scientificName': r['scientificName'],
            'canonicalName': repair(r),
            'authorship': r['scientificNameAuthorship'] or None,
            'rank': r['taxonRank'] or None,
            'pageId': page if page not in ('', 'new') else None,
            'landmark': int(r['Landmark']) if r['Landmark'] else None,
            'provenance': provenance(r),
        }

    def synonym_json(r):
        return {
            'name': r['taxonID'].lower(),
            'acceptedTaxon': r['acceptedNameUsageID'].lower(),
            'scientificName': r['scientificName'],
            'canonicalName': repair(r),
            'authorship': r['scientificNameAuthorship'] or None,
            'rank': r['taxonRank'] or None,
            'provenance': provenance(r),
        }

    release = [{
        'name': 'dh-3-2', 'version': '3.2', 'zenodoRecord': '18341714',
        'archiveMd5': 'e53a374ec9bfd8377923c4bbc4e92ac8', 'importedAt': '2026-12-08T00:00:00Z',
        'taxonCount': 2551661, 'synonymCount': 2164778,
    }]

    os.makedirs(os.path.join(args.out, 'dh-fixture'), exist_ok=True)
    for fname, data in (('eol-taxa.json', [taxon_json(r) for r in taxa]),
                        ('eol-synonyms.json', [synonym_json(r) for r in synonyms] + [TEST_ONLY_SYNONYM]),
                        ('eol-releases.json', release)):
        with open(os.path.join(args.out, fname), 'w', encoding='utf-8') as f:
            json.dump(data, f, ensure_ascii=False, indent=2)
            f.write('\n')

    def tsv_line(d):
        return '\t'.join(d.get(c, '') for c in FIXTURE_COLUMNS) + '\n'

    header = '\t'.join(FIXTURE_COLUMNS) + '\n'
    with open(os.path.join(args.out, 'dh-fixture', 'taxon.tsv'), 'w', encoding='utf-8', newline='') as f:
        f.write(header)
        for r in taxa + synonyms:
            f.write(tsv_line(r))

    base = {'datasetID': 'patch3.2', 'source': 'hand:1', 'furtherInformationURL': 'https://example.org/x'}

    def rej(**kw):
        d = dict(base)
        d.update(kw)
        return tsv_line(d)

    parent_ok = 'EOL-000000541397'  # Metazoa, present in the fixture
    with open(os.path.join(args.out, 'dh-fixture', 'rejections.tsv'), 'w', encoding='utf-8', newline='') as f:
        f.write(header)
        # BAD_TAXON_ID
        f.write(rej(taxonID='EOL-12345', parentNameUsageID=parent_ok, scientificName='Badidus idus',
                    canonicalName='Badidus idus', taxonRank='species', taxonomicStatus='accepted', eolID='7000001'))
        # UNKNOWN_STATUS
        f.write(rej(taxonID='EOL-000009000002', parentNameUsageID=parent_ok, scientificName='Statusus unknownus',
                    canonicalName='Statusus unknownus', taxonRank='species', taxonomicStatus='doubtful', eolID='7000002'))
        # ACCEPTED_WITHOUT_PARENT
        f.write(rej(taxonID='EOL-000009000003', scientificName='Orphanus solus', canonicalName='Orphanus solus',
                    taxonRank='species', taxonomicStatus='accepted', eolID='7000003'))
        # SYNONYM_WITHOUT_ACCEPTED
        f.write(rej(taxonID='SYN-000009000004', scientificName='Loosus synonymus', canonicalName='Loosus synonymus',
                    taxonRank='species', taxonomicStatus='not accepted'))
        # SYNONYM_WITH_PARENT
        f.write(rej(taxonID='SYN-000009000005', acceptedNameUsageID=parent_ok, parentNameUsageID=parent_ok,
                    scientificName='Parentus synonymus', canonicalName='Parentus synonymus', taxonRank='species',
                    taxonomicStatus='not accepted'))
        # BAD_PAGE_ID
        f.write(rej(taxonID='EOL-000009000006', parentNameUsageID=parent_ok, scientificName='Pagelessus bad',
                    canonicalName='Pagelessus bad', taxonRank='species', taxonomicStatus='accepted', eolID='12ab'))
        # BAD_LANDMARK
        f.write(rej(taxonID='EOL-000009000007', parentNameUsageID=parent_ok, scientificName='Landmarkus bad',
                    canonicalName='Landmarkus bad', taxonRank='species', taxonomicStatus='accepted', eolID='7000007',
                    Landmark='9'))
        # BLANK_NAME
        f.write(rej(taxonID='EOL-000009000008', parentNameUsageID=parent_ok, scientificName='',
                    canonicalName='', taxonRank='species', taxonomicStatus='accepted', eolID='7000008'))

    print('taxa=%d synonyms=%d' % (len(taxa), len(synonyms)))
    for r in taxa:
        c = repair(r)
        if c != r['canonicalName']:
            print('repaired: %s  %r -> %r' % (r['taxonID'], r['canonicalName'], c))
    for r in synonyms:
        c = repair(r)
        if c != r['canonicalName']:
            print('repaired syn: %s  %r -> %r' % (r['taxonID'], r['canonicalName'], c))


if __name__ == '__main__':
    main()
