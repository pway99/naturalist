# Identification process, slice R1: citations owed. Implementation plan

> **On hold (Pat, 2026-12-20):** the stand-ins in test code come first, see
> [the review](../notes/2026-12-20-test-stand-ins-review.md). Task 5 must be rewritten before this plan is built: it extends
> `EcologyScriptedIdentificationCommand` with `delegateTo`, and that class is to be deleted instead.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** An identification stores the citations it owes before its ranks are saved, so neither a stop nor a failed
write can lose one.

**Architecture:** The identification domain gets its first repository: one `owed_citation` row per citation. The
pipeline stores the rows, has the organism domain save its ranks, then writes each citation to the library and deletes
its row. A scheduled `IdentificationCommand.resume()` takes rows older than 10 minutes: it writes those whose rank is
catalogued and deletes those whose rank was never saved.

**Tech Stack:** Java records, the kernel `Observer`, MyBatis on Postgres, Spring scheduling, JUnit 5 with AssertJ, Maven.

**Spec:** [2026-12-19-identification-process-design.md](2026-12-19-identification-process-design.md), the amendment of
2026-12-20, slice R1 only.

## Decisions made here

1. **One row per citation, and no landed rank on it.** Crossing off is deleting a row, so the repository stays simple.
   A row's own rank answers "was it saved?": one identification saves all its ranks in one transaction. If a rank was
   already catalogued and the save failed, its citation is still written; it is true of that rank either way.
2. **`prepare`'s result shows its `Catalogued`; `commit` returns nothing.** The pipeline needs the citations before the
   save, and one source for them is enough.
3. **A broken `Catalogued` is refused before the save.** Today it is only counted, because the ranks are already saved
   when it is seen. A citation that breaks its rules is still counted and left out, and the rank still lands.
4. **A failed save leaves its rows for `resume()`.** A save can fail after the database committed it, so the catalogue
   is asked, not the exception.
5. **Rows are inserted one at a time, with no transaction.** A stop halfway is a stop before the save.
6. **One end-to-end test adds new organisms, using only the test context** (Pat, 2026-12-20), in ecology-core, where the process begins: the real cores over the
   mock repositories, with test data for each organism type and for each unique constraint an identification can meet.

## Global Constraints

- No transaction crosses a domain boundary. Each citation keeps its own library transaction.
- Which ranks are cited, citation names, notes and their order do not change.
- A citation that cannot be written stays owed and is tried again at every run; it is never dropped.
- Not in this slice: the stored reply (R2), background descriptions (R3), `*RankDescriber.cite`.
- Repositories stay simple: `OwedCitationRepository` adds one read and one delete to the inherited methods.
- `identification-repository-rdbms` depends only on identification-api, persistence and framework.
- `identification-api` may not depend on `library-api`. No `var`, no star imports. Argument checks go through
  `Observer`; a plain `requireNonNull` only in bean constructors. No `UUID.randomUUID()`.
- No observability review (on hold), but write the Observer checks. Never name a credential.
- Every Maven command takes `-Dmaven.repo.local=$PWD/temp/m2`; written `mvn` below. Never run the Kaname engine while
  Maven runs.
- **No commit until Pat says so.** The slice is one commit; a task ends at its green tests.

## Review Focus

- The app stops after the save, before any citation: `resume()` writes them all; before the save, it deletes the rows and
  cites nothing (Tasks 3 and 5).
- A sweep runs while an identification is still working: its rows are younger than 10 minutes and left alone (Task 3).
- The library is down for an hour: the rows stay, and the next run after it returns writes them (Task 3).
- An organism is identified a second time, or proposes a feature already stored: nothing is stored twice (Task 5).
- A row names a domain with no receiver, or cannot be read back as a valid citation: it is counted and kept, never taken
  for "not saved" and deleted (Task 3).

`ID` = `domains/identification`, package `com.naturalist.identification`, unless a path says otherwise.

---

### Task 0: Start from today's main

- [ ] **Step 1:** `main` is 23 commits ahead of this branch, with no commit of ours missing from it. Run
  `git merge --ff-only main`. Expected: fast-forward; the uncommitted `docs/plans` edits stay.
- [ ] **Step 2: Fill the private repository:** `mvn clean install -DskipTests`. Expected: BUILD SUCCESS.

### Task 1: The owed citation, its repository and its table

**Files**
- Create: `domains/identifiers/src/main/java/com/naturalist/identification/OwedCitationId.java`
- Create: `domains/identifiers-test/src/main/java/com/naturalist/identification/TestIdentificationIdentifiers.java`
- Create in `ID/identification-api`: `OwedCitation.java`, `OwedCitationRepository.java`, `RankRefCodec.java`;
  test `OwedCitationTest.java`
- Create module `ID/identification-repository-test`: `OwedCitationTestEntitySource`, `OwedCitationRepositoryMock`,
  `OwedCitationRepositoryTest`, `RankRefCodecMock`, `IdentificationEntityRefJson`,
  `src/main/resources/identification/owed-citations.json`, `TestOwedCitations` (names each row); tests `OwedCitationTestEntitySourceTest`,
  `OwedCitationRepositoryMockTest`, `RankRefCodecMockTest`
- Create module `ID/identification-repository-rdbms`: `OwedCitationDbo`, `OwedCitationMapper`,
  `OwedCitationEntityRepositoryRdbms`, `src/main/resources/schema/identification.sql`; tests
  `OwedCitationEntityRepositoryRdbmsIT`, `IdentificationSchemaDriftIT`
- Modify: `ID/pom.xml` (modules), root `pom.xml` (`dependencyManagement`, `${project.version}`)

**Model on:** `domains/photos` for both modules, poms included; ecology's pending request for the paged read
(`claimable`, `EcologyPages`), the codec (`ParticipantRefCodec`, `EcologyParticipantRefCodecMock`), the fixture mapper
(`EcologyEntityRefJson`) and an IT whose fixtures are inserted by the test; `CitationDbo` for a source's columns.

**Interfaces, produced:**

```java
public final class OwedCitationId extends EntityId        // of(UUID), create()

/** A citation an identification still has to write, stored before the save of the rank it cites. */
public record OwedCitation(OwedCitationId id, RankCitation citation, Instant owedSince)
        implements Entity<OwedCitationId>
// invariants: entityId(id), valueObject(citation), notNull(owedSince)

interface OwedCitationRepository extends EntityRepository<OwedCitationId, OwedCitation> {   // package-private
    /** Those owed strictly before {@code before}, oldest first, then by id. */
    Page<OwedCitation> owedBefore(Instant before, PageRequest request);
    /** Removes the row; an unknown id is a no-op. */
    void delete(OwedCitationId id);
}

public interface RankRefCodec {                           // the rules of ParticipantRefCodec, without supports
    String rankOf(EntityRef ref);                         // refuses a reference no registered domain owns
    @Nullable EntityRef resolve(String domain, String rank, String name);   // never throws; WARN and null
}
```

Table `owed_citation`, columns: `id UUID PRIMARY KEY`, `owed_since TIMESTAMPTZ NOT NULL`,
`rank_domain VARCHAR(64) NOT NULL`, `rank_kind VARCHAR(32) NOT NULL`, `rank_name VARCHAR(128) NOT NULL`,
`note TEXT NOT NULL`, `citation_name VARCHAR(200) NOT NULL`, `title TEXT NOT NULL`, `author TEXT`, `year INTEGER`,
`last_modified TIMESTAMPTZ`, `authority_source_id VARCHAR(64) NOT NULL`,
`authority_source_display_name VARCHAR(128) NOT NULL`, `authority_url TEXT NOT NULL`. Match the types `library.sql` gives
the same citation columns where they differ from these. Index `owed_citation_owed_since_idx (owed_since, id)`. No
foreign key: rank and citation belong to other domains.

- [ ] **Step 1: Write the failing tests.**
  - `OwedCitationTest`: a valid one is valid; a null id, citation or `owedSince` is refused by name.
  - `OwedCitationRepositoryTest extends EntityRepositoryTest<OwedCitationId, OwedCitation>`, with two known ids, plus:
    `owedBefore_nullBefore`, `owedBefore_nullRequest`, `owedBefore_nothingThatOld_isEmpty`,
    `owedBefore_isStrict_andOldestFirst` (insert rows at `T-2`, `T-1` and `T`; asking before `T` gives the first two in
    that order), `owedBefore_pages`, `delete_nullId`, `delete_unknownId_isANoOp`, `delete_removesOnlyThatRow`,
    `insert_readsBackTheWholeSource` (author, year and `lastModified` set, then all null).
- [ ] **Step 2:** `mvn verify -pl domains/identification/identification-repository-test -am`. Expected: does not compile.
- [ ] **Step 3: Write the api types, the in-memory half and its fixtures.** Four rows: one for a catalogued
  insect rank, one for a plant rank, one for an arachnid rank, and one whose citation the library's fixtures already hold
  for that rank (the unique citation and subject). `owedSince` is in the year 2125: the in-memory app tests run `resume()` at
  startup and must never take a fixture. Say so in the source's Javadoc. `RankRefCodecMock` is a `@MockDomainService` over insects, plants and arachnids.
- [ ] **Step 4:** The same command. Expected: BUILD SUCCESS.
- [ ] **Step 5: Write the RDBMS half.** `OwedCitationEntityRepositoryRdbms(OwedCitationMapper, RankRefCodec)`, a
  `@DomainService`. A row whose rank does not resolve is read with a null rank and handed on (J4). The IT inserts the
  fixtures itself in `@BeforeEach` and rolls back, as ecology's pending request does: the standing database holds none.
- [ ] **Step 6:** `mvn verify -pl domains/identification/identification-repository-rdbms -am -DskipITs`. Expected: BUILD
  SUCCESS. The ITs need the table, which Task 4 adds to the test database.

### Task 2: The receiver port: citations before the save, and which ranks are held

**Files**
- Create: `ID/identification-api/.../PreparedCatalogue.java`
- Modify: `IdentificationReceiver.java`, `Catalogued.java` (Javadoc); `IdentificationCommandImpl.java` (`create`,
  `handOff`, `observed`)
- Modify: the three `*IdentificationReceiver.java`; `CatalogIdentification`, `PlantCatalogIdentification`,
  `ArachnidCatalogIdentification`
- Test: `IdentificationReceiverMock`, `IdentificationCommandImplTest`, the three `*IdentificationReceiverTest`

**Interfaces, produced:**

```java
/** A receiver's prepared catalogue write: what it will land on and cite, known before anything is saved. */
public interface PreparedCatalogue { Catalogued outcome(); }

public interface IdentificationReceiver<P extends PreparedCatalogue> {
    void commit(P prepared);                    // was: Catalogued commit(P)
    /** Those of {@code ranks}, all of this receiver's domain, that its catalogue holds: one read per kind of rank. */
    Set<EntityRef> held(Set<EntityRef> ranks);
    // everything else unchanged
}
```

- [ ] **Step 1: Write the failing tests.**
  - Each receiver: `held_answersOnlyTheCataloguedRanks` (a catalogued order, family, genus and species and one unknown of
    each in one call answers the four), `held_emptySet`, `held_nullRanks`, and `held_aRankOfAnotherDomain_isRefused`.
    Insects also: a subspecies is never held.
  - Each receiver: `prepared.outcome()` carries the landed rank and the citations that `commit` returned before. Change
    the existing `Catalogued kept = receiver.commit(...)` and `.commit(...).landed()` assertions to read it from the
    prepared write, keeping each test's subject and its `commit`.
  - `IdentificationCommandImplTest`: the four `nothingReturned…` and `noRankReturned…` tests become refusals. `identify`
    and `catalogue` throw `InvariantViolationException`, `committed()` is empty, nothing is cited and, for a photo, the
    staged copy is gone. The null-citations tests keep their result: WARN, and the rank stands.
- [ ] **Step 2:** `mvn test -pl domains/identification/identification-core -am`. Expected: does not compile.
- [ ] **Step 3: Change the port, the receivers and the pipeline.** `held` reads each kind with `findByNameSet`, all in one
  call, so the N+1 gate stays quiet. Each prepared record builds `outcome()` from the rank it lands on and its
  `citations`. In the pipeline `observed` now runs on `prepared.outcome()` before `commit`: a missing prepared write,
  outcome or landed rank throws; missing citations are read as none, at WARN.
- [ ] **Step 4:** `mvn verify -pl domains/identification/identification-api,domains/identification/identification-core,domains/insects/insects-core,domains/plants/plants-core,domains/arachnids/arachnids-core -am`.
  Expected: BUILD SUCCESS.

### Task 3: Store, save, write, cross off, resume

**Files**
- Create: `ID/identification-core/.../OwedCitations.java`; test `OwedCitationsTest.java`
- Modify: `IdentificationCommand.java` (`resume`), `IdentificationCommandImpl.java`, `identification-core/pom.xml`
  (identification-repository-test, test scope), `identification-test-context/pom.xml` (the same, compile scope)
- Modify: `IdentificationTestContextInternal`; ecology-core's `EcologyScriptedIdentificationCommand`, the one stand-in of
  `IdentificationCommand`: its `resume` does nothing
- Test: `IdentificationCommandImplTest`, `IdentificationReceiverMock`

**Interfaces, produced:**

```java
/** Writes the citations an interrupted or failed run still owes. Safe to run at any time, and repeatedly. */
void resume();                                                           // IdentificationCommand

@DomainService
class OwedCitations {                                                    // package-private
    static final Duration STALE = Duration.ofMinutes(10);
    OwedCitations(OwedCitationRepository owed, LibraryCommand library, Clock clock)
    List<OwedCitation> owe(MethodObserver methodObserver, List<RankCitation> citations);
    void write(MethodObserver methodObserver, List<OwedCitation> owed);  // attribute, then delete, one by one
    void resume(List<IdentificationReceiver<?>> receivers);
}
IdentificationReceiverMock whenCommitted(Runnable action);               // the mock: runs inside commit, before it fails
```

`IdentificationCommandImpl` takes `OwedCitations` in place of `LibraryCommand`; its `attribute` goes.

- [ ] **Step 1: Write the failing pipeline tests** in `IdentificationCommandImplTest`:
  - `identify_citationsAreOwedBeforeTheSave`: inside `whenCommitted` the repository holds both citations and the library
    none; after the call it is the other way round.
  - `newPage_itsCitationsAndLinksAreOwedBeforeTheSave`: the same for a correction, the page and links included.
  - `cataloguedPage_itsLinksAreOwedThenWritten`: nothing is committed, the links are cited and no row is left.
  - `identify_commitFails_leavesTheCitationsOwed`: nothing is cited and the rows are still there.
  - `identify_owingFails_savesNothing`: a repository that fails its insert leaves `committed()` empty, and the failure
    reaches the caller.
  - `identify_anInvalidCitation_leftOut_andTheRankStands`: replaces the two tests of a blank title and of a missing
    citation. Counted at WARN as `handOff.rankCitation`, the other one cited, and no row left.
- [ ] **Step 2: Write the failing `OwedCitationsTest`.** Rows are inserted with an `owedSince` relative to the test's fixed
  clock; a library that fails is staged with a `Proxy`, as `commandPlacing` stages a failing placement.
  - `write_attributesAndCrossesOff`
  - `write_oneFails_itStaysOwed_theOthersAreWritten`: counted under `citationAttribute`
  - `write_crossingOffFails_theNextRunWritesItAgain_once`: the library holds one association
  - `resume_rankHeld_writesAndCrossesOff`
  - `resume_rankNotHeld_deletesAndCitesNothing`
  - `resume_youngerThanTenMinutes_leftAlone`: a row exactly 10 minutes old is left too
  - `resume_libraryFails_rowsStay_andTheNextRunWritesThem`
  - `resume_noReceiverForTheDomain_rowStays`: counted at WARN as `receiverOfRank`
  - `resume_invalidRow_rowStays`: counted at WARN as `owedCitation`
  - `resume_aReceiverFailsToAnswer_itsRowsStay_theOtherDomainsAreWritten`
  - `resume_moreThanOnePage_takesThemAll`
- [ ] **Step 3:** `mvn test -pl domains/identification/identification-core -am`. Expected: does not compile.
- [ ] **Step 4: Write `OwedCitations`.**
  - `owe` leaves out each citation that breaks its rules (WARN, `rankCitation`), inserts the rest and returns them in
    order. An insert that fails propagates.
  - `write` moves `attribute`'s loop here, with its `@SuppressRepeatedSelect` and the reason reworded for this class.
    A failed attribution is noticed as `citationAttribute` and a failed delete as `owedCitationDelete`, both `SWALLOWED`.
  - `resume` reads every stale row before it writes or deletes any, since deleting shifts the pages. It groups the rows by
    `rank().domain().value()`, asks that domain's receiver `held` once, writes the rows it holds and deletes the rest,
    counting each deletion at INFO as `rankSaved`. A `held` that throws is noticed as `ranksHeld` (`SWALLOWED`) and its
    rows stay.
- [ ] **Step 5: Use it in the pipeline.** In both paths the order is: prepare, check the outcome, build the links (a
  correction), `owe`, `commit`, `write`. A rank already catalogued skips prepare and commit. In `handOff`, `owe` is
  inside the `try`, so its failure deletes the staged photo, and `write` comes after the photo is deleted, as today.
  `IdentificationCommandImpl.resume()` hands its receivers to `OwedCitations.resume`.
- [ ] **Step 6:** `mvn verify -pl domains/identification/identification-core,domains/identification/identification-test-context,domains/ecology/ecology-core,domains/ecology/ecology-test-context -am`.
  Expected: BUILD SUCCESS.

### Task 4: The app, the databases and the job

**Files**
- Create in `apps/management-console/src/main/java/com/naturalist/console/identification/`: `OwedCitationJobs.java`,
  `RankRefCodecAdapter.java`, `OwedCitationConfiguration.java`; tests beside them, as for ecology's three
- Modify: `apps/management-console/pom.xml`: identification-repository-rdbms (as photos'), identification-repository-test
  (test scope) and a `classpathDependencyExcludes` line for the rdbms jar
- Create in `apps/test-db-seeder`: `IdentificationSeeding.java` (schema only, no rows); test
  `AddOwedCitationsMigrationIT.java`
- Modify: `TestDbSeeder` (the `identification` name in the run, the Javadoc and the set that skips the catalog rebuild),
  `DeploymentDbInitializer.SCHEMAS` (`"identification"` after `"ecology"`), `apps/test-db-seeder/pom.xml`
- Create: `deploy/migrations/2026-12-20-add-owed-citation.sql`
- Modify: `docs/runbooks/local-stack.md`

- [ ] **Step 1: Write the failing tests.** `OwedCitationJobsTest`: `resumeRunsAtStartupAndOnSchedule`,
  `jobFailureIsNoticed`. `RankRefCodecAdapterTest`: both methods pass through to the `EntityRefResolver`.
  `AddOwedCitationsMigrationIT`: the script builds what `identification.sql` defines, and refuses a second run, as
  `PendingIdentificationMigrationIT` checks its own.
- [ ] **Step 2: Write the job and the wiring.** `@Scheduled(fixedDelayString =
  "${naturalist.identification.cite-owed-ms:300000}")`, the same initial delay, and once on `ApplicationReadyEvent`. A
  failure is noticed as `resumeCommand` (`SWALLOWED`). The codec bean is
  `@ConditionalOnMissingClass("com.naturalist.identification.RankRefCodecMock")`, as ecology's is.
- [ ] **Step 3: Write the migration and its runbook section,** "Adding the citations owed (one-off)", in the form of
  "Adding the sensors". The script refuses when `owed_citation` exists. It must run before a build with this slice is
  deployed: `db-init` refuses to start without the table.
- [ ] **Step 4: Add the table to the standing test database:** run `TestDbSeeder` with the single argument
  `identification`. It creates `owed_citation` and touches no other table. The database is shared: from here until this
  slice is merged, `DeploymentSchemaDriftIT` fails in every checkout without it (`unexpected owed_citation…`). **Ask Pat
  before this step**, and say to expect that.
- [ ] **Step 5:** `mvn verify -pl domains/identification/identification-repository-rdbms,apps/test-db-seeder,apps/management-console -am`.
  Expected: BUILD SUCCESS, the ITs and `MockPersistenceWiringTest` included.

### Task 5: A new organism, end to end, on the test context

Only the test context: the real cores and receivers over the mock repositories, assembled by `TestGraph`. No Spring and
no Postgres. `NaturalistTestExtension` gives every test its own graph and its own database, so tests share no rows, and
the N+1 gate watches the whole flow.

**Files**
- Create: `domains/ecology/ecology-core/src/test/java/com/naturalist/ecology/journal/EcologyIdentifyNewOrganismTest.java`.
  The process begins in ecology-core, where `JournalCommand` takes the photo and the worker identifies it. Not in a
  console: consoles are presentation only and may be replaced (Pat, 2026-12-20). No module the test needs depends on
  ecology, so there is no cycle.
- Modify: `domains/ecology/ecology-core/pom.xml`, test scope only: identification-test-context, the three organism cores
  with their test-jars and repository-test modules, and the test contexts those need (eol, library, usage, clades,
  language-model)
- Modify: `EcologyTestContextInternal`: provide `EcologyScriptedIdentificationCommand` by its own type, and
  `IdentificationCommand` as that same instance. `EcologyScriptedIdentificationCommand`: `delegateTo`
- Modify: `EcologyIdentificationWorkerTest`, `EcologyIdentificationWorkerChargedSettleTest`, `EcologyIdentifiedSightingTest`,
  `EcologyPendingIdentificationCommandImplTest`: take the scripted command with `@Wired` in place of `@Fake`. With
  identification's test context on the classpath the graph refuses a fake of its command. No assertion changes.
- Modify: `IdentificationTestContextInternal`: `receivers` becomes public; provide `IdentificationCommandImpl` by its own
  type, and `IdentificationCommand` as that same instance
- Modify: `InsectsTestContextInternal`, `PlantsTestContextInternal`, `ArachnidsTestContextInternal`: a public way to name the
  package-private receiver
- Modify in `external-services/language-model/language-model-mock`: `CataloguedSighting` (a last component
  `List<String> features`, empty when the JSON leaves it out), `VisionServiceMock.catalogued` (puts them in the reply when
  there are any), `catalogued-sightings.json`, `TestVisionIdentifiers`
- Modify: `PlantEcologicalRoleTestEntitySource`: the unique constraint its table has (`plant_rank, plant_name`) and the
  source lacks. It was the only one missing in the insects, plants, arachnids and library sources. Give it a refusal test.
- Test: `VisionServiceMockTest`, `CataloguedSightingTestEntitySourceTest`; `CataloguedSightingPlacementTest` holds each new
  sighting to its EOL page without a change

**Interfaces, produced:**

```java
/** The class of this domain's receiver, for a test that hands the real ones to IdentificationTestContextInternal. */
public static Class<? extends IdentificationReceiver<?>> receiverType()     // each organism's TestContextInternal
/** The class of the real command, for a test whose own context answers IdentificationCommand with a script. */
public static Class<? extends IdentificationCommand> commandType()          // IdentificationTestContextInternal
/** Every later call, identify, catalogue and resume alike, is passed to {@code real} and still counted. */
public void delegateTo(IdentificationCommand real)                          // EcologyScriptedIdentificationCommand
```

The test gets the three receivers from the graph, passes them to `IdentificationTestContextInternal.receivers`, then gets
the real command and hands it to `delegateTo`. Several contexts provide `Clock`, `ImageStore`, `Resilience` and
`DomainEvents`, so the test declares its own with `@Fake`: a fixed clock, `ImageStoreMock`, `Resilience.noOp()`, and
events that are kept and not delivered, so the request is worked once, by the test, on its own thread.

**The data**

| Organism | EOL page | What the catalogue holds | What it proves |
|---|---|---|---|
| Stagmomantis carolina (new sighting) | 613537 | nothing, not even the order | an insect with every rank new |
| Apis cerana (new sighting) | 2754886 | order, family, genus | only the species is added |
| Quercus agrifolia | 1151806 | nothing | a plant with every rank new |
| Misumena vatia | 1253632 | order, family | an arachnid with a new genus and species |
| Stagmomantis californica (new sighting) | 396549 | nothing | two proposed features that are one stored feature |

Only insects keep features from an identification. Carolina proposes `Incomplete metamorphosis` (stored in lower case, on
other orders), `raptorial forelegs` and `Raptorial forelegs`. Californica proposes two wordings close enough to the
stored `scaled wings` for the feature search to offer it, and the test's follow-up reply resolves both to it.

**The unique constraints covered**, each declared by its source: a rank's name (the key), a rank's EOL page, a feature's
value, a feature on a rank, a citation's name (the key), and a citation on a subject. `TestEntitySource.insert` refuses a
second row; `save` merges it into the stored one, as the Postgres repositories now do. So a wrong save shows as a changed
row, not as an exception: **compare the stored rows, ids and ordinals included, not only their number.**

- [ ] **Step 1: Write the failing mock tests.** `identify_sightingWithFeatures_repliesWithThem` and
  `identify_sightingWithoutFeatures_generatesThem` in `VisionServiceMockTest`.
- [ ] **Step 2: Add the component, the three sightings and the missing constraint.** Run
  `mvn verify -pl external-services/language-model/language-model-mock,external-services/language-model/language-model-test-context,domains/plants/plants-repository-test -am`.
  Expected: BUILD SUCCESS.
- [ ] **Step 3: Write `EcologyIdentifyNewOrganismTest`.** Each identification runs the whole process: submit the photo with
  `JournalCommand.SightingCommand.recordIdentified`, then `EcologyIdentificationWorker.work` with the id it answers. The
  rows are read from the test entity sources.
  - `newOrganism_itsRanksAndCitationsAreStored`, parameterized over the first four rows of the table: the landed rank is
    the species; exactly the ranks the catalogue lacked are added, each under its parent; every citation is on its
    subject; no row is owed beyond the fixtures; the naturalist's sighting shows the species and the request is settled.
  - `theSameOrganismAgain_changesNothing`, parameterized over the same four: the second identification lands on the same
    rank, and every rank, feature, assignment, citation and association is the row it was. Only a sighting is added.
  - `aFeatureTheCatalogueHolds_isReused_andARepeatIsAssignedOnce` (Carolina): one new feature, two assignments.
  - `featuresProposedAgainInAnotherOrder_leaveTheAssignmentsAsTheyWere` (Carolina): the second reply, set with
    `answerWhen`, reverses the features; ids and ordinals are the first ones.
  - `twoProposalsResolvedToOneFeature_areAssignedOnce` (Californica): no new feature for them, one assignment, at the
    ordinal of the first.
  - `interrupted_resumeWritesTheCitations`, parameterized over the insect, plant and arachnid rows of
    `TestOwedCitations`: the test sets `owedSince` an hour before its clock; after `resume()` the citation is on its rank
    and the row is gone.
  - `interrupted_theLibraryAlreadyHoldsTheCitation_resumeAddsNoSecond`: the fourth row; one association, no row left.
  - `interrupted_theRankWasNeverSaved_resumeDropsTheRow`: a row for a rank of no catalogue; nothing cited.
- [ ] **Step 4:** `mvn verify -pl domains/ecology/ecology-core -am`. Expected: BUILD SUCCESS, with every other ecology-core
  test still green on the larger test classpath. A failure in the new test is a defect in the pipeline or a receiver: fix that, never the data.
- [ ] **Step 5: Prove the test catches the feature assignment bug.** In a scratch edit, make
  `InsectIdentificationReceiver.resolveFeatures` ignore what the rank `carried`:
  `featuresProposedAgainInAnotherOrder_…` must fail. Then ignore `assignedHere`: `twoProposalsResolvedToOneFeature_…`
  must fail. If either passes, the merge hid it: strengthen its assertion. Undo the scratch edits by hand.

### Task 6: Documents and the gate

**Files:** `domains/identification/CLAUDE.md`, the root `CLAUDE.md`, the insects, plants and arachnids `CLAUDE.md` where
they say what `commit` returns, `docs/plans/README.md`, the design document

- [ ] **Step 1: Update the documents.**
  - `external-services/language-model/README.md`: a sighting may name its features.
  - `domains/ecology/CLAUDE.md`: the scripted command can pass its calls to the real one.
  - `domains/identification/CLAUDE.md`: the modules, the order (owe, commit, write), what `resume()` does, and the failure
    contract.
  - Root `CLAUDE.md`: the module layout, ecology-core's new test dependencies, the DAG rows for identification-repository-test (→ identification-api,
    insects-api, plants-api, arachnids-api, framework-test, identifiers-test) and identification-repository-rdbms
    (→ identification-api), and `authority` in identification's rule-1 list.
  - The design: R1 shipped, and decision 1 above in place of "the landed rank". The README row: slices 1 and R1 shipped.
- [ ] **Step 2: The gate**, over every changed module:
  - `mvn clean install -pl <changed> -amd`. Expected: BUILD SUCCESS, no failed test.
  - `mvn rewrite:run -pl <changed>`. Expected: BUILD SUCCESS; review `git diff`; no `/*~~` marker left.
  - The credential grep and the version grep from the root `CLAUDE.md`. Expected: nothing new.
- [ ] **Step 3: Stop and report to Pat.** No commit, merge or push without a yes.
