# PL-22 query-tagged search-miss counter (M9b): design memo

**Status:** decided 2026-11-29 (see Decisions). Built 2026-11-29: `SearchMisses` in
`kernels/catalog`; PL-22 resolved.
**Source:** `docs/notes/parking-lot.md` PL-22; `docs/plans/catalog-kernel.md` M9b.

## Problem

The catalog search is meant to be a growth signal: the queries that most often find nothing
point at the organisms most worth adding. Today both adapters count a miss without the query:

```java
// InMemoryCatalog.search, RdbmsCatalog.search
observer.state("search", s -> s.isFalse(bestKindByTarget.isEmpty(), "resolved")).observe(Level.INFO);
```

So we know *how often* a search misses, but not *what was asked*. `UnresolvedSearchObservation(query)`
in `kernels/catalog` was built to carry the query, but nothing fires it and nothing subscribes
to it. The one caller is `SearchController` (`apps/management-console`), and it is open to
anonymous visitors.

M9b as planned: `MicrometerSearchMissObserver`, a `naturalist.catalog.search_miss_total`
counter tagged by `query`, a 256-entry LRU folding into `__overflow__`, and an INFO log line per
miss.

## Constraints

- **M6:** no log line. That drops half of M9b as written.
- **M7:** only `Metric` touches Micrometer.
- **Cardinality.** A tag value is the visitor's free text. Unbounded text in a Prometheus label
  is a memory and storage risk, and on a public site it is an injection surface (very long values
  or odd bytes).
- **Privacy.** A visitor can type anything, including a person's name or an email address. The
  public-release rules forbid personal data in the repo, and the same care applies to what we
  scrape.
- **Simplicity** (Pat's standing pushback): one layer, no subscriber framework for one caller.

## Options

### A. Close PL-22 and keep the untagged count

Delete the unfired `UnresolvedSearchObservation` and keep `search.resolved` at `INFO`. **For:**
no code and no privacy question. **Against:** the growth signal ("which organisms?") never
exists, and the count says only that misses happen.

### B. A capped, shape-filtered query counter in the catalog kernel (recommended)

A tiny `SearchMisses` final class in `kernels/catalog`. Both catalogs call
`SearchMisses.count(normalized)` beside their existing `resolved` check. It:

- increments `naturalist.catalog.search_miss`, tagged `query`, through `Metric`. That is its own
  meter, not `naturalist.invariant.check`, because a miss is product signal, not an invariant to
  alert on;
- tags the query only when it has the shape of a name: lowercase letters, spaces and hyphens, at
  most 40 characters. Anything else, such as digits, `@` or URLs, is tagged `__unshaped__`. This
  keeps emails and phone numbers out and bounds the label length;
- admits at most **256 distinct** values per process. Later ones are tagged `__overflow__`. This
  is a plain admitted-set, not an LRU: an LRU would have to remove meters that have already been
  scraped, which Micrometer handles badly. The set clears on restart, and every deploy restarts;
- replaces the unfired record, which is deleted (no subscriber, no event).

Reading it is a Prometheus `topk(20, increase(naturalist_catalog_search_miss_total[30d]))`. There
is no new page and no storage. About 40 lines plus a test of the cap (300 distinct queries, with
the surplus under `__overflow__`) and of the shape filter.

### C. A stored miss tally

A table of normalized query and count, shown on an admin page. **For:** it survives restarts and
needs no Prometheus. **Against:** this is the RDBMS-shaped design you usually push back on: a
table, a repository, a mock and a page, for a signal read a few times a month. The visitor text
is also stored durably.

## Recommendation

**Option B.** It keeps the growth signal on the pipeline you already scrape, it is one class with
no new layer, and the shape filter plus the cap answer both the cardinality and the privacy
concern well enough for a hobby-scale public site. The untagged `search.resolved` count stays, as
the overall miss rate on the invariant meter.

## Open questions for Pat

1. Is free visitor text acceptable in a scraped label at all, even shape-filtered? If not, A is
   the answer and PL-22 closes.
2. Is the shape filter right, or too strict? It drops queries with digits, so "4-spotted" falls
   into `__unshaped__`.
3. Is **256 per process** enough, given that a deploy resets it?
4. Should the `search.resolved` `INFO` count stay alongside, or is it now redundant?

## Decisions (Pat, 2026-11-29)

- **Option B**, `SearchMisses` in `kernels/catalog`, its own meter `naturalist.catalog.search_miss`.
- **Shape filter:** lowercase letters, **digits**, spaces and hyphens, at most 40 characters, and
  **at most 3 digits** (so "4-spotted" and "7-spot" pass and a phone number does not); anything
  else is `__unshaped__`.
- 256 distinct values per process, then `__overflow__`. The untagged `search.resolved` count stays
  as the overall miss rate. `UnresolvedSearchObservation` is deleted. PL-22 closes when it ships.
