# EOL fixtures

Captured from the live EOL classic API on 2026-12-07, no token, for the `MockWebServer` suite
of the real `EolClient`; the `zenodo-*` rows from Zenodo's public records API on 2026-12-08, for
`ZenodoRecordReaderTest` and `ZenodoHierarchyPublicationsTest`. Findings: `docs/plans/2026-08-23-eol-client-design.md`, section
"EOL API — verified 2026-12-07".

| File | Request |
|---|---|
| `search-apis-mellifera.json` | `GET /api/search/1.0.json?q=Apis%20mellifera` — verbatim |
| `search-apis.json` | `GET /api/search/1.0.json?q=Apis&exact=true` — verbatim; the genus is 4th, not 1st |
| `search-apidae.json` | `GET /api/search/1.0.json?q=Apidae&exact=true` — verbatim; several pages titled `Apidae` |
| `search-no-results.json` | `GET /api/search/1.0.json?q=zzqxnotataxonqq` — verbatim |
| `pages-1045608-apis-mellifera.json` | species page, English texts present |
| `pages-104135-apis-genus.json` | genus page, **no** English text in any of its 110 texts |
| `pages-677-apidae.json` | family page, English texts present |
| `pages-648-hymenoptera.json` | order page, one English text |
| `pages-unknown-id.html` | `GET /api/pages/1.0/999999999999.json` — HTTP **500**, HTML body |
| `zenodo-versions-latest-18341714.json` | Zenodo, 2026-12-08: `GET https://zenodo.org/api/records/18341714/versions/latest` — verbatim body after its **301** to `/api/records/18341714` (`curl -s -L`); DH 3.2, `eolDH32a.zip` |
| `zenodo-record-17297786-variant.json` | Zenodo, 2026-12-08: `GET https://zenodo.org/api/records/17297786` — verbatim; title `… version 3.1 with higher classification` |
| `zenodo-record-13239663-test.json` | Zenodo, 2026-12-08: `GET https://zenodo.org/api/records/13239663` — verbatim; the 2.2.3 test upload, a title with no version |

The pages requests were
`GET /api/pages/1.0/<id>.json?details=true&texts_per_page=75&images_per_page=0&videos_per_page=0&sounds_per_page=0&maps_per_page=0&taxonomy=false`.
Live responses run 0.7–2 MB, so each pages fixture is **trimmed**: `dataObjects` keeps every
English (`"language": "en"`) object plus the first two of any other language, in their original
order. Every kept object, and everything outside `dataObjects`, is verbatim.
