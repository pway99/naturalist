# Clues Domain

Questions an organism's interaction records can answer, for the pages where the catalogue's own links leave nothing to
find. A clue names no answer until it is asked for; the answer names its source. The words, the kinds and the rules are
Pat's: [`docs/plans/2026-12-30-naturalist-app-step-4-clues-plan.md`](../../docs/plans/2026-12-30-naturalist-app-step-4-clues-plan.md).

There is no repository and no console: nothing is stored, and the naturalist app is the only reader. Clues call no
language model.

## Modules

- `clues-api`: `ClueQuery`, asked by the catalog kernel's `GraphFocus`, and what it answers (`Clues`, `Clue`,
  `ClueAnswer`, `ClueCredit`, `ClueKind`).
- `clues-core`: `ClueQueryImpl`, the reads and the time limit; `ClueSelection`, which three (over plain values, no reads);
  `ClueWords`, the approved words and nothing else; `ClueCredits`, whose record it is.
- `clues-test-context`: `CluesTestContext`, the real query over the organism domains' test catalogue and EOL's sample
  records, for other modules' tests.
- `clues-rest-api`: `GET /api/v1/clues?focus=<domain>/<slug>`, public, for the naturalist app (`CluesRestController`).
  `CluesView` is `Clues` with each answer's entry as the graph's `id` and its `url` (the catalog kernel's `AppLinks`), and
  the kind as a slug.

## The route

- A focus that is missing, malformed or too long is a `404` problem, built here as `insects-rest-api` builds its own. A
  well-formed focus that names nothing is a `200` with no clues, `complete`; a lookup that failed is a `200`, not `complete`.
- Every answer is `no-cache`: the same for every visitor, and asked for again on every visit, so a failure is not kept.
- `CluesWiringTest` (management-console) reads it with the app's real links.

## Which three, in order

1. One read of who EOL records with the organism, both sides (`EolTraitQuery.TraitQuery.partners`), for four kinds of
   record: preys on, eats, visits flowers of, has host.
2. Candidates per `ClueKind`. "Preys on" and "eats" are added up for `EATEN_BY` and `EATS`; "eats" and "has host" for
   `YOUNG_ON` and `YOUNG_OF`. An insect is asked `EATEN_BY`, `FLOWERS`, `YOUNG_ON`, `EATS`; another animal the same
   without `YOUNG_ON`; a plant `VISITORS`, `YOUNG_OF`.
3. Dropped: the organism itself, people, and for `EATEN_BY` and `EATS` a partner recorded at least as often the other way
   round.
4. Dropped: a partner the web already links to the organism (`RelationshipGraph.linksTouching`). It is no mystery.
5. Order: catalogued first, then most records, then lowest page id. The young kinds count every "eats" and "has host"
   record here, though the number shown counts only the larval sources'.
6. The first 12 of each kind are kept, and EOL's lineages are read once for the uncatalogued among them. No name, no clue.
   Eaters, visitors and food must be animals; flowers and hosts must not be.
7. One of each kind in `ClueKind` order, then a second of each, up to three.

No clock and no chance: the same three until the data changes.

## Rules to keep

- **Never claim more than the record.** "Has been recorded", never "eats".
- **"Its young" only from the three larval sources** (`ClueSelection.LARVAL_SOURCES`, known by their first words). No
  interaction record gives a life stage, but those three collect nothing except what larvae feed on. When a TraitBank
  release is loaded, check that each still matches exactly one source.
- **An uncatalogued answer is an invitation**, never hidden: no `ref`, an `invitation`, and EOL's name for it.
- **`focusable`** says whether Explore can centre on the answer: a species of a domain with a `naturalKind()` (insects and
  plants). Arachnids, vertebrates, higher ranks and the uncatalogued cannot be centred on.
- **The credit names two parties**: the original, and the collector who passed it to EOL. Global Biotic Interactions (EOL
  resource 396) is named as it asks to be cited, with its paper; any other dataset by its title, without a link.
- **Source text is untrusted.** Only plain text leaves `ClueCredits`, and a link only to a valid `http(s)` address or a DOI:
  the first a reference shows, else the first an anchor's `href` holds (6.5% of the 2026 references have it there alone).
- **Three lookups at once.** The strategy `clues.lookup` is `breaker(timeout(bulkhead(lookup)))`. A timeout answers the
  reader and does not stop the work, which still holds a pooled connection; so the permit is taken inside it, and an
  abandoned lookup keeps its permit until its work ends. Otherwise slow lookups could hold every connection and starve the
  graph. An abandoned lookup also starts no further step. Never move the bulkhead outside the timeout.
- **`complete: false` carries no clues.** The whole lookup runs in the strategy `clues.lookup` (a breaker, one second,
  and three permits with a 250 ms wait); a failure, a full bulkhead included, is noticed and answered so. An entry that
  is no organism with an EOL page has none and is complete. Links a domain could not give fail the lookup too: a clue
  might otherwise tell what the web already shows.
- **A fixed number of reads.** `ClueQueryImpl.linkedWith` carries the one `@SuppressRepeatedSelect`: the graph and
  `OrganismPages.onPages` each read the same organism core's species by name, for different names.
