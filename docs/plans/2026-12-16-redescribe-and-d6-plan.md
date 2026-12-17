# Redescribe and D6 (TraitBank-grounded descriptions) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Give the rank-description writer a source holding lineage, child count and TraitBank facts (cited) in
insects, plants and arachnids, and let an admin rewrite an insect rank that still holds the placeholder.

**Architecture:** One EOL-side port, `EolRankSource`, builds the source text and its citations from
`EolHierarchyQuery` and `EolTraitQuery`. Insects reaches it through `ExternalAuthority.fetchContent` (whose
`AuthorityContent` gains the citations); plants and arachnids call it directly in place of `lineageSummary`.
Redescribe is an insects use-case command behind an `/admin/` POST, sharing one describe-and-cite helper with
the identification receiver.

**Tech Stack:** Java 25 records, Spring Boot 4 / Spring MVC, JTE, MyBatis (annotation mappers), JUnit 5 +
AssertJ, `NaturalistTestExtension` test graphs (`@Wired`, `.fake(...)`).

**Spec:** [`docs/plans/2026-12-16-redescribe-and-d6-design.md`](2026-12-16-redescribe-and-d6-design.md)
(approved by Pat, 2026-12-16).

## Global Constraints

- No `var`, no star imports, IntelliJ format (`mvn rewrite:run`); every type spelled out, main and test.
- Argument and state checks go through the `Observer` (`observer.arguments(...)` / `.state(...)`), not
  `requireNonNull`; bean constructors keep a plain `Objects.requireNonNull`.
- Typed identifiers across every boundary; no raw `String`/`UUID` entity references.
- Never weaken a test, gate or enforcement to make code pass.
- A record arity change breaks every `new Foo(...)` site: grep the whole repo, not this plan's file list.
- Redescribe writes descriptions only; the writer's `features` are discarded (design, non-goals).
- Only a rank whose description `isPlaceholder` may be redescribed (design, anti-goals).
- Every TraitBank fact put into a source is cited on the rank, via `EolAttribution.citation()`.
- At most `EolPageTraits.FIRST_PER_GROUP` facts per predicate: take what `pageTraits().forPage` answers.
- Model calls for descriptions are site cost, outside any transaction.
- Git: builders stage only (`git add`); Pat commits. Never `git checkout`/`git restore` a file outside the task.
- In a worktree, every `mvn install` takes `-Dmaven.repo.local=<worktree>/temp/m2`.
- Never call the Kaname engine while `mvn` runs in the checkout.

## Review Focus

1. **A page with no TraitBank facts, or no traits release loaded** (a fresh database): the source is the lineage
   and child count with no citations, observed at INFO, and the description is still written. → Task 3 test
   `factsFor_aPageWithNoTraits_isLineageAndChildCountOnly`.
2. **Redescribe on a rank EOL does not know** (lookup cites nothing) or whose writer falls back: the placeholder
   stays, nothing is written, the admin is told. → Task 7 tests `redescribe_aRankEolDoesNotKnow_keepsThePlaceholder`
   and `redescribe_whenTheWriterFallsBack_keepsThePlaceholder`.
3. **Redescribe pressed twice** (double submit, back button): the second is refused as no longer a placeholder,
   with no second model call. → Task 7 test `redescribe_aRankWithRealText_isRefusedWithoutAModelCall`.
4. **A non-admin viewing a placeholder rank** sees no button (the `/admin/**` POST itself is refused by the app's
   ADMIN gate). → Task 8 test `familyPage_forANonAdmin_showsNoRedescribeButton`.
5. **A fact whose value is another EOL page, or an inherited fact**: the line names the page's canonical name when
   the hierarchy has it, else `EOL page <id>`; no exception. → Task 3 test
   `factsFor_inheritedFacts_sayWhichTaxonTheyComeFrom`.

---

### Task 1: One placeholder description

**Files:**
- Modify: `kernels/identification/src/main/java/com/naturalist/identification/RankDescriptionWriter.java`
- Modify: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectCatalogIdentificationTransaction.java:49-53,244,264,282`
- Test: `kernels/identification/src/test/java/com/naturalist/identification/RankDescriptionWriterTest.java` (add to it; create if absent)

**Interfaces:**
- Produces: `public static boolean RankDescriptionWriter.isPlaceholder(@Nullable Description description)` — true
  when all four levels equal `FALLBACK_DESCRIPTION`'s text or its em-dash spelling
  `"Identified via vision — description pending."`. `FALLBACK_DESCRIPTION` keeps the `--` text and stays the only
  constant.

- [ ] **Step 1: Write the failing tests**

```java
@Test
void isPlaceholder_theFallback_isTrue() {
    assertThat(RankDescriptionWriter.isPlaceholder(RankDescriptionWriter.FALLBACK_DESCRIPTION)).isTrue();
}

@Test
void isPlaceholder_theEmDashSpellingStoredByOlderRows_isTrue() {
    String old = "Identified via vision — description pending.";
    assertThat(RankDescriptionWriter.isPlaceholder(new Description(old, old, old, old))).isTrue();
}

@Test
void isPlaceholder_realText_isFalse() {
    assertThat(RankDescriptionWriter.isPlaceholder(new Description("A wasp.", "A wasp.", "A wasp.", "A wasp.")))
            .isFalse();
}

@Test
void isPlaceholder_null_isFalse() {
    assertThat(RankDescriptionWriter.isPlaceholder(null)).isFalse();
}
```

- [ ] **Step 2: Run them and see them fail**

Run: `mvn -pl kernels/identification test -Dtest=RankDescriptionWriterTest`
Expected: compilation failure, `isPlaceholder` not found.

- [ ] **Step 3: Implement `isPlaceholder`; delete the transaction's `PLACEHOLDER` and use `RankDescriptionWriter.FALLBACK_DESCRIPTION` in its three `getOrDefault` calls**

insects-core already depends on `kernels/identification`.

- [ ] **Step 4: Find why 11 of 12 live placeholder rows hold the em dash**

The em dash comes only from the transaction's `getOrDefault(name, PLACEHOLDER)`, i.e. a parent rank that
`describeNewParentRanks` left out of the map. Compare the keys it builds (`InsectGenusName.of(value.toLowerCase(Locale.ROOT))`)
with the names `resolveOrder`/`resolveFamily`/`resolveGenus` look up (`TaxonomySlugs`). If they can differ for a
real name (a space, a hyphen, a case), the gap is live: make both build the name the same way and add a test to
`InsectCatalogIdentificationTransactionTest` naming the case. If they cannot differ, the rows predate the receiver;
write one sentence saying so in the task report. Either way, do not change the behaviour of a rank that is found.

- [ ] **Step 5: Run the tests**

Run: `mvn -pl kernels/identification,domains/insects/insects-core -am install -DskipTests && mvn -pl kernels/identification,domains/insects/insects-core test`
Expected: PASS.

- [ ] **Step 6: Stage**

```bash
git add kernels/identification domains/insects/insects-core
```

---

### Task 2: Child count in the Dynamic Hierarchy

**Files:**
- Modify: `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/hierarchy/EolHierarchyRepository.java` (`TaxonRepository`)
- Modify: `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/hierarchy/EolHierarchyQuery.java` (`TaxonQuery`)
- Modify: `external-authorities/eol/eol-core/src/main/java/com/naturalist/authority/eol/hierarchy/EolTaxonQueryImpl.java`
- Modify: `external-authorities/eol/eol-repository-test/src/main/java/com/naturalist/authority/eol/hierarchy/EolTaxonRepositoryMock.java`
- Modify: `external-authorities/eol/eol-repository-test/src/main/java/com/naturalist/authority/eol/hierarchy/EolTaxonRepositoryTest.java`
- Modify: `external-authorities/eol/eol-repository-rdbms/src/main/java/com/naturalist/authority/eol/hierarchy/EolTaxonMapper.java`, `EolTaxonEntityRepositoryRdbms.java`
- Test: `external-authorities/eol/eol-core/src/test/java/com/naturalist/authority/eol/hierarchy/EolHierarchyQueryImplTest.java`

**Interfaces:**
- Produces: `int TaxonQuery.childCount(EolPageId parent)` — the number of direct children; `0` when no taxon has the
  page. `int TaxonRepository.countChildren(EolTaxonName parent)`.

- [ ] **Step 1: Write the failing contract and query tests**

In `EolTaxonRepositoryTest`:

```java
@Test
default void countChildren_danaus_isItsFiveSpecies() {
    assertThat(repository().countChildren(TestEolHierarchyIdentifiers.Taxa.Danaus.name)).isEqualTo(5);
}

@Test
default void countChildren_ofLeaf_isZero() {
    assertThat(repository().countChildren(TestEolHierarchyIdentifiers.Taxa.DanausPlexippus.name)).isZero();
}

@Test
default void countChildren_rejectsNull() {
    assertThatThrownBy(() -> repository().countChildren(null)).isInstanceOf(InvariantViolationException.class);
}
```

In `EolHierarchyQueryImplTest`: `childCount_aPageNotInTheHierarchy_isZero` (`PageIds.NotFound` → `0`) and
`childCount_danausPage_isFive`, mirroring the existing `children(...)` tests at lines 100–117.

- [ ] **Step 2: Run them and see them fail**

Run: `mvn -pl external-authorities/eol/eol-core -am test -Dtest='EolHierarchyQueryImplTest,EolTaxonRepositoryMockTest' -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compilation failure, `countChildren` / `childCount` not found.

- [ ] **Step 3: Implement**

Mock: count the same filter `getChildren` uses, with the same `observer().arguments(...)` check. Rdbms: one
`@Select("SELECT count(*) ...")` beside `countChildrenInWindow`, same parent predicate. Query: as `children(EolPageId, ...)`,
resolve the page with `getByPageId`, `0` when absent.

- [ ] **Step 4: Run the tests, including the rdbms IT on the standing test database**

Run: `mvn -pl external-authorities/eol/eol-core,external-authorities/eol/eol-repository-rdbms -am verify`
Expected: PASS (the rdbms `*IT` runs `EolTaxonRepositoryTest` against Postgres).

- [ ] **Step 5: Stage**

```bash
git add external-authorities/eol
```

---

### Task 3: `EolRankSource` — the source text and its citations

**Files:**
- Create: `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/EolRankSource.java`
- Create: `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/EolRankFacts.java`
- Create: `external-authorities/eol/eol-core/src/main/java/com/naturalist/authority/eol/EolRankSourceImpl.java`
- Test: `external-authorities/eol/eol-core/src/test/java/com/naturalist/authority/eol/EolRankSourceImplTest.java`
- Modify: `external-authorities/eol/eol-test-context/src/main/java/com/naturalist/authority/eol/EolTestContext.java` (add `rankSource()`)

**Interfaces:**
- Consumes: `TaxonQuery.childCount(EolPageId)` (Task 2); `TaxonQuery.lineage(EolPageId)`;
  `TaxonQuery.byPageIds(Set<EolPageId>)`; `EolTraitQuery.pageTraits().forPage(EolPageId)`;
  `EolAttribution.citation()`.
- Produces:
  - `public interface EolRankSource { Optional<EolRankFacts> factsFor(EolPageId page); }` — empty when the page is
    not in the hierarchy.
  - `public record EolRankFacts(String text, List<OnlineSource> citations) implements ValueObject` — `text` not
    blank; `citations` never null, copied unmodifiable, one per fact line value, in text order.
  - `@DomainService class EolRankSourceImpl implements EolRankSource`, constructor
    `(EolHierarchyQuery hierarchy, EolTraitQuery traits)`, annotated
    `@ResilienceExempt(reason = "reads our own Postgres imports of EOL's Dynamic Hierarchy and TraitBank; makes no network call")`.
  - `EolRankSourceImpl.BOOKKEEPING`: a `Set<EolTermUri>` of exactly these predicate URIs, which `factsFor` leaves out:

```
http://eol.org/schema/terms/NumberRecordsInGBIF
http://eol.org/schema/terms/NumberOfiNaturalistObservations
http://eol.org/schema/terms/NumberOfRGiNatObservations
http://eol.org/schema/terms/fossilOccPBDB
http://eol.org/schema/terms/NumberSpecimensInGGBN
http://eol.org/schema/terms/NumberDNARecordsInGGBN
http://eol.org/schema/terms/NumberPublicRecordsInBOLD
http://eol.org/schema/terms/NumberRecordsInBOLD
http://eol.org/schema/terms/NumberReferencesInBHL
http://eol.org/schema/terms/NumberOfSequencesInGenBank
http://eol.org/schema/terms/NewSpeciesDescribed1999to2008
http://eol.org/schema/terms/ReferenceInBHL
http://eol.org/schema/terms/RecordInBOLD
http://eol.org/schema/terms/SequenceInGenBank
http://eol.org/schema/terms/RecordInGBIF
http://eol.org/schema/terms/SpecimensInGGBN
```

**Text format** (exact; tests pin it):

```
<Canonical> is a <rank> in the Encyclopedia of Life's Dynamic Hierarchy (EOL page <id>).
Its lineage, from Life down: <A> > <B> > ... > <Canonical>.
It has <n> direct child taxa in the hierarchy.
Facts from EOL TraitBank:
- <predicate label>: <value>; <value>
- <predicate label>: <value> (inherited from <Canonical of inheritedFrom>)
```

The first two lines are today's `EolHierarchyAuthority.describe` text (move it here; Task 4 deletes it there). The
"Facts" block is omitted when no fact survives the filter. A value renders as `fact.jte` renders it: a term's
label (fallback: its URI), a measurement with its units label, a literal's text, a page's canonical name (fallback:
`EOL page <id>`). Group order and entry order are `forPage`'s. A rank with no rank label is "an unranked taxon", as
today.

- [ ] **Step 1: Write the failing tests** (`EolRankSourceImplTest`, wired through `EolTestContext` / the eol-core
  test contexts, seed slice)

```java
@Test
void factsFor_apisMellifera_namesItsLineageChildCountAndFacts() {
    EolRankFacts facts = source.factsFor(PageIds.ApisMellifera).orElseThrow();
    assertThat(facts.text())
            .startsWith("Apis mellifera is a species in the Encyclopedia of Life's Dynamic Hierarchy (EOL page 1045608).")
            .contains("Its lineage, from Life down: ")
            .contains("It has " + eol.hierarchy().taxa().childCount(PageIds.ApisMellifera)
                    + " direct child taxa in the hierarchy.")
            .contains("Facts from EOL TraitBank:");
}

@Test
void factsFor_apisMellifera_citesEveryFactItGives() {
    EolRankFacts facts = source.factsFor(PageIds.ApisMellifera).orElseThrow();
    EolPageTraits traits = eol.traits().pageTraits().forPage(PageIds.ApisMellifera).orElseThrow();
    List<OnlineSource> expected = traits.groups().stream()
            .filter(group -> !EolRankSourceImpl.BOOKKEEPING.contains(group.predicate().uri()))
            .flatMap(group -> group.first().stream())
            .map(entry -> entry.attribution().citation())
            .toList();
    assertThat(facts.citations()).containsExactlyElementsOf(expected);
}

@Test
void factsFor_neverGivesABookkeepingPredicate() { /* every BOOKKEEPING label absent from text for each seeded page */ }

@Test
void factsFor_aPageWithNoTraits_isLineageAndChildCountOnly() {
    EolRankFacts facts = source.factsFor(PageIds.Metazoa).orElseThrow();   // a seeded page forPage answers empty for
    assertThat(facts.text()).doesNotContain("Facts from EOL TraitBank");
    assertThat(facts.citations()).isEmpty();
}

@Test
void factsFor_inheritedFacts_sayWhichTaxonTheyComeFrom() {
    // the page EolTraitQueryImplTest.pageTraits_pageWithOnlyInheritedFacts_isPresent uses
    assertThat(source.factsFor(<thatPage>).orElseThrow().text()).contains("(inherited from ");
}

@Test
void factsFor_aPageNotInTheHierarchy_isEmpty() {
    assertThat(source.factsFor(PageIds.NotFound)).isEmpty();
}

@Test
void factsFor_null_isRefused() {
    assertThatThrownBy(() -> source.factsFor(null)).isInstanceOf(InvariantViolationException.class);
}
```

If `Metazoa` has traits in the seed, use another seeded page that `pageTraits_pageWithNone_isEmpty` uses.

- [ ] **Step 2: Run them and see them fail**

Run: `mvn -pl external-authorities/eol/eol-core -am test -Dtest=EolRankSourceImplTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: compilation failure.

- [ ] **Step 3: Implement `EolRankFacts`, `EolRankSource`, `EolRankSourceImpl`, and `EolTestContext.rankSource()`**

Page names for page values and `inheritedFrom` come from one `byPageIds(...)` call for all of them (no select in a
loop: `NoSelectInIteration`). No traits for the page (`forPage` empty) is observed at INFO through the observer;
nothing is thrown. A fact whose `EolAttribution` fails its rules is left out and counted at WARN (its value without a
citation would break the anti-goal).

- [ ] **Step 4: Run the tests**

Run: `mvn -pl external-authorities/eol/eol-core -am test`
Expected: PASS.

- [ ] **Step 5: Stage**

```bash
git add external-authorities/eol
```

---

### Task 4: `AuthorityContent` carries citations; the EOL authority uses `EolRankSource`

**Files:**
- Modify: `kernels/authority/src/main/java/com/naturalist/authority/AuthorityContent.java`
- Modify: `external-authorities/eol/eol-core/src/main/java/com/naturalist/authority/eol/hierarchy/EolHierarchyAuthority.java`
- Modify: `external-authorities/eol/eol-client-mock/src/main/java/com/naturalist/authority/eol/EolClientMock.java`
- Test: `external-authorities/eol/eol-core/src/test/java/com/naturalist/authority/eol/hierarchy/EolHierarchyAuthorityTest.java`

**Interfaces:**
- Consumes: `EolRankSource.factsFor(EolPageId)` (Task 3).
- Produces: `public record AuthorityContent(AuthorityReference reference, String content, List<OnlineSource> citations)`
  — `citations` null → `List.of()`, copied unmodifiable; plus a two-argument constructor
  `AuthorityContent(AuthorityReference, String)` meaning no citations. Invariants add
  `.notNull(citations, ...)` and each element `.valueObject`.
  `EolHierarchyAuthority(EolHierarchyQuery query, EolRankSource rankSource)`.

- [ ] **Step 1: Update the failing test**

`fetchContent_anEolPage_namesTheTaxonItsRankAndItsLineage` keeps its assertions (the first two lines are unchanged)
and gains `fetchContent_anEolPageWithFacts_carriesTheirCitations`: for `PageIds.ApisMellifera`'s deep link,
`content.citations()` equals `rankSource.factsFor(PageIds.ApisMellifera).orElseThrow().citations()` and
`content.content()` equals that `text()`.

- [ ] **Step 2: Run and see it fail**

Run: `mvn -pl external-authorities/eol/eol-core -am test -Dtest=EolHierarchyAuthorityTest -Dsurefire.failIfNoSpecifiedTests=false`
Expected: FAIL (`citations()` not found).

- [ ] **Step 3: Implement**

`fetchContent` keeps its argument and `eolPage` checks, then answers from `rankSource.factsFor(page)`; an empty
answer is the existing `pageFound` state refusal. Delete the private `describe`. `EolClientMock` uses the
two-argument constructor. Grep the repo for every other `new AuthorityContent(`.

- [ ] **Step 4: Run the tests**

Run: `mvn -pl kernels/authority,external-authorities/eol/eol-core,external-authorities/eol/eol-client-mock -am install`
Expected: PASS.

- [ ] **Step 5: Stage**

```bash
git add kernels/authority external-authorities/eol
```

---

### Task 5: Insects describes and cites through one helper

**Files:**
- Create: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectRankDescriber.java`
- Modify: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectIdentificationReceiver.java` (`describeIfNew`, `placeholder`, `writeCitations`, constructor)
- Test: `domains/insects/insects-core/src/test/java/com/naturalist/insects/InsectRankDescriberTest.java`; update `InsectIdentificationReceiverTest`

**Interfaces:**
- Consumes: `AuthorityContent.citations()` (Task 4); `RankDescriptionWriter.FALLBACK_DESCRIPTION` (Task 1).
- Produces (package-private, `@DomainService`):
  - `InsectRankDescriber(ExternalAuthority externalAuthority, TextGenerationService textGeneration, LibraryCommand libraryCommand)`
  - `DescribedRank describe(InsectRankName rank, String displayName)` — lookup, fetch, `RankDescriptionWriter.describe(displayName, "entomologist", content.content(), null)`;
    a miss or a caught failure answers the placeholder (`fallback() == true`) and no citations, observed as today
    (`noticeError(..., Handling.SWALLOWED)`).
  - `void cite(InsectRankName rank, List<OnlineSource> citations)` — `libraryCommand.attributeCitation(new CitationAttribution(citation, new EntityRef(INSECTS, rank), FACT_NOTE))`
    for each, each in its own try as `writeCitations` does today.
  - `static final String FACT_NOTE = "A TraitBank fact its description uses";`
  - `record DescribedRank(RankDescription written, List<OnlineSource> citations)`.

- [ ] **Step 1: Write the failing tests** (`InsectRankDescriberTest`; fake `ExternalAuthority` and
  `TextGenerationService` via `nte.context(InsectsTestContextInternal.class).fake(...)`, as
  `InsectIdentificationReceiverTest` does)

- `describe_aRankTheAuthorityKnows_writesFromItsContentAndKeepsItsCitations` — the fake authority answers content
  with two citations; `written.fallback()` is false and `citations()` holds both.
- `describe_aRankTheAuthorityDoesNotKnow_isThePlaceholderWithNoCitations` — lookup answers `Set.of()`;
  `RankDescriptionWriter.isPlaceholder(written.description())`, `citations()` empty, the text generation fake never
  called.
- `cite_attributesEachCitationToTheRankWithTheFactNote` — a recording `LibraryCommand` fake receives one
  `CitationAttribution` per citation, each with `new EntityRef(INSECTS, rank)` and note `FACT_NOTE`.
- `cite_oneFailingAttribution_stillAttributesTheOthers` — the fake throws on the first; the second is still received.

And in `InsectIdentificationReceiverTest`: `prepare_aNewFamilyWithFacts_citesThemOnTheFamily` (the stub authority
answers citations; after `commit`, the new family carries them).

- [ ] **Step 2: Run and see them fail**

Run: `mvn -pl domains/insects/insects-core test -Dtest='InsectRankDescriberTest,InsectIdentificationReceiverTest'`
Expected: compilation failure.

- [ ] **Step 3: Implement `InsectRankDescriber`; make the receiver use it**

`describeIfNew` keeps its existence check and calls `describer.describe(...)`; the receiver collects each new
rank's `citations()` and passes them to `describer.cite(...)` in step 5 beside its existing `writeCitations`.
The receiver constructor takes `InsectRankDescriber` in place of building its own `RankDescriptionWriter` for
parent ranks (keep its own writer only if another method still needs it). Delete `placeholder()` from the receiver.

- [ ] **Step 4: Run the insects core tests**

Run: `mvn -pl domains/insects/insects-core -am install`
Expected: PASS.

- [ ] **Step 5: Stage**

```bash
git add domains/insects/insects-core
```

---

### Task 6: Plants and arachnids describe from `EolRankSource`

**Files:**
- Modify: `domains/plants/plants-core/src/main/java/com/naturalist/plants/PlantIdentificationReceiver.java` (constructor, `describe`, `lineageSummary`, `writeCitations`)
- Modify: `domains/arachnids/arachnids-core/src/main/java/com/naturalist/arachnids/ArachnidIdentificationReceiver.java` (same)
- Test: `PlantIdentificationReceiverTest`, `ArachnidIdentificationReceiverTest`

**Interfaces:**
- Consumes: `EolRankSource.factsFor(EolPageId)`, `EolRankFacts` (Task 3). Both cores already declare `eol-api`.
- Produces: each receiver's constructor gains `EolRankSource rankSource` (last parameter). `describe(Rung, EolLineage)`
  uses `rankSource.factsFor(step.pageId())` when the rung's lineage step has a page id and the answer is present;
  otherwise today's `lineageSummary` text. Each rung's `citations()` are attributed to that rung's new rank in
  `writeCitations`, note `"A TraitBank fact its description uses"`.

- [ ] **Step 1: Write the failing tests** (fake `EolRankSource` via `nte.context(PlantsTestContextInternal.class).fake(EolRankSource.class, ...)`; arachnids the same)

- `prepare_aNewRankWithAPage_describesFromTheRankSource` — the text generation fake records the user prompt; it
  contains the fake facts' text.
- `prepare_aNewRankWithFacts_citesThemOnThatRank` — after commit, the new rank carries the fake citations.
- `prepare_aRungWithNoPageId_keepsTheLineageSummary` — the prompt holds `"Lineage in the Encyclopedia of Life, root first: "`.

- [ ] **Step 2: Run and see them fail**

Run: `mvn -pl domains/plants/plants-core,domains/arachnids/arachnids-core test -Dtest='*IdentificationReceiverTest'`
Expected: FAIL.

- [ ] **Step 3: Implement in both receivers**

- [ ] **Step 4: Run both cores' tests**

Run: `mvn -pl domains/plants/plants-core,domains/arachnids/arachnids-core -am install`
Expected: PASS.

- [ ] **Step 5: Stage**

```bash
git add domains/plants/plants-core domains/arachnids/arachnids-core
```

---

### Task 7: The redescribe command (insects)

**Files:**
- Modify: `domains/insects/insects-api/src/main/java/com/naturalist/insects/InsectCommand.java` (add `DescriptionCommand`)
- Create: `domains/insects/insects-api/src/main/java/com/naturalist/insects/DescriptionNotWrittenException.java`
- Modify: `domains/insects/insects-api/src/main/java/com/naturalist/insects/InsectOrderInfo.java`, `InsectFamilyInfo.java`, `InsectGenusInfo.java` (add `withDescription`)
- Create: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectDescriptionCommandImpl.java`
- Modify: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectCommandImpl.java`
- Test: `domains/insects/insects-core/src/test/java/com/naturalist/insects/InsectDescriptionCommandImplTest.java`

**Interfaces:**
- Consumes: `InsectRankDescriber.describe/cite` (Task 5); `RankDescriptionWriter.isPlaceholder` (Task 1).
- Produces:
  - `InsectCommand.DescriptionCommand descriptions();`
  - `interface DescriptionCommand { Description redescribe(InsectRankName rank); }` — answers the new description.
    Throws `InvariantViolationException` when `rank` is null or not an order, family or genus name (arguments), when
    the catalogue holds no such rank (state `rankCatalogued`), or when its description is not a placeholder
    (state `isPlaceholder`); nothing written, no model call. Throws `DescriptionNotWrittenException` (a
    `RuntimeException` in insects-api, like `NotesNotSavedException`) when the describer falls back; nothing written.
  - `InsectOrderInfo withDescription(Description value)`, and the same on `InsectFamilyInfo`, `InsectGenusInfo`.
  - `@DomainService class InsectDescriptionCommandImpl implements InsectCommand.DescriptionCommand`, constructor
    `(InsectRankDescriber describer, InsectQuery insectQuery, InsectCommand.OrderCommand orders, InsectCommand.FamilyCommand families, InsectCommand.GenusCommand genera)`.
    Order: read the rank, check, describe (outside any transaction), cite, then `update(info.withDescription(...))`.
  - `InsectCommandImpl` constructor gains `DescriptionCommand descriptions` (last).

- [ ] **Step 1: Write the failing tests** (seed a placeholder family through the insects `TestEntitySource`; fake
  authority and text generation as in Task 5)

- `redescribe_aPlaceholderFamily_writesTheNewDescription` — answer equals the fake writer's description; reading the
  family back shows it.
- `redescribe_citesTheFactsOnTheRank`.
- `redescribe_aRankWithRealText_isRefusedWithoutAModelCall` — `InvariantViolationException`; text generation fake
  never called; description unchanged.
- `redescribe_aRankEolDoesNotKnow_keepsThePlaceholder` — lookup answers nothing → `DescriptionNotWrittenException`;
  description still `isPlaceholder`.
- `redescribe_whenTheWriterFallsBack_keepsThePlaceholder` — text generation throws → `DescriptionNotWrittenException`.
- `redescribe_aSpeciesName_isRefused`, `redescribe_null_isRefused`, `redescribe_aFamilyNotCatalogued_isRefused`.

- [ ] **Step 2: Run and see them fail**

Run: `mvn -pl domains/insects/insects-core test -Dtest=InsectDescriptionCommandImplTest`
Expected: compilation failure.

- [ ] **Step 3: Implement**

Every refusal is observed before it is thrown (state checks through the observer; the fallback counted at WARN
with its rank's kind as a tag, never the name).

- [ ] **Step 4: Run the insects tests**

Run: `mvn -pl domains/insects/insects-api,domains/insects/insects-core -am install`
Expected: PASS. Then grep the repo for other `InsectCommand` implementers and `new InsectCommandImpl(` (test
contexts) and fix them.

- [ ] **Step 5: Stage**

```bash
git add domains/insects
```

---

### Task 8: The Redescribe button and admin route

**Files:**
- Create: `domains/insects/insects-console/src/main/java/com/naturalist/insects/InsectRedescribeController.java`
- Modify: `domains/insects/insects-console/src/main/java/com/naturalist/insects/InsectsController.java` (order, family, genus pages)
- Modify: `domains/insects/insects-console/src/main/jte/insects/order.jte`, `family.jte`, `genus.jte`
- Create: `domains/insects/insects-console/src/main/jte/insects/redescribe.jte` (the button and notice, shared by the three)
- Modify: `apps/management-console/src/main/java/com/naturalist/console/metrics/AdminOnlyMetrics.java` (`ADMIN_CONTROLLERS`)
- Test: `domains/insects/insects-console/src/test/java/com/naturalist/insects/InsectRedescribeWebMvcTest.java`

**Interfaces:**
- Consumes: `InsectCommand.descriptions().redescribe(InsectRankName)`, `DescriptionNotWrittenException` (Task 7);
  `RankDescriptionWriter.isPlaceholder` (Task 1).
- Produces:
  - Routes: `POST /admin/insects/orders/{name}/redescribe`, `POST /admin/insects/families/{name}/redescribe`,
    `POST /admin/insects/genera/{name}/redescribe`; each redirects to `/insects/orders|families|genera/{name}` with
    flash attribute `redescribeNotice`.
  - Notice copy (exact):
    - success: `"Rewrote the description from the Encyclopedia of Life."`
    - refused: `"That description is not a placeholder, so it was left as it is."`
    - not written: `"The description could not be written, so the placeholder stays."`
  - Templates gain `@param boolean canRedescribe = false`, `@param String redescribeAction = ""`,
    `@param String redescribeNotice = ""`, passed to `@template.insects.redescribe(...)` placed directly under the
    `@template.components.description(...)` call. The form posts the CSRF token the way `family.jte` already reads
    it (`naturalistCsrfParam` / `naturalistCsrfToken` request attributes). Button label: `Redescribe`.
  - `InsectsController` sets `canRedescribe` when the request attribute `naturalistAdmin` is `Boolean.TRUE` and
    `RankDescriptionWriter.isPlaceholder(description)`; `redescribeAction` is the route above. The flash
    `redescribeNotice` reaches the model through Spring's redirect attributes; default `""`.

- [ ] **Step 1: Write the failing tests** (`@WebMvcTest` slice with `ConsoleSliceTemplates`, as the existing
  `InsectsCatalogWebMvcTest`; the admin flag set as a request attribute)

- `familyPage_forAnAdmin_onAPlaceholder_showsTheRedescribeButton`
- `familyPage_forANonAdmin_showsNoRedescribeButton`
- `familyPage_forAnAdmin_withRealText_showsNoRedescribeButton`
- `redescribe_family_redirectsToItsPageWithTheSuccessNotice` (command mock answers a description)
- `redescribe_refused_redirectsWithTheRefusedNotice` (mock throws `InvariantViolationException`)
- `redescribe_notWritten_redirectsWithTheNotWrittenNotice` (mock throws `DescriptionNotWrittenException`)
- one `orderPage_...showsTheRedescribeButton` and one `genusPage_...` to pin the other two templates

- [ ] **Step 2: Run and see them fail**

Run: `mvn -pl domains/insects/insects-console test -Dtest=InsectRedescribeWebMvcTest`
Expected: FAIL.

- [ ] **Step 3: Implement the controller, the template part, the three pages, and register the controller in `ADMIN_CONTROLLERS`**

- [ ] **Step 4: Run the console and app tests**

Run: `mvn -pl domains/insects/insects-console,apps/management-console -am install`
Expected: PASS, including `AdminOnlyMetricsTest` and `PackagedJarIT` (new template in an existing module: no
`gather-templates` change).

- [ ] **Step 5: Stage**

```bash
git add domains/insects/insects-console apps/management-console
```

---

### Task 9: Gate, then redescribe Vespidae for real

- [ ] **Step 1: Verify the changed modules and their dependents**

Run: `mvn verify -pl kernels/identification,kernels/authority,external-authorities/eol/eol-api,external-authorities/eol/eol-core,external-authorities/eol/eol-repository-rdbms,domains/insects/insects-core,domains/plants/plants-core,domains/arachnids/arachnids-core,domains/insects/insects-console -amd`
Expected: BUILD SUCCESS. (`kernels/authority` changed, so `-amd` is wide; run it in the background.)

- [ ] **Step 2: The architecture gate**

Run: `mvn install -DskipTests && mvn rewrite:run` (no `-q`, nothing after it). Review `git diff`, keep its fixes, fix
every `/*~~>*/` marker by hand, rerun `rewrite:run` only if you edited.

- [ ] **Step 3: Credential grep** (CLAUDE.md non-negotiables) returns nothing.

- [ ] **Step 4: Observability review** — dispatch `observability-reviewer` with `checkout`, `base: main` and the
  diff `pin`; fix every main-section finding; re-dispatch until `No findings`.

- [ ] **Step 5: Live check** — rebuild and restart the Docker stack per `docs/runbooks/local-stack.md`, sign in as
  the admin, open `/insects/families/vespidae`, press Redescribe. Expected: the notice
  `"Rewrote the description from the Encyclopedia of Life."`, four new descriptions that mention only lineage and
  TraitBank facts, the TraitBank citations under Citations, and no button on reload. Report the four texts to Pat.
