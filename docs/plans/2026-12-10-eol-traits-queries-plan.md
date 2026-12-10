# EOL TraitBank, part 2: the read queries — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Read EOL TraitBank facts for a taxon page: grouped by kind with own and inherited facts, one kind paged, and every fact's attribution, which can also be cited through the library's `Citation` path.

**Architecture:** The repositories gain the page-shaped reads they lack: counts by predicate, the first few records of each predicate, one predicate paged, and the inherited links of a page. They get in-memory, rdbms and contract tests that run on both. `eol-api` gains the read models (`EolPageTraits`, `EolAttribution`) and a namespace port `EolTraitQuery`. `eol-core` implements it by composing the repositories in a fixed number of batched selects.

**Tech Stack:** Java 25, MyBatis on Postgres 16, JUnit 5 with AssertJ, and the `NaturalistTestExtension` graph and select-trace gates.

**Spec:** [`2026-12-09-eol-traits-design.md`](2026-12-09-eol-traits-design.md), sections "The model", "Licence and attribution" and "Read ports". Part 1 is [`2026-12-09-eol-traits-plan.md`](2026-12-09-eol-traits-plan.md), which shipped the model, storage, importer and load.

## Scope

In scope: design order-of-work item 4 ("queries and impls (page traits composition, attribution)").

Left out:
- the console pages (item 7, part 3);
- `ReleaseStatusQuery` and the release watch (item 9);
- `TraitQuery.forPages(Set<EolPageId>, Set<EolTermUri>)`, since the design leaves its shape to the identification design;
- reading the hierarchy (canonical name, lineage), which the console composes from `EolHierarchyQuery`.

## Global Constraints

- Every rule in the root `CLAUDE.md` applies:
  - no `var`;
  - no star imports;
  - Observer chains, one constraint per line;
  - no `requireNonNull` outside bean constructors;
  - every third-party version in the root pom only.
- Read ports take a `PageRequest` unless their input bounds them (paging contract):
  - the mock pages through `EolMockPaging.pageOf`;
  - rdbms reads `LIMIT n+1` and pages through `EolPaging.pageOf`.
- Repositories read only their own tables. They may join `term` and the text tables to translate ids into the record's language, as the existing `EolTraitMapper` does. The query implementations compose repositories and never touch SQL.
- **Ordering, everywhere:**
  - records within a predicate are ordered by `EolTraitName` value (the `trait_pk` column);
  - own records come before inherited ones;
  - inherited records are ordered by trait name too.
- `FIRST_PER_GROUP = 5`, a `public static final int` on `EolPageTraits`.
- A missing resource, predicate term or metadata row while composing is our own data out of step, since storage enforces these foreign keys:
  - observe it at `Level.WARN` through `state(...)`;
  - leave that one entry or group out;
  - the counts stay as stored.
- Gates for every PR:
  - `mvn verify -pl <changed> -amd -Dmaven.repo.local=$PWD/temp/m2`;
  - `mvn install -DskipTests` then `mvn rewrite:run` on the changed modules (the same private repo);
  - the credential grep;
  - a clean `observability-reviewer` run (base: the previous PR's commit; pin per root `CLAUDE.md`).
- Then commit on `feature/eol-traits` with the `Co-Authored-By` footer.

## Review Focus

1. **A page with inherited facts and no own facts** (*Danaus plexippus* 2682739 has 1 own and 4 inherited; a page with only inherited facts must still return a view). Expected: `forPage` is present and groups carry `ownCount = 0`. Pinned in Task 3: `pageTraits_pageWithOnlyInheritedFacts_isPresent`, run with a link-only page from the sample, Metazoa's page 1, which has no own records.
2. **Paging across the own/inherited boundary.** If a page of 2 asks for page 1 of *Stagmomantis* (396549) `Present`, 3 own and 0 inherited, page 1 holds 1 row and no more. If a predicate has own and inherited rows, the boundary page mixes both. Pinned in Task 3: `traitsForPage_pageStraddlingOwnAndInherited_fillsFromInherited`.
3. **The same inherited record on several pages** (`r1194-pk287629543` is inherited by four pages). Expected: each page's view shows it once, with `inheritedFrom` = page 1. Pinned in Task 3 by the *Danaus* assertions.
4. **A source that is free text, not a URL.** Expected: `EolAttribution.source()` is null and nothing is thrown. Pinned in Task 2: `attribution_sourceNotAUrl_hasNoSourceLink`.
5. **An unknown licence.** Expected: the label is "licence not stated by EOL", there is no deed, and the fact is still shown. Pinned in Task 2: `licence_unknown_labelSaysNotStated`, plus a Task 3 assertion on a sample resource whose licence is `unknown`.

---

### Task 1: Page-shaped repository reads (mock, rdbms, contracts) — PR 4

The plan is committed with this PR.

**Files:**
- Modify: `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/traits/EolTraitRepository.java`
- Modify: `external-authorities/eol/eol-repository-test/src/main/java/com/naturalist/authority/eol/traits/EolTraitRepositoryMock.java`, `EolInheritedTraitRepositoryMock.java`, `EolTraitRepositoryTest.java`, `EolInheritedTraitRepositoryTest.java`
- Modify: `external-authorities/eol/eol-repository-test/src/main/java/com/naturalist/authority/eol/hierarchy/EolMockPaging.java` (made public, so the traits mocks page with it)
- Modify: `external-authorities/eol/eol-repository-rdbms/src/main/java/com/naturalist/authority/eol/traits/EolTraitMapper.java`, `EolTraitEntityRepositoryRdbms.java`, `EolInheritedTraitMapper.java`, `EolInheritedTraitEntityRepositoryRdbms.java`
- Test: the new contract methods run through the existing `EolTraitRepositoryMockTest` / `EolInheritedTraitRepositoryMockTest` and, on the standing DB (5432, already seeded with the sample), `EolTraitEntityRepositoryRdbmsIT` / `EolInheritedTraitEntityRepositoryRdbmsIT`.

**Interfaces (produces):**
```java
// TraitRepository
/** Own records of the page, counted per predicate; empty for a page with none. */
Map<EolTermUri, Integer> getPredicateCounts(EolPageId page);
/** Up to perPredicate own records of each predicate on the page, by predicate URI then trait name; perPredicate >= 1. */
List<EolTrait> getFirstPerPredicate(EolPageId page, Integer perPredicate);
/** The page's own records of one predicate, by trait name. */
Page<EolTrait> getByPageAndPredicate(EolPageId page, EolTermUri predicate, PageRequest request);

// InheritedTraitRepository
/** The links that apply another page's record to this page, by trait name; empty for none. */
List<EolInheritedTrait> getByPage(EolPageId page);
```

Mock methods validate their arguments through `observer().arguments(...).throwWhenInvalid()`, as the repository-mock rule requires (`perPredicate` is checked with `atLeast(perPredicate, 1, ...)`).

The rdbms SQL:
- Counts: `SELECT pt.uri, count(*) … WHERE t.page_id = ? GROUP BY pt.uri`.
- First per predicate: `row_number() OVER (PARTITION BY t.predicate_id ORDER BY t.trait_pk)` over `WHERE t.page_id = ?` in a subquery, keep `rn <= #{perPredicate}`, select the existing `COLUMNS`, order by predicate URI then `trait_pk`.
- One predicate, paged: `WHERE t.page_id = ? AND t.predicate_id = (SELECT id FROM eol_traits.term WHERE uri = ?) ORDER BY t.trait_pk LIMIT n+1 OFFSET`, plus a thin `countInWindow` of the same predicate for the lookahead.
- Inherited: `WHERE page_id = ? ORDER BY trait_pk` on `inferred` joined to `trait` for `trait_pk`.

All of these use the indexes `trait_page_predicate` and `inferred`'s PK.

- [ ] **Step 1: Write the failing contract tests** in the two `*RepositoryTest` interfaces, using `TestEolTraitIdentifiers`; add `Pages.DanausPlexippus = EolPageId.of("2682739")` and `Pages.Stagmomantis = EolPageId.of("396549")`. Tests:
  - `getPredicateCounts_apisMellifera_countsOwnRecordsPerPredicate`: 11 keys, `CMO_0000013` → 2, `Terms.Habitat.uri` → 1, and the values sum to 12.
  - `getPredicateCounts_pageWithNone_isEmpty` (`Pages.NotFound`).
  - `getFirstPerPredicate_one_returnsOnePerPredicate`: Apis, 1 → 11 records, distinct predicates.
  - `getFirstPerPredicate_two_returnsBothOfAPair`: Apis, 2 → 12.
  - `getFirstPerPredicate_zero_isRefused`: `InvariantViolationException` naming `perPredicate`.
  - `getByPageAndPredicate_stagmomantisPresent_pagesByName`: `PageRequest` of size 2, page 0 → 2 rows in name order with `hasNext()`; page 1 → 1 row, no next.
  - `getByPageAndPredicate_unknownPredicate_isEmptyPage` (`Terms.NotFound.uri`).
  - `getByPage_danaus_returnsFourLinksByTraitName`.
  - `getByPage_metazoa_isEmpty`: page 1 has links *from* it, none *to* it.
  - One null-rejection test per new method.
- [ ] **Step 2: Run them and confirm they fail.** Run `mvn verify -pl external-authorities/eol/eol-repository-test -Dmaven.repo.local=$PWD/temp/m2`; expect compile failure or FAIL.
- [ ] **Step 3: Implement the four methods in the mocks** (filter `testEntitySource().entityStream()`, sort as Global Constraints say).
- [ ] **Step 4: Implement the four methods in rdbms**, each read handing its rows through the existing `toEntity` (observed at WARN, handed on).
- [ ] **Step 5: Run the gates.** Run `mvn verify -pl external-authorities/eol/eol-repository-test,external-authorities/eol/eol-repository-rdbms -amd -Dmaven.repo.local=$PWD/temp/m2`. Expected: BUILD SUCCESS, with the rdbms ITs having run against 5432. Then rewrite, the credential grep and the observability review.
- [ ] **Step 6: Commit** the code with this plan. Message: `EOL TraitBank: page-shaped repository reads`.

### Task 2: Read models and attribution (`eol-api`) — first half of PR 5

**Files:**
- Modify: `eol-api/.../authority/eol/Eol.java`, adding `public static WebAddress recordLink(String traitPk)` → `https://eol.org/records/<traitPk>` (arguments observed: `notBlank`).
- Modify: `eol-api/.../traits/EolLicence.java`, adding `public String label()` and `public @Nullable WebAddress deed()`:

| id | label | deed |
|---|---|---|
| `cc0-1.0` | CC0 1.0 | `https://creativecommons.org/publicdomain/zero/1.0/` |
| `cc-by-4.0` | CC BY 4.0 | `https://creativecommons.org/licenses/by/4.0/` |
| `cc-by-sa-4.0` | CC BY-SA 4.0 | `https://creativecommons.org/licenses/by-sa/4.0/` |
| `cc-by-nc-4.0` | CC BY-NC 4.0 | `https://creativecommons.org/licenses/by-nc/4.0/` |
| `public-domain` | Public domain | `https://creativecommons.org/publicdomain/mark/1.0/` |
| `unknown` | licence not stated by EOL | null |
| anything else | the id itself | null |

- Create: `eol-api/.../traits/EolAttribution.java`.
  - `record EolAttribution(EolTraitName trait, EolResourceName resource, String resourceTitle, @Nullable String partner, EolLicence licence, @Nullable WebAddress source, WebAddress record, List<String> references) implements ReadModel`.
  - `public static final EolTermUri REFERENCE = EolTermUri.of("http://eol.org/schema/reference/referenceID")`.
  - Factory: `static EolAttribution of(EolTrait trait, EolResource resource, List<EolTraitMetadata> metadataInTraitOrder)`:
    - `source` is set only when the trait's `source` starts with `http://` or `https://` and `WebAddress.of(..).isValid()`;
    - `record` is `Eol.recordLink(trait.traitPk())`;
    - `references` holds the `Literal` texts of the metadata whose predicate is `REFERENCE`, in the trait's order.
  - Method: `public OnlineSource citation()`. It returns `new OnlineSource(CitationName.of("eol-record-" + value(trait)), new AuthorityReference(Eol.SOURCE, record), resourceTitle + " (EOL TraitBank record " + traitPk + ")", partner, null, null)`. This is the library `Citation` path: a fact folded into a description cites it as this `OnlineSource` (design, "Where this meets the citation model"). `OnlineSource` gains no licence here.
  - The invariants are the components' own; `references` has no null elements.
- Create: `eol-api/.../traits/EolPageTraits.java`.
  - `record EolPageTraits(EolPageId page, List<Group> groups) implements ReadModel`, with `FIRST_PER_GROUP = 5`.
  - Nested `record Group(EolTerm predicate, int ownCount, int inheritedCount, List<Entry> first)`.
  - Nested `record Entry(EolTrait trait, @Nullable EolPageId inheritedFrom, EolAttribution attribution)`.
  - Invariants:
    - `first.size() <= FIRST_PER_GROUP`;
    - `first.size() <= ownCount + inheritedCount`;
    - each entry's trait predicate equals the group's predicate URI;
    - `inheritedFrom` is non-null exactly when `trait.page()` differs from `page`, and then equals `trait.page()`.
- Modify: `EolTraitEntityCollections.java`, adding `AttributionCollection` (a `BehavioralCollection<EolAttribution>` with `forTrait(EolTraitName)` returning `Optional`), `MetadataCollection` and `TraitReleaseCollection`, all in the existing shape.
- Test: `eol-api/src/test/java/.../traits/EolAttributionTest.java`, `EolLicenceTest.java` (extend it if it exists) and `EolPageTraitsTest.java`.

- [ ] **Step 1: Write the failing tests:**
  - `licence_ccBy_labelAndDeed`;
  - `licence_unknown_labelSaysNotStated` (deed null);
  - `licence_other_labelIsId`;
  - `attribution_apisDistribution_carriesBothReferencesInOrder`: build from the sample records, using `EolTraitTestEntitySource` etc. from `eol-repository-test` at test scope if `eol-api` already has it; otherwise construct records inline;
  - `attribution_sourceNotAUrl_hasNoSourceLink`;
  - `attribution_recordLink_usesTraitPk` (`https://eol.org/records/R101-PK131217610`; a hex pk is unchanged);
  - `citation_isOnlineSourcePointingAtRecord`: name `eol-record-r101-pk131217610`, source `Eol.SOURCE`, author is the partner;
  - `pageTraits_entryInheritedFromMustMatchTraitPage_violates`;
  - `pageTraits_moreThanFirstPerGroup_violates`.
- [ ] **Step 2: Run them and confirm they fail.**
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run them and confirm they pass:** `mvn verify -pl external-authorities/eol/eol-api -Dmaven.repo.local=$PWD/temp/m2`.

### Task 3: `EolTraitQuery` and the `eol-core` implementations — second half of PR 5

**Files:**
- Create: `eol-api/.../traits/EolTraitQuery.java`, a public namespace interface with nested ports:

```java
PageTraitsQuery pageTraits();  TraitQuery traits();  TermQuery terms();  ResourceQuery resources();  ReleaseQuery releases();

interface PageTraitsQuery {
    /** Own + inherited facts of a page, grouped by predicate, the first FIRST_PER_GROUP of each; empty when it has none. */
    Optional<EolPageTraits> forPage(EolPageId page);
}
interface TraitQuery extends EntityQuery<EolTraitName, EolTrait, TraitCollection> {
    /** One predicate on one page, own then inherited, by trait name within each. */
    Page<EolTrait> forPage(EolPageId page, EolTermUri predicate, PageRequest request);
    /** Attributions of the named records; names not found are skipped. Three selects at most. */
    AttributionCollection attributions(Set<EolTraitName> traits);
}
interface TermQuery extends EntityQuery<EolTermName, EolTerm, TermCollection> {
    TermCollection byUris(Set<EolTermUri> uris);   // via EolTermName.forUri + getByEntityNameSet
}
interface ResourceQuery extends EntityQuery<EolResourceName, EolResource, ResourceCollection> {
    Page<EolResource> all(PageRequest request);   // repository getPage
}
interface ReleaseQuery extends EntityQuery<EolTraitReleaseName, EolTraitRelease, TraitReleaseCollection> {
    Optional<EolTraitRelease> current();
}
```

- Create in `eol-core/src/main/java/com/naturalist/authority/eol/traits/`, each a `@DomainService`:
  - `EolTraitQueryImpl` (the namespace, shaped like `EolHierarchyQueryImpl`);
  - `EolPageTraitsQueryImpl`;
  - `EolTraitRecordQueryImpl` (TraitQuery);
  - `EolTermQueryImpl`;
  - `EolTraitResourceQueryImpl`;
  - `EolTraitReleaseQueryImpl`.

  These names avoid clashing with `hierarchy.EolReleaseQueryImpl` as bean names. `EolTraitRecordQueryImpl.attributions` is a package-private method that `EolPageTraitsQueryImpl` reuses through the `TraitQuery` it is given.
- Create: `eol-core/.../traits/EolInheritedRecords.java` and `EolTraitAttributions.java`, package-private `@DomainService` helpers both the page view and the trait query use (the inherited records of a page; the attributions of records in two selects).
- Test: `eol-core/src/test/java/com/naturalist/authority/eol/traits/EolTraitQueryImplTest.java` (`@Wired EolTraitQuery`). If the graph needs a context for the package, add `EolTraitsTestContextInternal` with no provisions and register it in `META-INF/services/com.naturalist.test.context.TestContext`.

**`PageTraitsQuery.forPage` composition (7 selects, whatever the page):**
1. `getPredicateCounts(page)`.
2. `InheritedTraitRepository.getByPage(page)`.
3. `getFirstPerPredicate(page, FIRST_PER_GROUP)`.
4. `TraitRepository.getByEntityNameSet(inherited trait names)`.
5. `TermRepository.getByEntityNameSet(forUri of every predicate)`.
6. `ResourceRepository.getByEntityNameSet(resources of the shown entries)`.
7. `MetadataRepository.getByEntityNameSet(metadata of the shown entries)`.

Steps 2, 4, 6 and 7 are skipped when their input is empty.

A group's `inheritedCount` counts the inherited records of its predicate. `first` holds the own records of that predicate, then inherited ones, up to `FIRST_PER_GROUP`.

Groups are ordered:
1. by `ownCount + inheritedCount`, descending;
2. then by term label, nulls last;
3. then by URI.

The result is empty when steps 1 and 2 are both empty.

**`TraitQuery.forPage` composition:**
- Take `ownCount` from `getPredicateCounts(page).getOrDefault(predicate, 0)`.
- Take the inherited records of the predicate from steps 2 and 4 above. There are at most 26 links per page, so they are loaded whole.
- The page `[offset, offset + size)` takes own rows through `getByPageAndPredicate(page, predicate, request)` when `offset < ownCount`, then fills the remaining space from the inherited list starting at `max(0, offset - ownCount)`.
- `pagesAheadKnown` and `moreBeyondLookahead` come from `total = ownCount + inherited` with the same arithmetic as `EolMockPaging`.
- That is 4 selects.

- [ ] **Step 1: Write the failing tests** in `EolTraitQueryImplTest`:
  - `pageTraits_apisMellifera_groupsOwnAndInherited`:
    - 13 groups (11 own predicates + `DevelopmentalMode` + `PATO_0001992`);
    - the first group is `CMO_0000013` with `ownCount` 2;
    - the `DevelopmentalMode` group has `ownCount` 0, `inheritedCount` 1, and its entry's `inheritedFrom` is `Pages.Endopterygota`;
    - every entry has an attribution.
  - `pageTraits_danaus_sharedInheritedRecordAppearsOnce`: the `PATO_0001992` group has one entry from page 1; `FeedingStructure` has `inheritedCount` 2.
  - `pageTraits_pageWithOnlyInheritedFacts_isPresent`: pick a sample page with links and no own records; if the sample has none, add one inherited link to the seed JSON and rerun the seeder on 5432.
  - `pageTraits_pageWithNone_isEmpty`.
  - `pageTraits_unknownLicenceResource_isShownWithLabel`.
  - `traitsForPage_stagmomantisPresent_pagesOwnRecords`: size 2 → 2, then 1.
  - `traitsForPage_pageStraddlingOwnAndInherited_fillsFromInherited`: Araneae 166 `TrophicGuild`, 1 own; if it has no inherited row of that predicate, use 396549 `FeedingStructure` (0 own, 1 inherited) and *Danaus* `FeedingStructure` (0 own, 2 inherited, size 1 → page 0 and page 1 each hold one row).
  - `attributions_apisDistribution_hasReferencesAndCitation`.
  - `attributions_unknownName_isSkipped`.
  - `terms_byUris_skipsUnknown`.
  - `resources_all_pagesInNameOrder`.
  - `releases_current_isSampleRelease`.
  - A null-rejection test per new port method.

  These tests run under the select-trace gate, which fails any per-entry select.
- [ ] **Step 2: Run them and confirm they fail.**
- [ ] **Step 3: Implement**, observing each returned entity with `validState(Level.WARN, …)` as `EolTaxonQueryImpl` does, and observing missing foreign rows as in Global Constraints.
- [ ] **Step 4: Run the gates.** Run `mvn verify -pl external-authorities/eol/eol-api,external-authorities/eol/eol-core -amd -Dmaven.repo.local=$PWD/temp/m2`. Expected: BUILD SUCCESS, including the dependent modules. Then rewrite, the credential grep and the observability review.
- [ ] **Step 5: Update `external-authorities/eol/CLAUDE.md`** with the traits read ports in one paragraph, and the design's "Read ports" table to show `forPages` and `ReleaseStatusQuery` as still to come.
- [ ] **Step 6: Commit** Tasks 2 and 3 together. Message: `EOL TraitBank: page traits, attribution and the read queries`.

## Left to the builder

- Exact rdbms statement text, and whether `getFirstPerPredicate` orders in SQL or in Java.
- Test helper shapes.
- Whether the `PageTraitsQuery` impl takes the repositories directly or the sibling queries. Repositories are simpler, and either keeps the select count.
- **Not settled here:** whether EOL resolves a hex-pk record link (`https://eol.org/records/<32 hex>`). eol.org sits behind a bot check and is not fetched by the build. The console part checks it by hand.
