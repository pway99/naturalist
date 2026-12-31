# Step 4, Clues: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** approved by Pat on 2026-12-30: all five choices as recommended, with one change to the words (an answer that is not catalogued), and one agent per task with a review after each. PR A (tasks 1 and 2) is merged; PR B (tasks 3 to 5) is built.

**Goal:** Every organism the app can show offers up to three things to look for, each with a hidden answer and its source.

**Architecture:** The EOL module gains one read: who is recorded with an organism, in either direction. A small new domain, `clues`, turns those
records into at most three clues: it chooses them, words them at four levels and credits them. The app asks for them on a route of their own, so the
web never waits for a clue.

**Tech stack:** Java records, PostgreSQL and MyBatis, the catalog kernel, SvelteKit 3, Svelte 5 runes, TypeScript strict, Vitest.

**Spec:** [2026-12-30-naturalist-app-explore-design.md](2026-12-30-naturalist-app-explore-design.md), "Clues" and step 4.

"(call)" marks a choice made in writing this plan, open to correction. Every number and example comes from Pat's own database, read on 2026-12-30.

## Choices for Pat

All five are settled as recommended. The words in choice 2 are the approved words: use them exactly.

### 1. Which facts become clues first

**Recommended: the first four rows.** They are the ones the records support. The design's fourth idea, habitat, is left for later.

| Kind of fact | Asked on | Recommend | Why |
|---|---|---|---|
| Who has been recorded eating it | insects | yes | The only thing the honey bee's own page cannot tell anyone today |
| Which flowers it has been recorded at, and on a plant, who has been recorded at its flowers | insects, plants | yes | The richest records: honey bee on white clover, 272 times |
| Which plants its young are recorded on, and on a plant, whose young | insects, plants | yes, from three sources only | See below |
| What it has been recorded eating, animals only | insects | yes | The California mantis has nothing else |
| Habitat | all | not yet | 55 of the 70 species say "terrestrial", 32 say "temperate". It leads nowhere, and would add a clue to one spider the app cannot show |

**"Its young" needs care.** None of the 2.9 million interaction records gives a life stage. But three of the sources collect nothing except what larvae
feed on: Ferrer-Paris and others (2014), the Natural History Museum's HOSTS database, and Saito and others (2016). Only their records may say "its
young". The rest never do.

**What Pat would see**, by the rules in task 4. A star means catalogued:

| Organism | First clue | Second clue | Third clue |
|---|---|---|---|
| Pipevine Swallowtail | eaten by *Argiope aurantia* \*, once | at the flowers of sweet pea \*, once | young on *Aristolochia erecta*, in 2 of the larval sources |
| Western honey bee | eaten by the bold jumping spider \*, 12 times | at white clover \*, 272 times | eaten by the western fence lizard \*, 6 times |
| California mantis | ate a woodland skipper, once | | |
| Western subterranean termite | eaten by the acorn woodpecker \*, once | eaten by the California scrub-jay \*, once | eaten by the northern mockingbird \*, once |
| Radish | visited by the honey bee \*, 59 times | young of the painted lady \* | visited by Anna's hummingbird \*, once |
| Parsley | visited by the honey bee \*, twice | young of the black swallowtail | visited by the gatekeeper butterfly, once |

Of the 40 insect and plant species, 33 get three clues, 3 get one, and 4 get none: field cockroach (*Blattella vaga*), *Drosophila funebris*, consperse
stink bug and rose geranium. No genus, family or order has any of these records, so those pages show none.

**The records are not perfect, and the rules cannot catch everything.** Left out already: an animal recorded eating itself, pairs recorded the
other way round as often, people, plants that "eat" animals, diseases. Still let through: a sweat bee "eating" a beewolf 10 times (it is the
beewolf that hunts bees), and partners from other continents. "Has been recorded", the count and the source are what keep a clue honest.

### 2. The words

Edit any cell. `[hint]` is filled from the second table. The answer's name stands above its sentence as a link, so the sentence does not repeat it.

| # | Clue, asked on | | Wonder | Relationships | How it works | Science |
|---|---|---|---|---|---|---|
| 1 | eaten by, an insect | prompt | [hint] was found eating one. What was it? | [hint] has been recorded eating one. What was it? | [hint] has been recorded feeding on it. What was it? | [hint] is on record as a consumer of this species. Which? |
| | | answer | It was found eating one. | It has been recorded eating one. | It has been recorded feeding on this species. | Recorded as a consumer of this species. |
| 2 | flowers, an insect | prompt | It was found on a flower. Which one? | It has been recorded at a flower. Which one? | It has been recorded visiting a plant's flowers. Which plant? | A floral visit is on record. To which plant? |
| | | answer | It was found on this flower. | It has been recorded at these flowers. | It has been recorded visiting these flowers. | Floral visits to this plant are on record. |
| 3 | young on, an insect | prompt | Its babies were found on a plant. Which one? | Its young have been recorded on a plant. Which one? | Its larvae have been recorded on a plant. Which one? | A larval host plant is on record. Which? |
| | | answer | Its babies were found on this plant. | Its young have been recorded on this plant. | Its larvae have been recorded on this plant. | Recorded as a larval host plant. |
| 4 | visitors, a plant | prompt | [hint] was found on its flowers. What was it? | [hint] has been recorded at its flowers. What was it? | [hint] has been recorded visiting its flowers. What was it? | [hint] is on record as a floral visitor. Which? |
| | | answer | It was found on the flowers. | It has been recorded at the flowers. | It has been recorded visiting the flowers. | Recorded as a floral visitor. |
| 5 | whose young, a plant | prompt | Babies were found on it. Whose were they? | The young of [hint] have been recorded on it. Whose? | The larvae of [hint] have been recorded on it. Whose? | It is on record as the larval host of [hint]. Which? |
| | | answer | Its babies were found on this plant. | Its young have been recorded on this plant. | Its larvae have been recorded on this plant. | Recorded with this plant as its larval host. |
| 6 | eats, an insect | prompt | It was found eating [hint]. What was it? | It has been recorded eating [hint]. What was it? | It has been recorded feeding on [hint]. What was it? | [hint] is on record in its diet. Which? |
| | | answer | It was found eating this. | It has been recorded eating this. | It has been recorded feeding on this. | Recorded in its diet. |

The hint says only what the catalogue knows, so it follows the answer's group. Plants need none: clues 2 and 3 already say "flower" and "plant".

| The answer is | Wonder | Relationships | How it works | Science |
|---|---|---|---|---|
| an insect | something with six legs | something with six legs | an insect | an insect (Insecta) |
| an arachnid | something with eight legs | something with eight legs | an arachnid | an arachnid (Arachnida) |
| a bird | something with feathers | something with feathers | a bird | a bird (Aves) |
| a reptile | something with scales | something with scales | a reptile | a reptile (Reptilia) |
| not catalogued | something | something | something | an organism |

| When | Wonder | Relationships | How it works | Science |
|---|---|---|---|---|
| The answer is not catalogued | This one is not in our book yet. Do any live near you? | Not catalogued yet. Does it live near you? | Not catalogued yet. A sighting would be the first here. | Not catalogued yet. A sighting would be its first record here. |

Wonder and Relationships ask whether it lives nearby, not "Can you find one?" (Pat): the records come from all over the world, and a child should not be sent looking for something
that does not live near them.

Fixed at every level (call): the heading "Clues"; the button "Show me"; "Recorded once" and "Recorded 12 times"; "Source:"; and, when the lookup fails, "The clues could not
be loaded just now." with a "Try again" button. An organism with no clues shows no Clues section: step 3's "not explored yet" invitation already
covers one that also has no links.

### 3. May the interaction records be shown?

**Recommended: yes, each with its credit.** What the sources publish:

| Whose | Terms, and where they are stated |
|---|---|
| The TraitBank release we loaded | CC BY 4.0, Zenodo record 22927080 |
| Global Biotic Interactions' compiled data | [CC0](https://zenodo.org/records/7348355). Its [data](https://www.globalbioticinteractions.org/data) and [about](https://www.globalbioticinteractions.org/about) pages ask users to credit the original contributors, and to cite [Poelen, Simons and Mungall 2014](https://doi.org/10.1016/j.ecoinf.2014.08.005) |
| iNaturalist observations, 56 of the 102 clues | Each observer chooses. The default is [CC BY-NC](https://help.inaturalist.org/en/support/solutions/articles/151000173511) |
| HOSTS | CC0, on the museum's data portal |
| Ferrer-Paris 2014, Saito 2016 | **Not established.** Ferrer-Paris's repository did not return a licence; Saito's was not looked up |
| The other 11 or so datasets, 20 clues | **Not looked up one by one.** Each is credited by its full citation |

So "unknown" in our data means EOL did not pass the terms on, not that there are none. We show the fact and credit it; we copy no photo or text.
The default iNaturalist licence is non-commercial, so this should be looked at again if the app ever charges. iNaturalist's own terms page refused
to be read automatically, and this is a reading of published terms, not legal advice.

**Every shown answer carries:**

> Source: iNaturalist observation 123310333. Collected by Global Biotic Interactions (Poelen et al., 2014). EOL record.

The first part links to the observation, or gives the dataset's full citation; the second links to the paper; the third links to EOL's page for the record. No clue
states a licence, because the original's is not known record by record.

### 4. Task 6 of the discovery graph

[Task 6](2026-12-17-discovery-graph-plan.md) would draw TraitBank links on the web itself. **Recommended: leave it for later, and redesign it then.**
Clues share its groundwork (the new index, the read, matching pages to entries), so building this makes it cheaper. It does not fit as written any more: since step 3 every
kind of link needs a question at four levels from both ends, and TraitBank has 24 kinds of association. Clues already give the mantis its skipper, which was the reason for it.

**The 20 older observability findings**, looked for again on 2026-12-30:

| | Count | What |
|---|---|---|
| Still found | 5 | The EOL page backfill gives an error page when no EOL release is loaded; it reads one answer unchecked (uncertain: it cannot fail today); three page lookups use two observers where the rule wants one |
| Not reported, but still in the code | 4 | One check is named for the opposite of what it asserts |
| No longer findings | 11 | Settled since, or no longer asked for by the standards |

Pat's earlier ruling was to fix them with Task 6. **Recommended: fix the 9 now, as task 2 of this plan,** since Task 6 moves away and they are small.
The vertebrates' copies of two of them are fixed alongside.

### 5. Where an answer leads

**Recommended, as the design says.** An insect or plant opens in Explore. A catalogued spider, bird or reptile opens its console page, marked as such: the app has no page
for those yet. An uncatalogued organism has no page, so its answer is the invitation and the source.

## Global constraints

- The server decides and the client draws (ADR-030 D3): which clues, their order, words, credit, and where an answer leads.
- The words match the record: "has been recorded", never "eats". "Young" only for a record from the three larval sources.
- At most three clues; the same ones on every visit until the data changes. No clock and no chance in the choice.
- An uncatalogued organism is an invitation, never hidden. A record whose organism has no name makes no clue.
- Clues call no language model. No sign-in and no confirmation: one tap shows the answer.
- No new npm package. Runes only. `fetch` only in `src/lib/api/`. Colours are tokens in `src/lib/app.css`.
- Private place names never appear in public text, tests, fixtures or messages. Never name a credential.
- **Commit, push, open a PR or merge only on Pat's word. Nothing runs against Pat's database without it.**
- Every Maven install here uses `-Dmaven.repo.local=<worktree>/temp/m2`.
- **Java gate**, per PR: `mvn install -DskipTests`, `mvn verify -pl <changed> -amd` (the whole reactor for PR B, which changes a kernel), `mvn rewrite:run`, the
  credential and version greps, then the `observability-reviewer`.
- **Client gate**, per task, in `apps/naturalist-app`: `npm run check && npm run lint && npm test && npm run build`.
- Out of scope: gap clues for places (step 5), habitat, clues for genera and above, TraitBank links on the web, licences for GloBI in the importer.

## Where each rule lives

| Rule | Where |
|---|---|
| Who is recorded with a page, in which direction, how often | eol-api, eol-core |
| Which catalogue entry stands on an EOL page, and its group | catalog kernel port `OrganismPages`, implemented by each organism's core |
| Which facts make clues, which three, their words, their credit | clues-api, clues-core |
| Where an entry's page is: the app's, else the console's | catalog kernel `AppLinks`, taken out of `AppGraphQuery` so that both routes use one copy |

Nothing moves out of the console: it has no clue rules today.

## Review focus

- **The database is slow, or the index is missing:** the page is whole, the clues say they could not be loaded, and the answer is not kept. Tasks 5 and 7.
- **The visitor moves on while clues load:** the old organism's clues never appear under the new one, and no shown answer stays open. Task 7.
- **The records contradict themselves:** the reverse recorded as often, an organism eating itself, a page with no name. No clue. Task 4.
- **An answer the web already gives:** the pipevine is not offered as the swallowtail's mystery. Task 4.
- **Source text is untrusted:** GloBI's references hold raw HTML and odd addresses. Text only, and links only to valid web addresses. Task 4.

## Pull requests

Three, in this order (call). Each ships alone.

| PR | Tasks | Why apart |
|---|---|---|
| A. The records can be asked | 1, 2 | Schema, data files and one read. Holds the only step that touches an existing database |
| B. The server gives clues | 3, 4, 5 | A new domain and a public route. The client gains only types and fixtures |
| C. Clues on the screen | 6, 7 | Client only, then the check of "done" |

## What the measurements say

| | |
|---|---|
| Trait records | 19,554,856, of which 2.9 million name another organism |
| The index | 24 MB, only over rows that name another organism. Built in 1.2 s, or 3.9 s without blocking writes, on a copy just loaded. Allow longer on a cold disk |
| Who is recorded eating the bee | 631 ms without the index, 24 ms with it |
| The heaviest read into a page, not a catalogued one | 169 ms the first time |
| Everything recorded from one page, by task 1's query | swallowtail 1 ms, bee 15 ms, great horned owl 28 ms |

- A covering index would make the slowest read 1 ms, but takes 112 MB. Not worth it at these sizes (call).
- **Without the index** the read cannot finish inside the graph's 200 ms limit. Clues get a limit of their own, one second (call).
- **A freshly seeded database** holds 38 sample trait records and no interactions, so it would show no clue anywhere. Task 1 adds real sample records for the swallowtail and honey bee.
  The rest, the mantis included, needs the TraitBank import.
- **The repository is public, so its samples hold only CC0 and CC BY records** ([traits design](2026-12-09-eol-traits-design.md), "Test data"). Each iNaturalist observation below was checked
  one by one on 2026-12-30. The mantis's only record and the swallowtail's sweet pea are non-commercial, so neither is committed. (Corrected when PR A began.)
- 14 entries in the catalogue files have no EOL page, so a fresh database can match no clue to them. Pat's running database has all 14; task 2 copies them to the files.

---

## PR A: the records can be asked

### Task 1: Who is recorded with an organism

**Files**
- Create in eol-api `traits/`: `EolPartner.java`, `EolPartnerSearch.java`, `PartnerCollection` in the existing collections class. Modify `EolTraitQuery.java`, `EolTraitRepository.java`.
- Modify `EolTraitRecordQueryImpl.java` (eol-core), `EolTraitRepositoryMock.java`, `EolTraitMapper.java`, `EolTraitEntityRepositoryRdbms.java`.
- Modify `eol-repository-rdbms/src/main/resources/schema/eol-traits.sql`.
- Create `deploy/migrations/<date>-eol-trait-object-index.sql`; a section in `docs/runbooks/local-stack.md`.
- Modify the sample in `eol-repository-test/src/main/resources/eol/`, with `extract_trait_seed.py`; rebuild `traits-fixture` with `build_trait_fixture.py`.
- Test: `EolTraitRepositoryTest` (contract, run by mock and Postgres), `EolTraitQueryImplTest`, `AddEolTraitsMigrationIT`, a new `EolTraitObjectIndexMigrationIT`.

**Interfaces, produced**

```java
/** @param sources the first words of the source texts to count apart */
public record EolPartnerSearch(EolPageId page, Set<EolTermUri> predicates, Set<String> sources) implements Criteria

/** The records of one predicate between the searched page and {@code partner}.
 *  @param side whether the searched page is the organism the records are about (SUBJECT) or the one they name (OBJECT)
 *  @param first the first of them by trait name; firstFromSources likewise, null when fromSources is 0 */
public record EolPartner(Side side, EolPageId partner, EolTermUri predicate, Integer records, EolTraitName first,
                         Integer fromSources, @Nullable EolTraitName firstFromSources) implements ReadModel

// EolTraitQuery.TraitQuery, and the same on TraitRepository
/** Both sides in one read: SUBJECT before OBJECT, then by predicate, then most records, then partner page; at most
 *  PARTNERS_PER_PREDICATE (2,500) of each side and predicate. In the real import the honey bee has 2,041 flower partners
 *  and 1,118 "eats" partners, and the widest plant 645. */
PartnerCollection partners(EolPartnerSearch search);
```

```sql
CREATE INDEX trait_object_page ON trait (object_page_id, predicate_id) WHERE object_page_id IS NOT NULL;
```

- [ ] **Step 1: Failing contract tests** in `EolTraitRepositoryTest`:

| Test | Asserts |
|---|---|
| `partners_ofSubject_countsPerPredicateAndPartner` | swallowtail, "visit flowers of", all as SUBJECT: radish, 2 records, first `r20-pk129204658`; sunflower, 1 record |
| `partners_ofObject_findsWhoNamesThePage` | the bee, "preys on" and "eat": *Phidippus audax* is there as OBJECT |
| `partners_aRecordOfThePageAboutItself_countsOnceOnEachSide` | the bee that preys on itself: once as SUBJECT, once as OBJECT |
| `partners_whatThePageDoesComesBeforeWhatIsDoneToIt` | the swallowtail, all four predicates: every SUBJECT partner before the spider that preys on it |
| `partners_pastTheMost_keepsTheFirstOfEachSideAndPredicate` (mock and Postgres, each its own) | 2,501 partners on each side: the first 2,500 of each |
| `partners_countsNamedSourcesApart` | swallowtail, "have host": *Aristolochia erecta* counts 1 from the HOSTS source; its "eat" record of the pipevine counts 0, with no `firstFromSources` |
| `partners_ordersByRecordsThenPage` | equal counts come by page id |
| `partners_leavesOutRecordsWithNoPage` | a literal-valued record of the same predicate is absent |
| `partners_noneFound_isEmpty`, `partners_refusesNullAndInvalid` | empty; `observer().arguments(...)` refusals counted |

- [ ] **Step 2:** Run `mvn -pl external-authorities/eol/eol-repository-test test`. Expected: does not compile, `partners` unknown.
- [ ] **Step 3: Sample records.** Add these ten, copied from TraitBank with their source, reference and terms, and no others:

| Record | Says | Terms |
|---|---|---|
| `r20-pk130045329` | *Argiope aurantia* preys on the swallowtail | CC BY |
| `r20-pk129204658`, `r20-pk129481448` | the swallowtail visits radish flowers | CC BY |
| `r20-pk128670744` | the swallowtail visits sunflowers (page 468106) | CC0 |
| `r20-pk131170444` | the swallowtail has host *Aristolochia erecta* (HOSTS) | CC0 |
| `r20-pk128703173` | the swallowtail and the California pipevine | CC0 |
| `r20-pk129986681` | *Phidippus audax* and the bee | CC0 |
| `r20-pk129961977` | *Sceloporus occidentalis* and the bee | CC0 |
| `r20-pk128657324` | the bee visits white clover | CC BY |
| `r20-pk129861801` | the bee preys on itself | CC0 |

  Add resource 396, its licence `unknown` as in the import, and the taxa of partners the sample tree lacks, with their lineage. Say in `extract_trait_seed.py` why these ten are in although resource 396
  otherwise stays out. Rebuild the importer fixture. Correct counts the existing tests pin.
- [ ] **Step 4: Mock and mapper.** One select per call, a `UNION ALL` of the two sides: group by side, partner and predicate, `count(*) FILTER` for the named sources, `row_number()` for the 2,500. The predicate is matched by URI.
- [ ] **Step 5: Index, migration, runbook.** The migration follows `2026-12-17-sighting-zone-index.sql`: refuse when `eol_traits.trait` is missing, `CREATE INDEX IF NOT EXISTS`, a notice. The importer
  needs no change: it runs every `CREATE INDEX` in the schema file after the rows. `AddEolTraitsMigrationIT` compares the old migration's indexes with the schema file, so it applies the new migration too.
  The runbook says: run it before starting the new version. Skipping it breaks nothing but the clues. After a `traits rollback` to an older release, run it again.
- [ ] **Step 6:** Java gate for the eol modules, `apps/eol-importer` and `apps/test-db-seeder`. The standing test database needs `apps/test-db-seeder` run again.
- [ ] **Step 7: Commit** (on Pat's word).

### Task 2: Missing pages, and the old findings

**Files**
- Modify `insect-species.json`, `insect-genera.json`, `plant-species.json`, `vertebrate-orders.json`.
- Modify `AdminEolPageBackfillController.java`, `EolPageBackfill.java`; the four `*EolPageQueryImpl.java`; `Insect-`, `Plant-`, `Arachnid-` and `VertebrateDescriptionCommandImpl.java`.
- Test: `EolPageBackfillTest`, a new `AdminEolPageBackfillControllerTest`, and a data test per domain.

| Entry | Page | Entry | Page | Entry | Page |
|---|---|---|---|---|---|
| bagrada (genus) | 55594724 | accipitriformes | 2942901 | galliformes | 7589 |
| bagrada-hilaris | 66877727 | anseriformes | 8024 | passeriformes | 1596 |
| vanessa-cardui | 156096 | apodiformes | 8020 | piciformes | 1592 |
| aristolochia-californica | 596608 | charadriiformes | 2917972 | strigiformes | 696 |
| festuca-arundinacea | 1115745 | columbiformes | 7976 | | |

- [ ] **Step 1: Failing tests.** `everyRankHasAnEolPage` in each of the four domains' data tests. `backfill_noReleaseImported_redirectsWithNotice`: a redirect to `/admin/catalog` with a flash message, not a 500.
  `backfill_invalidPlacement_isCountedUnplaced`.
- [ ] **Step 2:** Run them. Expected: FAIL, naming the 14 entries, and an `IllegalStateException` from the controller.
- [ ] **Step 3: Fix.** The files; the controller asks `releases().current()` first and observes at INFO; the backfill checks each placement at WARN; `ranksOnPages` uses one `MethodObserver`; the condition `pageHeldByAnotherRank` becomes `pageFree` at its five sites.
- [ ] **Step 4:** Java gate. The `observability-reviewer` reports none of the nine. **Step 5: Commit.**

If Pat prefers the findings elsewhere, this task keeps only the files and their data tests.

## PR B: the server gives clues

### Task 3: Which entry stands on an EOL page

**Files**
- Create in `kernels/catalog`: `OrganismPages.java`, `CataloguedOrganism.java`, `OrganismGroup.java`, `AppLinks.java`. Modify `AppGraphQuery.java` to use `AppLinks`.
- Create `InsectsOrganismPages`, `PlantsOrganismPages`, `ArachnidsOrganismPages`, `VertebratesOrganismPages` in each core's `catalog` package.
- Test: one per implementation, `AppLinksTest`; `AppGraphQuery`'s tests stay as they are and pass.

**Interfaces, produced**

```java
public enum OrganismGroup { INSECT, ARACHNID, BIRD, REPTILE, PLANT }

/** @param label the common name, or the scientific name when it has none */
public record CataloguedOrganism(EntityRef ref, EolPageId page, OrganismGroup group, String label, String scientificName) implements ValueObject

public interface OrganismPages {
    DomainId domain();
    /** The catalogued species named by slug, when it has an EOL page. */
    Optional<CataloguedOrganism> species(String slug);
    /** The catalogued organism, of any rank, on each page; a page with none is absent. A fixed number of reads. */
    Map<EolPageId, CataloguedOrganism> onPages(Set<EolPageId> pages);
}

/** Where the app sends a reader for an entry: its own page, else the console's, else null. */
public final class AppLinks {
    public AppLinks(EntityRefLinker console, List<AppRefLinker> app);
    public @Nullable String linkFor(EntityRef ref);
}
```

- [ ] **Step 1: Failing tests**, each domain: `onPages_answersCataloguedOnly`, `onPages_empty_readsNothing`, `species_unknownSlug_isEmpty`, `species_carriesLabelAndGroup`; for vertebrates
  `onPages_birdAndReptileApart` (*Aphelocoma californica* is BIRD, *Sceloporus occidentalis* is REPTILE, from `VertebrateGroup`).
- [ ] **Step 2:** Run. Expected: does not compile.
- [ ] **Step 3: Implement** over the existing `eolPages().ranksOnPages` and each domain's batched read by names. Each is a `@DomainService`, exempt from its own resilience as `InsectsRelations` is, because the caller holds the limit.
- [ ] **Step 4:** Tests pass, the N+1 gate included. **Step 5: Commit.**

### Task 4: The clue rules, words and credit

**Files**
- Create `domains/clues` with `clues-api`, `clues-core`, `clues-test-context`, and its `CLAUDE.md`. No repository and no console. Register in `domains/pom.xml` and the root `dependencyManagement`.
- `clues-api`: `ClueQuery`, `Clues`, `Clue`, `ClueAnswer`, `ClueCredit`, `ClueKind`. It depends on framework, identifiers, field-notes and catalog.
- `clues-core`: `ClueQueryImpl`, `ClueSelection` (which three), `ClueWords` (both tables of choice 2, and nothing else), `ClueCredits`. It adds eol-api.
- Modify the root `CLAUDE.md`: the module layout and DAG lines.
- Test: `ClueSelectionTest`, `ClueWordsTest`, `ClueCreditsTest`, `ClueQueryTest`.

**Interfaces, produced**

```java
public enum ClueKind { EATEN_BY, FLOWERS, YOUNG_ON, VISITORS, YOUNG_OF, EATS }

public interface ClueQuery {
    /** At most three clues for {@code focus}; none for an entry that is not a catalogued organism with an EOL page. */
    Clues around(String focus);
}
/** @param complete false when the records could not be read; then having no clues says nothing about the entry */
public record Clues(String focus, List<Clue> clues, Boolean complete) implements ReadModel
public record Clue(ClueKind kind, Description prompt, ClueAnswer answer) implements ReadModel
/** @param ref null when not catalogued; focusable whether Explore can centre on it; invitation null when catalogued */
public record ClueAnswer(@Nullable EntityRef ref, Boolean focusable, String label, String scientificName, Description says,
                         Integer records, @Nullable Description invitation, ClueCredit credit) implements ReadModel
/** @param collector who passed the record to EOL: Global Biotic Interactions with its paper, else the dataset's title and no link */
public record ClueCredit(String original, @Nullable WebAddress originalLink, String collector,
                         @Nullable WebAddress collectorLink, WebAddress record) implements ReadModel
```

**The rules**, in this order:

1. Read the partners of the focus once, which answers both sides (SUBJECT and OBJECT), for the predicates `RO_0002439` (preys on), `RO_0002470` (eats), `RO_0002622` (visits flowers of), `RO_0002454` (has host), under `http://purl.obolibrary.org/obo/`.
2. Make candidates per kind. EATEN_BY and EATS add "preys on" and "eats" together. YOUNG_ON and YOUNG_OF take "eats" and "has host", and only partners with at least one record from a larval source; `records` counts those alone.
   An animal focus asks EATEN_BY, FLOWERS, YOUNG_ON, EATS; a plant asks VISITORS, YOUNG_OF. YOUNG_ON is for insects only.
3. Drop the focus itself, *Homo sapiens* (page 327955), and for EATEN_BY and EATS any partner recorded at least as often the other way round.
4. Drop an answer the web already gives: a partner `RelationshipGraph.touching(focus)` links to.
5. Order each kind: catalogued first, then most records, then lowest page id. For the young kinds "most records" counts every "eats" and "has host" record, so a well-known host comes before a stray one.
6. Keep the first 12 of each kind. For the uncatalogued among them, and for no partner these rules have dropped, read the EOL taxa and lineages once; drop any with no canonical name. Eaters, visitors and food must be animals (under page 1); flowers and hosts must not be.
7. Take one of each kind in `ClueKind` order, then a second of each, until there are three.

The larval sources are known by their first words: `Ferrer-Paris, José R.`, `Gaden S. Robinson; Phillip R. Ackery`, `Saito MU,`. Each matches exactly one source today.

**The credit** is of the record named `first`, or `firstFromSources` for the young kinds. A reference holding an iNaturalist observation address gives "iNaturalist observation N" and that link. Anything else gives the source text, tags stripped and the trailing "Accessed at …" dropped,
and links to the first valid web address or DOI in the reference. `record` is EOL's page for it.

- [ ] **Step 1: Failing `ClueSelectionTest`**, over plain partner lists:

| Test | Asserts |
|---|---|
| `takesOneOfEachKindBeforeASecond` | the bee: EATEN_BY, FLOWERS, EATEN_BY |
| `cataloguedComeFirst` | one record of a catalogued partner beats 21 of an uncatalogued one |
| `equalCounts_lowestPageFirst`, `sameInput_sameClues` | the order is fixed, whatever order the input comes in |
| `reversedAsOften_isDropped`, `itself_isDropped`, `people_areDropped`, `noName_isDropped` | no clue |
| `alreadyLinked_isDropped` | no pipevine for the swallowtail |
| `aPlantThatEats_isDropped`, `anAnimalAsFlower_isDropped` | no clue |
| `youngOnlyFromLarvalSources` | 40 "eats" records of other sources give no YOUNG_ON |
| `youngOrderedByAllRecords` | *Aristolochia erecta* (43 in all) before *Calystegia longipes* (2 in all) |

- [ ] **Step 2: Failing `ClueWordsTest`:** every cell of choice 2's tables; a prompt starts with a capital; no prompt contains the answer's name. **`ClueCreditsTest`:** the iNaturalist case, the HOSTS case (`doi:10.5519/qd.bsucrxdz` links to `https://doi.org/10.5519/qd.bsucrxdz`),
  a reference with `<script>` or `javascript:` gives plain text and no link, no reference gives the source text alone.
- [ ] **Step 3: Failing `ClueQueryTest`** over the test contexts: `swallowtail_threeSourcedClues` (spider, sunflower, *Aristolochia erecta*), `honeyBee_hasClues`, `uncataloguedAnswer_isAnInvitation` (the sunflower), `compound_hasNone_complete`, `unknownSlug_hasNone_complete`,
  `recordsFail_noneAndNotComplete`, `tooSlow_noneAndNotComplete`.
- [ ] **Step 4: Run them.** Expected: does not compile.
- [ ] **Step 5: Implement.** The whole of `around` after the shape check runs in the named strategy `clues.lookup`: a circuit breaker around a timeout around a bulkhead (3 permits, 250 ms wait), so a lookup the timeout gave up on keeps its permit until its work ends; a failure is noticed, counted and answered as `complete: false`. The selects stay a fixed number.
- [ ] **Step 6:** Tests pass, the N+1 gate included. **Step 7: Commit.**

### Task 5: The route

**Files**
- Create `domains/clues/clues-rest-api`: `CluesRestController.java`, `CluesView.java`. Compose it in `naturalist-rest-api`, as `insects-rest-api` is.
- Modify `SecurityConfiguration.java`: `"/api/v1/clues"` joins the two public GET routes by name. `ResilienceConfiguration.java` has `clues.lookup` since task 4: one second, a breaker shaped as `catalog.fanout`'s but with one second as its slow call, and the bulkhead.
- Regenerate `openapi/naturalist-api.json` and `src/lib/api/schema.ts`.
- Modify the root `CLAUDE.md` (DAG) and `apps/CLAUDE.md` (members).
- Test: `CluesRestControllerTest`, the security test, `ResilienceConfigurationTest`, `RestApiBoundaryComplianceTest`.

**Interfaces, produced:** `GET /api/v1/clues?focus=<domain>/<slug>` answers `CluesView`: `Clues`, with each answer's `ref` given as `id` (`<domain>/<slug>`, as the graph gives it) and `url` from `AppLinks`.

- [ ] **Step 1: Failing tests:** `anonymous_isAnswered`; `swallowtail_threeCluesWithSources`; `honeyBee_spiderLinksToItsConsolePage`; `malformedOrOverlongFocus_is404`; `lookupFails_is200AndNotComplete`; a `POST` stays refused.
- [ ] **Step 2:** Run. Expected: 401 for the first.
- [ ] **Step 3: Implement.** The focus is checked as `GraphRestController` checks it, except that it is required. Answers are `no-cache`.
- [ ] **Step 4:** Write the API files with `mvn -pl apps/naturalist-rest-api test -Dtest=OpenApiDocumentTest -Dnaturalist.openapi.write=true`.
- [ ] **Step 5: Record fixtures** `battus-clues.ts` and `apis-clues.ts` from a scratch stack seeded from the files. Never from Pat's.
- [ ] **Step 6:** Whole-reactor Java gate and `observability-reviewer`. **Step 7: Commit.**

## PR C: clues on the screen

### Task 6: Asking for clues

**Files:** create `src/lib/api/clues.ts` and `clues.test.ts`; export from `index.ts`.

**Interfaces, produced**

```ts
export type CluesAnswer = { kind: 'clues'; clues: Clue[] } | { kind: 'failed' };
/** Never throws. An answer the server calls incomplete is `failed`. */
export function loadClues(focus: string, fetchFn?: typeof fetch): Promise<CluesAnswer>;
/** One for the tab, as `webs` is: shares a fetch under way, and keeps no failure. */
export const clues: { around(focus: string, fetchFn?: typeof fetch): Promise<CluesAnswer> };
```

- [ ] **Step 1: Failing tests:** three clues; none is `{ kind: 'clues', clues: [] }`; `complete: false`, a 500 and a broken network are each `failed`; a second ask for a kept answer fetches nothing; an ask after a failure fetches again.
- [ ] **Step 2:** Run, fail. **Step 3:** Implement. **Step 4:** Client gate. **Step 5: Commit.**

### Task 7: The clues, on Explore and the species card

**Files**
- Create `src/lib/components/explore/Clues.svelte` and `Clues.test.ts`. Modify `Home.svelte`, `SpeciesCard.svelte` and their tests.

**Placed** after "Where to next?" and before "Have you seen one?" on both screens (call): the questions stay first, and a clue leads to "Have you seen one?".

**Props:** `{ focus: string; depth: Depth; onfollow: (id: string) => void; pending?: string }`.

**How it behaves**
- Each clue is a card with its prompt and a "Show me" button. The tap replaces the button with the name, the sentence, the count and the source, and moves keyboard focus to the name. Clues open one by one.
- The name is a button to Explore when `focusable`, through the same `onfollow` as the questions, so the trail grows. Otherwise it is a link with `ConsoleMark` when there is a `url`, and plain text with the invitation when there is none.
- While clues load, nothing is shown (call): the rest of the page is whole without them.
- Changing the level changes the words and leaves an open answer open. A new focus closes everything.

- [ ] **Step 1: Failing tests:**

| Test | Asserts |
|---|---|
| `hidesTheAnswer` | the answer's name is nowhere in the document before the tap |
| `showMe_givesNameCountAndSource` | after it: "Argiope aurantia", "Recorded once", a link to the observation, the GloBI paper and the EOL record |
| `followsAFocusableAnswer`, `consoleAnswerIsMarked`, `uncataloguedInvites` | the three endings |
| `noClues_noSection` | no heading |
| `failed_saysSoAndTriesAgain` | the message; the button fetches again and shows the clues |
| `lateAnswerForAnotherFocus_isIgnored` | the new organism never shows the old one's clues |
| `levelChanges_wordsChangeAnswerStays` | |
| `sourceTextIsText` | markup in a source shows as text |

- [ ] **Step 2:** Run, fail. **Step 3:** Implement. **Step 4:** Client gate.
- [ ] **Step 5: Check "done" in the browser** on a scratch stack seeded from the files, then, on Pat's word, on their database after the migration. At 375 px and at desktop width, with the keyboard alone, and with reduced motion:

| Check | Expected |
|---|---|
| Swallowtail, Explore and species card | three clues, each with a source that opens |
| Honey bee | no links, three clues; white clover opens in Explore, named "Dutch clover" (the label rule takes the first English name alphabetically); the spider opens its console page, marked |
| California mantis, on Pat's database only | one clue; the skipper is an invitation |
| Rose geranium | no Clues section |
| The same page twice | the same clues |
| Index dropped, on the scratch stack only | the page is whole; the clues load slowly, or say they could not be loaded |
| Time of `/api/v1/clues` | under 200 ms for the bee, once warm |
| Server log during all of it | no language model call |

- [ ] **Step 6:** Update the design's step 4 status and `docs/plans/README.md`. **Step 7: Commit.** Then Pat tries it.

## Noticed, not part of this plan

- **An identification may be lost.** When a new insect, plant or arachnid is identified, its EOL page is saved without asking whether another entry already holds it. The page is unique, so the save would be refused. The reviewer read this from the
  code; it has not been reproduced. The backfill and the description commands do check.
- GloBI's partner is stored as "Eol Glob Tar", a slip in EOL's own list. Clues do not show it; the console's `/eol` pages may.
