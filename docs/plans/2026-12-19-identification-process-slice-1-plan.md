# Identification process, slice 1: cite after the save. Implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An identification writes its citations only after its ranks are saved, so a failed save leaves none behind.

**Architecture:** A receiver's `prepare` builds citations and writes none; `commit` saves and hands them back in a
`Catalogued`; `IdentificationCommandImpl` attributes them in one loop, for photos and corrections alike. Task 1 changes
the port and the pipeline while the receivers still write their own; Tasks 2 to 4 move one domain each.

**Tech Stack:** Java records, the kernel `Observer`, JUnit 5 with AssertJ, Maven.

**Spec:** [2026-12-19-identification-process-design.md](2026-12-19-identification-process-design.md), slice 1 only.

## Global Constraints

- `prepare` and `commit` stay. One `catalogue` call is slice 10; the domains' own commands are slices 7 to 9.
- Citation names, notes and which ranks are cited do not change. Notes, verbatim: insects `Identified via vision`;
  plants and arachnids `Placed by the Encyclopedia of Life`; facts `A TraitBank fact its description uses`;
  corrections `Cited by a naturalist's correction`.
- Each citation is attributed in its own library transaction; one that fails is noticed (`SWALLOWED`), the rest go on.
- `identification-api` may not depend on `library-api`. No `var`, no star imports. Argument checks go through `Observer`.
- `*RankDescriber.cite` stays: the background descriptions still use it.
- No observability review (on hold), but write the Observer checks.
- Every Maven command takes `-Dmaven.repo.local=$PWD/temp/m2`; written `mvn` below. Never run the Kaname engine
  while Maven runs.
- **No commit until Pat says so.** The slice is one commit; a task ends at its green tests.

## Review Focus

- The rank was cited by an earlier identification: it is returned again and the library keeps one copy (Task 2).
- The save fails after citations were built: the library holds none (Task 1).
- The library refuses one citation: the others are written and the naturalist still gets the rank (Task 1).
- A TraitBank fact has a citation that breaks its rules: it is left out and the rank still saves (Tasks 2 to 4).
- EOL placed nothing: plants and arachnids cite nothing, insects only the model's suggested page (Tasks 2 to 4).

---

### Task 1: The port hands citations back and the pipeline writes them

**Files** (`ID` = `domains/identification`, package `com.naturalist.identification`)
- Create: `ID/identification-api/src/main/java/.../RankCitation.java`, `Catalogued.java`
- Modify: `ID/identification-api/src/main/java/.../IdentificationReceiver.java` (`commit`, and its Javadoc)
- Modify: `ID/identification-core/src/main/java/.../IdentificationCommandImpl.java` (`catalogue`, `create`, `cite`, `handOff`)
- Modify: the three `*IdentificationReceiver.java` (return type only) and their tests
- Test: `IdentificationTypesTest`, `IdentificationReceiverMock`, `IdentificationCommandImplTest`

**Interfaces, produced:**

```java
public record RankCitation(EntityRef rank, OnlineSource source, String note) implements ValueObject
// invariants: valueObject(rank), namedEntity(source), notBlank(note)
public record Catalogued(EntityRef landed, List<RankCitation> citations) implements ValueObject
// invariants: valueObject(landed), observableCollection(citations)
Catalogued commit(P prepared);                                       // IdentificationReceiver
IdentificationReceiverMock returnCitations(RankCitation... cited);   // the mock: commit returns these; none by default
```

- [x] **Step 1: Fill the private repository**, once per worktree: `mvn install -DskipTests`. Expected: BUILD SUCCESS.

- [x] **Step 2: Add the two records and change `commit`'s return type.** In `IdentificationTypesTest`, one test per
  record: a valid one has no violations, a blank note is refused, a null `citations` is refused.

- [x] **Step 3: Make everything compile with no change in behaviour.** Each receiver's `commit` returns
  `new Catalogued(<today's EntityRef>, List.of())`. Plants and arachnids each have a private nested record already named
  `Catalogued`; rename it `HeldRanks`. Callers take `.landed()`. The mock gets `returnCitations`.

- [x] **Step 4: Write the failing pipeline tests** in `IdentificationCommandImplTest`. `fact(name, title)` is a new
  helper: `new RankCitation(arachnids.ref(), Eol.citation(CitationName.of(name), EolPageId.of("1253632"), title, null,
  null, null), "a note")`.

```java
@Test
void identify_returnedCitations_areWrittenForTheirRanks() {
    arachnids.returnCitations(fact("eol-araneae-a", "A"), fact("eol-araneae-b", "B"));
    identify();
    assertThat(names(cited())).containsExactly("eol-araneae-a", "eol-araneae-b");
    assertThat(cited()).allSatisfy(a -> {
        assertThat(a.subject()).isEqualTo(arachnids.ref());
        assertThat(a.note()).isEqualTo("a note");
    });
}

@Test
void identify_aCitationTheLibraryRefuses_theOthersAreWritten_andTheRankStands() {
    arachnids.returnCitations(fact("eol-araneae-a", ""), fact("eol-araneae-b", "B"));
    assertThat(identify()).isInstanceOf(IdentificationOutcome.Received.class);
    assertThat(names(cited())).containsExactly("eol-araneae-b");
    assertThat(violations("handOff.citationAttribute", Level.ERROR)).hasSize(1);
    assertThat(store.held("identification")).isEmpty();
}
```

  Extend `identify_receiverCommitFails_deletesStagedPhoto`: call `arachnids.returnCitations(fact("eol-araneae-a", "A"))`
  first, and assert `cited()` is empty and `attributions()` is 0. Add
  `newPage_returnedCitations_areWrittenBeforeThePageAndTheLinks`: with the insects mock returning one citation
  `eol-fact-polistes-aurifer` for `insects.ref()`, `catalogue(PAT, links("985049"), true)` leaves `names(cited())`
  starting with `eol-fact-polistes-aurifer`, `eol-polistes-aurifer`, then the two link citations.

- [x] **Step 5: Run them.** `mvn test -pl domains/identification/identification-core -Dtest=IdentificationCommandImplTest`.
  Expected: the three tests that expect written citations fail; the commit-failure test passes already.

- [x] **Step 6: Implement in `IdentificationCommandImpl`.**
  - `private void attribute(MethodObserver methodObserver, List<RankCitation> citations)`: the one loop, with the
    `@SuppressRepeatedSelect` and the `citationAttribute` notice `cite` has today.
  - `private List<RankCitation> linkCitations(MethodObserver methodObserver, IdentificationReceiver<?> receiver,
    EntityRef landed, EolPlacement placement, CorrectionLinks links)`: the building half of `cite`, with its
    `citationBuild` notice and `CORRECTION_NOTE`. `cite` goes.
  - `create` returns `Catalogued`. `catalogue` attributes its citations, then the link citations, in one `attribute`
    call; a rank already catalogued has only the link citations.
  - `handOff` attributes after `commit` returned and the staged photo was deleted, outside its `try`: citing never
    fails an identification. Observe the returned `Catalogued` at `WARN` there and in `create`, never throwing: the
    ranks are saved.

- [x] **Step 7: Run the module and the three cores.** `mvn install -pl domains/identification/identification-api,domains/identification/identification-core,domains/insects/insects-core,domains/plants/plants-core,domains/arachnids/arachnids-core`.
  Expected: BUILD SUCCESS.

---

### Task 2: Insects

**Files**
- Move: `CatalogIdentification.java`, `IdentifiedRankEntity.java` and `CatalogIdentificationTest.java`, from
  `domains/insects/insects-api` to the same package in `domains/insects/insects-core` (`git mv`; no import changes)
- Modify: `InsectIdentificationReceiver.java`; Test: `InsectIdentificationReceiverTest`,
  `InsectCatalogIdentificationTransactionTest`, `CatalogIdentificationTest`

**Interfaces**
- Consumes: `RankCitation`, `Catalogued` (Task 1).
- Produces: `CatalogIdentification(..., Set<InsectRankName> ranksToDescribe, List<RankCitation> citations,
  Map<InsectRankName, EolPageId> parentPages)`: `citations` replaces `factCitations`, with the same
  `observableCollection` check. Both types stay public: `InsectsTestContext` returns the receiver typed by it.
- The receiver's constructor loses `LibraryCommand` and keeps `CitationQuery`, which `pageCitation` reads.

- [x] **Step 1: Move the three files** and run `mvn install -pl domains/insects/insects-api,domains/insects/insects-core`.
  Expected: BUILD SUCCESS.

- [x] **Step 2: Turn the citation tests to what the receiver returns.** Add `kept(receiver, answer)`, which is `keep`
  returning the `Catalogued`; `keep` returns its `landed()`. `citedFor` becomes
  `citedFor(Catalogued, EntityName)`: the name and address of each returned citation of that rank. The five
  `identify_…` citation tests keep their expected maps. Then:
  - `pageCitation_isTheCitationTheIdentificationPathWrites`: the returned sources contain `pageCitation(...)`.
  - `identify_persistsCitationAssociationWhenCitationAlreadyExists` becomes
    `identify_returnsACitationTheLibraryAlreadyHolds`: with `eol-stagmomantis-californica` inserted first, the returned
    citations still hold that name once. (Keeping one copy is tested by `CitationAttributionTransactionTest`.)
  - `pageSpecies_factsItsDescriptionStates_areCitedOnTheSpecies`: `commit(...).citations()` is not empty, each has rank
    `species` and note `InsectRankDescriber.FACT_NOTE`.

- [x] **Step 3: Add the new tests.**

```java
@Test
void identify_writesNoCitationItself() {
    Catalogued kept = kept(receiver(), placedByEol(MANTIS));
    assertThat(kept.citations()).hasSize(4).allSatisfy(c -> {
        assertThat(c.note()).isEqualTo("Identified via vision");
        assertThat(nte.get(CitationAssociationQuery.class).findBySubject(c.rank()).stream().toList()).isEmpty();
    });
}
```

  `pageSpecies_aFactCitationThatBreaksItsRules_isLeftOut_andTheRankIsSaved`: build `InsectRankDescriber` and the
  receiver by hand with an `EolRankSource` that gives page `985049` two facts' citations, one with the title `""` and
  one valid. `commit` returns only the valid one, and `query.species().getByName(AURIFER)` is present.

- [x] **Step 4: Run them.** `mvn test -pl domains/insects/insects-core -Dtest=InsectIdentificationReceiverTest`.
  Expected: the citation tests fail: nothing is returned, and the library holds the citations.

- [x] **Step 5: Implement.** `writeCitations` becomes
  `private static List<RankCitation> visionCitations(Map<InsectRankName, Set<AuthorityReference>> authorityRefs)`; one that
  throws while built is noticed as `citationBuild` (`SWALLOWED`) and left out. Both `prepare` methods pass their
  citations through `methodObserver.validState(Level.WARN, (s, c) -> s.valueObject(c, "citation"))` before building the
  aggregate; the page path wraps `written.citations()` with `InsectRankDescriber.FACT_NOTE`. `commit` runs the
  transaction, publishes, and returns `new Catalogued(ref, prepared.citations())`; it no longer calls `describer.cite`.

- [x] **Step 6: Run the domain.** `mvn install -pl domains/insects/insects-core,domains/insects/insects-test-context`.
  Expected: BUILD SUCCESS.

---

### Task 3: Plants

**Files:** Modify `PlantIdentificationReceiver.java`, `PlantCatalogIdentification.java` in
`domains/plants/plants-core`; Test: `PlantIdentificationReceiverTest`, `PlantCatalogIdentificationTransactionTest`.

**Interfaces**
- Consumes: Task 1's records.
- Produces: `PlantCatalogIdentification(..., Set<PlantRankName> toDescribe, List<RankCitation> citations)`, replacing
  `factCitations`. The short constructor that cites nothing stays if a test still uses it.
- The receiver's constructor loses `LibraryCommand`; the tests at lines 364 and 384 build it by hand.

- [x] **Step 1: Turn and add tests** in `PlantIdentificationReceiverTest`.
  - `pageCitation_isTheCitationTheIdentificationPathWrites`: the sources of `prepared.citations()` contain it.
  - `prepare_stepWithoutPageId_noCitation_counted`: names returned are exactly `eol-fagales-4072`,
    `eol-fagaceae-4197`, `eol-quercus-agrifolia-1151806`; the count is now `pageCitations.noPageId`, still 1.0.
  - `pageSpecies_takesHabitAndCycleFromOneCall`: `commit(...).citations()` is not empty, each for the species with
    `PlantRankDescriber.FACT_NOTE`, none named `eol-fagales-4072`; the library holds none before or after `commit`.
  - New `commit_placedAnswer_returnsItsCitations_andWritesNone`: with `oakPlacement("47119566")`, four citations, each
    with note `Placed by the Encyclopedia of Life`, and `findBySubject` is empty for every one.
  - New `prepare_notPlacedByEol_citesNothing`: with a null placement, `prepared.citations()` is empty.
  - New `pageSpecies_aFactCitationThatBreaksItsRules_isLeftOut_andTheRankIsSaved`: as in Task 2 step 3, through the
    receiver's own `EolRankSource`, for page `1151806`.

- [x] **Step 2: Run them.** `mvn test -pl domains/plants/plants-core -Dtest=PlantIdentificationReceiverTest`.
  Expected: they fail to compile on `citations()`; after adding the component with an empty list, they fail on it.

- [x] **Step 3: Implement.** `writeCitations` becomes
  `private static List<RankCitation> pageCitations(List<Rung> newRungs, Names names)`, with the same `noPageId` count and
  `citationBuild` notice. Filter, wrap and return as in Task 2 step 5, with `PlantRankDescriber.FACT_NOTE`.

- [x] **Step 4: Run the domain.** `mvn install -pl domains/plants/plants-core`. Expected: BUILD SUCCESS. Correct the
  comment in `PlantsCompoundReferences.java:115`, which names `InsectIdentificationReceiver.writeCitations`.

---

### Task 4: Arachnids

**Files:** Modify `ArachnidIdentificationReceiver.java`, `ArachnidCatalogIdentification.java` in
`domains/arachnids/arachnids-core`; Test: `ArachnidIdentificationReceiverTest`,
`ArachnidCatalogIdentificationTransactionTest`.

**Interfaces**
- Consumes: Task 1's records.
- Produces: `ArachnidCatalogIdentification(..., Set<ArachnidRankName> toDescribe, List<RankCitation> citations)`. The
  map by rank goes, since each `RankCitation` names its rank; so does `factCitationsListed`.
- The receiver's constructor loses `LibraryCommand`; the tests at lines 365, 386 and 633 build it by hand.

- [x] **Step 1: Turn and add tests.** The same set as Task 3 step 1, with these values:
  - `prepare_stepWithoutPageId_noCitation_counted`: names `eol-testomisidae-900000001` and
    `eol-misumena-vatia-900000003`; count `rankCitations.noPageId`, 1.0.
  - `pageSpecies_describedInline`: `commit(...).citations()` is exactly `fact` for `misumena-vatia` with
    `ArachnidRankDescriber.FACT_NOTE`; the library holds none.
  - New `prepare_familyDescribedForItsStrategy_returnsItsPageThenItsFacts`: the model names no strategy, the writer
    answers `AMBUSH`, and the source gives page `900000001` one fact. The family's citations are its page
    (`Placed by the Encyclopedia of Life`), then the fact (`ArachnidRankDescriber.FACT_NOTE`).
  - The invalid-citation test uses page `1253632`.
  - `aggregate_aRankWithNullCitations_isInvalid` becomes `aggregate_nullCitations_isInvalid`: null `citations` reports
    `.identification.citations`.

- [x] **Step 2: Run them.** `mvn test -pl domains/arachnids/arachnids-core -Dtest=ArachnidIdentificationReceiverTest`.
  Expected: FAIL, as in Task 3 step 2.

- [x] **Step 3: Implement.** `writeCitations` becomes `private static List<RankCitation> rankCitations(List<Rung> newRungs,
  Names names, Map<LinealRank, List<OnlineSource>> cited)`: for each rank its page, then its facts. The rest is Task 3
  step 3. The receiver's own `FACT_NOTE` goes; it uses `ArachnidRankDescriber.FACT_NOTE`.

- [x] **Step 4: Run the domain.** `mvn install -pl domains/arachnids/arachnids-core`. Expected: BUILD SUCCESS.

---

### Task 5: Documents and the gate

- [x] **Step 1: Correct the documents.**
  - `domains/identification/CLAUDE.md`: after **commit**, the pipeline writes the citations the receiver returned, each
    in its own transaction; a correction's facts come first, then the EOL page and the other links.
  - `domains/{insects,plants,arachnids}/CLAUDE.md`: the receiver builds citations and returns them from `commit`; the
    pipeline writes them. In insects, also: `CatalogIdentification` is in insects-core, and its entry no longer
    describes an image and an observation, which it has not carried for some time.
  - `CitationAttributionTransaction`'s Javadoc sends the reader to `InsectIdentificationReceiver` for where association
    ids are minted: this transaction mints them. Its other mention, for the slug, stays true. Root `CLAUDE.md`'s
    DAG states the new reason for `identification-core → library-api`; no dependency moves.

- [x] **Step 2: Nothing is left behind.**
  `git grep -nE 'writeCitations|factCitations|factCitationAttribute' -- '*.java' '*.md' ':!docs/plans'` prints nothing,
  and `git grep -n libraryCommand -- '*IdentificationReceiver.java'` prints nothing.

- [x] **Step 3: The whole gate**, in the background:
  `mvn verify -pl domains/identification/identification-api,domains/insects/insects-api,domains/insects/insects-core,domains/plants/plants-core,domains/arachnids/arachnids-core,domains/library/library-core -amd`.
  Expected: BUILD SUCCESS, management-console included.

- [x] **Step 4: Architecture recipes.** `mvn install -DskipTests`, then `mvn rewrite:run`, without `-q`. Keep the fixes
  it applies; resolve every `/*~~` marker by hand and run it again. Then run the credential and version greps from the
  root `CLAUDE.md`: nothing new.

- [x] **Step 5: Show Pat the diff and stop.** Commit only on an explicit yes, with the plan's checkboxes ticked.
