# Ecology's tests run on the real domains. Implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

> **On hold (Pat, 2026-12-20):** waits until the code has no existing findings from the observability reviewer. Written against
> main at `d57ff8487`. Before Task 1, check it again against the main of that day: the observer check names the tests count
> (`EcologyIdentificationWorker.*`, `sightingRecord`, `requestStillPresent`), the `catch` blocks and `settleCharged` in
> `EcologyIdentificationWorker`, and the list of tests that go.

**Goal:** Ecology's tests identify with the real `IdentificationCommand` and check participants against the real catalogue.
The scripted command, the made-up catalogues and the made-up relationship graph are deleted.

**Architecture:** `EcologyTestContextInternal` provides three things the app's composition root provides: the identification
command over the three real receivers, the catalogue over the four real contributions, and the relationship graph over the
three real relations. Everything below them is the real core over its mock repository. Only the outside world is stood in
for, by the mocks every test already shares: `VisionServiceMock`, `TextGenerationServiceMock` and `ImageStoreMock`.

**Tech Stack:** Java, JUnit, `TestGraph`, Maven. No production code changes.

**Spec:** [the review of stand-ins](../notes/2026-12-20-test-stand-ins-review.md), group 1. It comes before
[slice R1](2026-12-20-identification-process-slice-r1-plan.md).

## Global Constraints

- Faking an object is an anti-pattern (Pat, 2026-12-20). No new scripted, recording, anonymous or proxy implementation of an
  api contract, and no new `@Fake` of one.
- `src/main/java` of every production module stays untouched. If a real domain makes a test fail, report it: it is a
  finding, not something to work around.
- Never weaken an assertion to make it pass. An assertion changes only where this plan says the data behind it changed.
  Expected values are read from the domains' JSON data, never copied from a failing run.
- The N+1 gate now watches identification and the organism cores through these tests. A `RepeatedSelectException` is a
  real finding: stop and report it. No `@SuppressRepeatedSelect`.
- No `var`, no star imports, no version outside the root pom, no credential named. Chain Observer constraints.
- Builds use `-Dmaven.repo.local=<worktree>/temp/m2`. Long builds run in the background. No Kaname call during a build.
- No commit, merge or push without Pat's word. Builders stage only, and never restore a file outside their task.
- Observability review stays on hold.

## Out of scope

- `EcologyRecordingSharedPhotoReceivers`: the real receivers are in management-console (group 2, its own decision).
- Wrappers that fail, return invalid data or count calls in ecology's other tests (groups 3 to 5), and the recording journal
  command and query.

## Tests that go: approving this plan approves these

| Test | Why |
|---|---|
| `EcologyIdentificationWorkerTest.aCorrectionsRefusal_isAFaultAndFails` | `identify` never raises these refusals, so only a fake can. The worker's `case` stays: the switch must be exhaustive |
| `EcologyIdentificationWorkerTest.keptButTheWriteFails_failsNotRecordable_andIsNotIdentifiedAgain` | Needs a catalogue that throws. `keptButNotRecordableFails` reaches the same `catch` with real data and takes over the "not identified again" assertions |
| `EcologyIdentificationWorkerChargedSettleTest.unplaceable_settleFails_isCounted_andTheInterruptIsCleared` | Needs a repository that throws. The guard in `settleCharged` stays, untested |
| The `RATE_LIMITED` half of `rateLimitedOrBusy_…` | A real limiter refuses only under load. `BUSY` takes the same `case` and is tested for real; `IdentificationCommandImplTest` covers the limiter |

The other 21 of the worker's 24 tests stay, on the real command.

## Review Focus

1. **A test that passes because the model was never asked.** Each test that expects an identification also asserts
   `vision.requests()` has the size it expects.
2. **A hook that fires too early.** `ImageStoreMock.afterStore` and `beforeDelete` run on every store and delete, the test's own
   included. Set them after the waiting request is created.
3. **An outside port answered by the wrong context** on the larger test classpath. Ecology's context must be the graph's root.
4. **Other consoles.** insects-, plants-, arachnids- and identification-console take `ecology-test-context` and so get the larger
   classpath too.
5. **The catalogue is indexed once, when first asked for.** A rank created later is not in it, as in the app.

---

### Task 0: Start from main

- [ ] `git merge --ff-only main` (main is ahead; this branch has only uncommitted documents). If it refuses, stop and report.
- [ ] `mvn clean install -DskipTests -Dmaven.repo.local=<worktree>/temp/m2`. Expected: BUILD SUCCESS.
- [ ] Record the baseline: `mvn verify -pl domains/ecology/ecology-core,domains/ecology/ecology-console` and the number of tests in each.

### Task 1: The graph provides the real command, catalogue and relationship graph

**Files**
- Modify: `domains/ecology/ecology-core/pom.xml`, test scope: `insects-test-context`, `plants-test-context`, `chemistry-test-context`,
  `identification-test-context`, `language-model-test-context`, `usage-test-context`, `eol-test-context`, `library-test-context`,
  `arachnids-core` with its test-jar, and `arachnids-repository-test` (arachnids has no test-context module). None of them
  reaches ecology: checked over every pom, no cycle.
- Modify: `IdentificationTestContextInternal`, `InsectsTestContextInternal`, `PlantsTestContextInternal`,
  `ArachnidsTestContextInternal`, `EcologyTestContextInternal`
- Test: Create `domains/ecology/ecology-core/src/test/java/com/naturalist/ecology/journal/EcologyTestContextInternalTest.java`

**Interfaces, produced**

```java
/** This domain's receiver, package-private, named for a context of another domain that builds the real command. */
public static Class<? extends IdentificationReceiver<?>> receiverType()          // the three organism contexts

/** The real command over {@code graph}'s services and {@code receivers}. */
public IdentificationCommand command(TestGraph graph, List<IdentificationReceiver<?>> receivers)   // IdentificationTestContextInternal
```

The existing `IdentificationCommand` provision of `IdentificationTestContextInternal` calls `command(...)` too, so the
constructor call stays in one place. `receivers(List)` is unchanged.

`EcologyTestContextInternal` drops nothing yet except its `IdentificationCommand` provision, and provides:

- `IdentificationCommand`: `graph.context(IdentificationTestContextInternal.class).command(graph, …)` over the receivers of
  insects, arachnids and plants. The graph asks the requesting context first, so ecology's own provision answers although
  identification has a context.
- `Catalog`: `CatalogAssembly.from(List.of(…))` over `InsectsCatalogContribution`, `PlantsCatalogContribution`,
  `ArachnidsCatalogContribution` and `ChemistryCatalogContribution`, each from the graph, as the app gathers them.
- `RelationshipGraph`: over `InsectsRelations`, `PlantsRelations` and `ChemistryRelations` with `Resilience.noOp()`.

It provides no `Resilience` and no `ImageStore`: insects' context is the only provider of each, and a second one would make
them ambiguous for graphs without a root.

The graph refuses a fake of `IdentificationCommand` from here on, so this task and Task 2 are reviewed together.

- [ ] **Step 1: Write the failing test.** `EcologyTestContextInternalTest`, with `@Fake(ImageStore.class) ImageStoreMock`:
  - `catalogue_holdsTheRealOrganisms`: `findBySlug` is present for every ref of `EcologyFixtureRefs`, and for
    `aristolochic-acid-i`; it is empty for `asclepias-speciosa`.
  - `identify_aBee_landsInInsects`: `identify` with the target `the bee on the lavender` answers `Received`, landing on
    `EcologyFixtureRefs.HONEY_BEE`, with one vision request.
  - `identify_aSpider_landsInArachnids` (`the white spider on the goldenrod`) and `identify_anOak_landsInPlants`
    (`the oak behind the geranium bed`): the landing's domain.
  - `relationships_comeFromTheDomains`: the swallowtail and California pipevine are joined by `larva eats`.
- [ ] **Step 2:** Run it. Expected: FAIL, the graph finds no provider.
- [ ] **Step 3:** Change the poms and contexts as above.
- [ ] **Step 4:** Run `EcologyTestContextInternalTest`. Expected: PASS.

### Task 2: ecology-core's tests use them

**Files**
- Delete: `EcologyTestCatalog.java`, `EcologyIdentificationWorkerChargedSettleTest.java`
- Modify: `EcologyFixtureRefs` (ecology-repository-test), `EcologyIdentificationWorkerTest`, `EcologyIdentifiedSightingTest`,
  `EcologyPendingIdentificationCommandImplTest`, `EcologyPhotoReviewCommandImplTest`, `EcologyPhotoReviewQueryImplTest`,
  `EcologySightingCommandImplTest`, `EcologyStakeoutCommandImplTest`, `EcologyParticipantQueryImplTest`

**Data**
- White clover is in the real plants data, so it cannot be the uncatalogued plant. Add `EcologyFixtureRefs.SHOWY_MILKWEED`,
  `asclepias-speciosa`, a real plant the plants data does not hold, and use it where a test needs a plant the catalogue does not
  know. `WHITE_CLOVER` stays where a test only needs another plant. Every other fixture ref is in the real data.
- The pipevine swallowtail is not in EOL's test hierarchy. Where a test needs a second insect identified, use
  `Drosophila melanogaster` (EOL 733739, in both).

- [ ] **Step 1: Every test class.** Remove `@Fake Catalog`, and the scripted command with its `@Fake`. Take `@Wired VisionServiceMock vision`
  where a test asserts about the model. `identification.calls()` becomes `vision.requests()`.
- [ ] **Step 2: `EcologyParticipantQueryImplTest`.** The made-up catalogue and the anonymous codec go.
  - Capped search: `search("bee", 2)`, which the real data matches more than twice.
  - Every match with its rank: `search("pipevine", 10)` answers the swallowtail and California pipevine as `SPECIES`, Battus and
    Aristolochia as `GENUS` and Aristolochiaceae as `FAMILY`: two domains and three ranks, and neither pipevine garden program.
  - `search_leavesOutADomainTheJournalCannotStore` replaces the codec test: `catalog.search("aristoloch")` holds an
    aristolochic acid, and `participants.search("aristoloch", 10)` holds plants only.
  - The `ancestors` tests keep their receivers and use refs of the real data.
- [ ] **Step 3: `EcologyIdentificationWorkerTest`.** `waiting(...)` asks for `the bee on the lavender`. A private
  `reply(...)` builds the model's JSON where a test needs an exact answer.

  | Test | How the real command gets there |
  |---|---|
  | `received_recordsTheSighting…` | A bee reply with confidence 0.9 and the evidence the test compares. The metadata reaches the model: the prompt of `vision.requests()` contains `on the flower head`; `observedOn` is asserted on the sighting, as now |
  | `received_correctingASighting…` | A `Drosophila melanogaster` reply |
  | `keptButNotRecordableFails` | Unchanged, plus: not claimable an hour later; `work` again leaves one vision request; `sightingRecord` counted once, swallowed |
  | `notKept_settlesWithTheAnswer` | A bird (`Aves`, `Suliformes`): `NO_RECEIVER`. The lineage is EOL's 32 steps, `Life` to `Suliformes`; assert the first, `Aves` and the last |
  | `notKept_modelNote…`, `submittedRequest…` | A `NOT_FOUND` reply with the note |
  | `revealsAddress…` | A bee reply with `revealsAddress` and `addressSeen`. The answer now also holds the model's names. The waiting photo is among `store.deleted()`, beside identification's own staged copy |
  | `unplaceable_isNotKept` | `Arachnida` with the order `Suliformes`: EOL and the model disagree |
  | `budgetExhausted…` | The global daily `UsageCounter` set to 0 through `UsageCounterTestEntitySource`. `DAILY`, and a reset after now |
  | `busy_releasesTheClaim…` | `store.failNextStore(new BulkheadFullException("full", "image.store.write"))` after `waiting` |
  | `timeout_failsTimedOut` | `store.failNextStore` with an `IllegalStateException` caused by a `TimeoutException`, what the resilience adapter throws |
  | `unusablePhoto…` | `store.failNextStore(new ImageRefusedException(…))`, then `vision.unreadable()` |
  | `anyOtherFailure…` | `vision.unavailable()` |
  | `discardedWhileTheModelWorks_…` (both) | `store.afterStore(() -> repository.delete(request.id()))`: it runs when identification stages its copy, after the claim. Compare sightings and the sightings' photos, not every stored file |
  | `keptButTheCorrectedSightingIsGone_fails` | The bee on the lavender, as `waiting` asks |
  | `storedPhotoGone…`, `claimedRowIsNotWorkedTwice` | No reply needed: `vision.requests()` is empty |
  | `close_interrupts…`, `close_startsNoQueuedRequest…` | The same latches, in `store.afterStore`, set after the requests are created and before they are published. "Reached the model" becomes two `store identification` calls |
  | `unplaceable_isSettledNotKept_andTheInterruptIsCleared` (moved here) | The unplaceable reply, and `store.beforeDelete(() -> Thread.currentThread().interrupt())` |

- [ ] **Step 4:** Delete the two files and the tests of the table "Tests that go". Delete `FailingCatalog`.
- [ ] **Step 5:** `mvn verify -pl domains/ecology/ecology-repository-test,domains/ecology/ecology-core -am`. Expected: BUILD SUCCESS. The test
  count falls by exactly the deletions and rises by the new tests; report both numbers.
- [ ] **Step 6: Prove the worker tests still bite.** In scratch edits of `EcologyIdentificationWorker`, undone by hand: skip
  `releaseClaim` for `BUSY`; skip `Thread.interrupted()` for `UNPLACEABLE`; skip `refused("requestStillPresent")` in `settle`. One test
  must fail for each. If clearing the interrupt fails none, report it: the mock repository may not notice an interrupted thread.

### Task 3: The shared ecology context, and every console that takes it

**Files**
- Delete: `EcologyScriptedIdentificationCommand.java`
- Modify: `domains/ecology/ecology-test-context/pom.xml` (the same modules as Task 1, compile scope, as its others are), `EcologyTestContext`
- Modify in ecology-console's tests: `JournalControllerTestConfig`, `JournalControllerCorrectWebMvcTest`, `JournalControllerIdentifyTest`,
  `JournalControllerPickerTest`, `JournalControllerDegradeTest`, `JournalControllerWebMvcTest`, `ZoneNetworkControllerWebMvcTest`
- Modify: `IdentificationControllerTestConfig` (identification-console)

**Interfaces, produced** on `EcologyTestContext`:

```java
public static EcologyTestContext create(NaturalistDatabase db, ImageStore imageStore)   // the catalog parameter goes
public IdentificationCommand identificationCommand()                                    // the real one
public VisionServiceMock vision()
public Catalog catalog()
public RelationshipGraph relationshipGraph()
```

`participantQuery(ParticipantRefCodec)` is deleted. `create` and `recordingJournalQuery` ask through
`graph.requestedFrom("com.naturalist.ecology.journal")`, so ecology's context is the root and chooses the clock and the events
where several contexts offer one.

- [ ] **Step 1: `JournalControllerTestConfig`.** `CATALOG` and `GRAPH` come from `ECOLOGY`. The contributions, the relations, the summaries and
  `BEE_POLLINATES_BORAGE` go. White clover becomes showy milkweed, here and in
  the tests that post it as an organism the catalogue does not hold.
- [ ] **Step 2: `JournalControllerCorrectWebMvcTest`.** Correcting by EOL page runs the real command.

  | Test | Real outcome to assert |
  |---|---|
  | `links_correctsToCataloguedRank` | The sighting moves to `polistes-aurifer`; insects now holds that species; the library cites the EOL page and the BugGuide page on it |
  | `links_toARankTheCatalogueDoesNotHoldYet…` | The same assertions; the real command creates the rank, and the catalogue, indexed before, does not hold it |
  | `withoutVisionAttribute_…`, renamed `withoutVision_toACataloguedPage_corrects` | EOL page 46947847, genus Battus, already in insects: the sighting moves, and no usage event is written |
  | `needsVision_showsMessage` | The aurifer page without vision is refused by the real command |
  | `rankNotIdentifiable_…` | EOL page 1331575, Heteroneura, an infraorder. The same sentence |
  | `receiverRefusal_…` | EOL's stored name for page 985049 updated to `Polistes aurïfer`, which no slug can hold |
  | `notAParticipant_…`, `anotherNaturalistsSighting_…`, `bothToAndLinks_…`, `badLinks_…`, `linksTypo_…` | Insects does not hold `polistes-aurifer`, and no usage event is written, in place of the call count |

  The other eight tests never reach the command and keep their assertions.

- [ ] **Step 3:** `JournalControllerIdentifyTest`: `calls()` becomes `vision().requests().size()`, compared before and after as now: the
  database resets for each test, but the model mock is shared by the class and keeps its requests. `JournalControllerPickerTest`: no codec; `apis-mellifera` answers
  insects, `aristolochic-acid-i` answers nothing.
- [ ] **Step 4: `ZoneNetworkControllerWebMvcTest`.** No domain has ever offered `pollinates`: only the made-up graph did. The real links are
  `larva eats` and `adult drinks nectar`.
  - `ownZone_…`: read the labels, the link and the "Not seen here yet" list from the real data.
  - `pair_…` splits in two: the bee and borage keep the kinds, dates and sightings; a new sighting of Patrick's with the swallowtail
    and California pipevine shows `larva eats` with the elementary description of `battus-philenor-larva` and not the university one.
  - `truncated_offersShowAll`: the total is recounted from the real data.
- [ ] **Step 5:** Delete the scripted command. `git grep EcologyScriptedIdentificationCommand -- '*.java'` answers nothing.
- [ ] **Step 6:** `mvn clean install -pl domains/ecology/ecology-core -amd -Dmaven.repo.local=<worktree>/temp/m2`. Expected: BUILD SUCCESS, the four other
  consoles and management-console included. "Provided by A, B" names a graph without a root: give that facade its own
  domain as the root, never a new fake.

### Task 4: Documents and the gate

- [ ] Root `CLAUDE.md`: the test dependencies of ecology-core and ecology-test-context, and identification-console's line, which says its
  tests take catalog-inmem.
- [ ] `domains/CLAUDE.md`, "Test Contexts": a test runs the real instance over its mock repository; a stand-in for an api contract is an
  anti-pattern, and a scenario only a fake can produce questions the test first (Pat, 2026-12-20).
- [ ] [The review](../notes/2026-12-20-test-stand-ins-review.md): group 1's ecology rows done, with the codec stand-ins and the 21 of 24 worker tests.
- [ ] Rewrite Task 5 of the [R1 plan](2026-12-20-identification-process-slice-r1-plan.md): the graph already provides the command, so `delegateTo`,
  `commandType` and the poms go. Lift its hold.
- [ ] Gate: `mvn clean install` on the changed modules with `-amd`, then `mvn rewrite:run` on the changed modules, without `-q`. No `/*~~` marker, and
  the credential and version greps of `CLAUDE.md` answer nothing.
- [ ] Report the build time of ecology-core's tests before and after: each test now loads four domains' data.
- [ ] One commit, on Pat's yes: `Ecology's tests run on the real identification, organisms and catalogue`.
