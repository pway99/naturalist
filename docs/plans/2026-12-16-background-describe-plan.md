# Background Rank Descriptions Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** New parent ranks in insects, plants and arachnids are saved with the placeholder and described on a background thread by the real text model; only the call that fills a new rank's required field stays on the request.

**Architecture:** The app wires `AnthropicTextGenerationService` under `naturalist.vision.provider`, bounded by the `textgeneration.enrichment` timeout. Each receiver publishes a per-domain `ValueObject` event naming its new placeholder ranks after `commit`; a per-domain `@DomainService` worker subscribed through `DomainEvents` (`InMemoryDomainEvents`, one daemon thread) calls a batched `DescriptionCommand.describe(Set<…RankName>)`. The insects Redescribe button publishes the same event.

**Tech Stack:** Java 25, Spring Boot 4, Maven, JUnit 5 + AssertJ, the kernel `DomainEvents`, `Resilience`, `Observer`.

**Spec:** `docs/plans/2026-12-16-background-describe-design.md`

## Global Constraints

- Worktree: `/Users/pat/dev/naturalist/.claude/worktrees/background-describe`, branch `feature/background-describe`. Every `mvn` command adds `-Dmaven.repo.local=/Users/pat/dev/naturalist/.claude/worktrees/background-describe/temp/m2`.
- Builders commit each task on the branch with the footer `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`. Never merge or push. Never `git checkout`/`git restore` a file outside your task.
- No `var`, no star imports; argument checks go through the Observer (`observer.arguments("m", i -> …).throwWhenInvalid()`), a lone check without `forMethod`; bean constructors keep `Objects.requireNonNull`.
- Batch every read: the N+1 gate (`RepeatedSelectException`) is fixed by batching, never suppressed.
- Event names: `InsectRanksToDescribe`, `PlantRanksToDescribe`, `ArachnidRanksToDescribe`, each `public record X(Set<…RankName> ranks) implements ValueObject` with `static X of(Set<…RankName> ranks)`, in its `<domain>-api` package root.
- Worker names: `InsectDescriptionWorker`, `PlantDescriptionWorker`, `ArachnidDescriptionWorker`, `@DomainService`, package-private, in each core; constructor `(DomainEvents events, <Domain>Command.DescriptionCommand descriptions)` subscribes. The worker does not catch: `Subscriptions` already notices a handler's failure (`handlerInvoke`, `Handling.SWALLOWED`).
- Command: `<Domain>Command.descriptions()` returns `DescriptionCommand` with exactly `void describe(Set<<Domain>RankName> ranks)`. Describable ranks: order, family, genus. A rank that is gone or no longer the placeholder is skipped, counted at INFO; a fallback keeps the placeholder and cites nothing, counted at WARN; nothing throws for those.
- The resilience strategy is `textgeneration.enrichment`, `TimeoutClass.UPLOAD`, `ResilienceConfig.MAX_UPLOAD_TIMEOUT`.
- Notice copy on the insects Redescribe button: `The description is being written: refresh in a moment.`
- The required-field call stays inline in `prepare`, and only when the rank is new and the vision model's answer lacks the field (plants species: growth habit or life cycle; arachnids family: hunting strategy). A rank that call describes keeps that description and is not queued.
- Before declaring the branch done: `mvn install -DskipTests && mvn rewrite:run` (no `-q`, no trailing command), fix every `/*~~>*/` marker, the credential grep from the root `CLAUDE.md`, and the observability reviewer.

## Review Focus

- An identification to a rank already catalogued: no text-generation call, no event published (tests in Tasks 2, 4, 5).
- An event naming a rank someone has since described by hand: the worker leaves the text alone (tests in Tasks 2, 4, 5).
- Two ranks of one identification (a new family and its new genus): one placement and one facts read describe both (N+1 gate in Tasks 2, 4, 5).
- The provider set to `none`: the app boots, the worker runs, the no-op refuses, the placeholder stays (Task 1's configuration test plus the command fallback tests).
- A double press of Redescribe: two events, the second skips the rank because it is no longer the placeholder (Task 3 controller test publishes once per press; Task 2's skip test covers the second delivery).

---

### Task 1: Wire the text generator and its timeout

The wiring is already in the worktree, uncommitted: `VisionConfiguration.textGenerationService(VisionProperties, SecretProvider, Resilience)`, `IdentificationConfiguration` without its no-op bean, `management-console/pom.xml` with `anthropic-text-generation`, `AnthropicTextGenerationService(config, secrets, resilience)` wrapping `client.messages().create` in `resilience.timeout(STRATEGY)`, `STRATEGY = "textgeneration.enrichment"`, and their tests.

**Files:**
- Modify: `apps/management-console/src/main/java/com/naturalist/console/resilience/ResilienceConfiguration.java` (a `TimeoutConfig textGenerationTimeout()` bean beside `visionIdentificationTimeout`, and its line in the class Javadoc's strategy list)
- Modify: `docs/resilience-policy.md` (Timeout classes table, `UPLOAD` row's "Use for": add "the one request-path text call that fills a new rank's required field (Pat, 2026-12-16)"; the background description calls share the strategy)
- Test: existing `VisionConfigurationTest`, `ResilienceComplianceTest`, `PackagedJarIT`

- [ ] **Step 1:** Run `mvn install -pl apps/management-console -am` and confirm `ResilienceComplianceTest` passes now that the adapter depends on the facade, and that the app context tests fail or pass only on the missing `textgeneration.enrichment` registration (the `ResilienceNameValidator` names it).
- [ ] **Step 2:** Add `TimeoutConfig textGenerationTimeout()` returning `new TimeoutConfig(AnthropicTextGenerationService.STRATEGY, ResilienceConfig.MAX_UPLOAD_TIMEOUT, TimeoutClass.UPLOAD)`; amend the policy row.
- [ ] **Step 3:** Run `mvn install -pl apps/management-console -am`. Expected: BUILD SUCCESS, `PackagedJarIT` 10 pass.
- [ ] **Step 4:** Commit the six wiring files, `ResilienceConfiguration.java`, `docs/resilience-policy.md`, and both design and plan docs.

### Task 2: Insects describes a set of ranks in the background

**Files:**
- Create: `domains/insects/insects-api/src/main/java/com/naturalist/insects/InsectRanksToDescribe.java`
- Create: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectDescriptionWorker.java`
- Modify: `InsectCommand.java` (`DescriptionCommand.describe(Set<InsectRankName>)` replaces `redescribe`), `InsectDescriptionCommandImpl.java`
- Delete: `RankNotCataloguedException.java`, `DescriptionNotAPlaceholderException.java`, `DescriptionNotWrittenException.java` (insects-api)
- Modify: `InsectsTestContextInternal.java` (provide `DomainEvents` as `DomainEvents.immediate()` if the graph has no single provider)
- Test: `InsectDescriptionCommandImplTest.java` (rewrite), create `InsectDescriptionWorkerTest.java`

**Interfaces:**
- Produces: `InsectRanksToDescribe.of(Set<InsectRankName>)`; `insectCommand.descriptions().describe(Set<InsectRankName>)`; the worker subscribed at construction.

- [ ] **Step 1: Failing tests** in `InsectDescriptionCommandImplTest` (fixtures already hold placeholder ranks such as family `vespidae`; use a scripted `TextGenerationService` fake as the existing test does):
  - `describe_writesEachPlaceholderRank_fromOnePlacementAndOneFactsRead`: a family and its genus, both placeholders → both descriptions replaced, the facts cited for each, no `RepeatedSelectException`.
  - `describe_writesTheRanksFeatures`: after describing a family, `insectQuery.features().findByRankName(family)` holds the writer's feature values in the writer's order.
  - `describe_leavesARealDescription_andCountsTheSkip`: a rank with real text keeps it; `counts.violations("InsectDescriptionCommandImpl.describe.isPlaceholder")` has one at INFO.
  - `describe_skipsARankNotCatalogued`: counted `rankCatalogued`, nothing written, no exception.
  - `describe_onFallback_keepsThePlaceholder_andCitesNothing`: the no-op generator → placeholder kept, no citation association added.
  - `describe_refusesANullSet_andASpecies`: `InvariantViolationException` for `null` and for a set holding an `InsectSpeciesName`.
- [ ] **Step 2:** Run `mvn test -pl domains/insects/insects-core -Dtest=InsectDescriptionCommandImplTest`. Expected: compile failure on `describe`.
- [ ] **Step 3: Implement** `describe(Set<InsectRankName> ranks)`: read the set with one `findByNameSet` per rank kind present; keep the placeholders; build one `EolProposedLineage` merging what the stored ranks hold (`INSECTA`, the order from an order or a family's `orderName`, the family from a family or a genus's `familyName`, the genus); one `describer.describe(map, lineage, null)`; per rank written: save the description, insert its features and their assignments to that rank as `InsectCatalogIdentificationTransaction` writes a new feature, then `describer.cite`. Delete the three exceptions and every reference.
- [ ] **Step 4:** Failing test `InsectDescriptionWorkerTest.anEvent_describesItsRanks`: with `DomainEvents.immediate()`, building the worker then publishing `InsectRanksToDescribe.of(Set.of(family))` replaces the family's placeholder. Implement the worker. Run both tests. Expected: PASS.
- [ ] **Step 5:** `mvn install -pl domains/insects/insects-api,domains/insects/insects-core -am`; fix every compile break the deletions cause in insects-core only (the console is Task 3). Commit.

### Task 3: Insects identification and the Redescribe button publish the event

**Files:**
- Modify: `domains/insects/insects-core/.../InsectIdentificationReceiver.java` (no describer call in `prepare`; publish in `commit`), `CatalogIdentification.java` (component `parentDescriptions` replaced by `Set<InsectRankName> parentsToDescribe`), `InsectCatalogIdentificationTransaction.java` (writes the placeholder for each new parent)
- Modify: `domains/insects/insects-console/.../InsectRedescribeController.java` (publish; drop the three catches and the `InvariantViolationException` catch), `InsectsControllerTestConfig.java`, `InsectRedescribeWebMvcTest.java`
- Test: `InsectIdentificationReceiverTest.java`, `InsectRedescribeWebMvcTest.java`

**Interfaces:**
- Consumes: `InsectRanksToDescribe` (Task 2); `DomainEvents`.

- [ ] **Step 1: Failing tests:**
  - `InsectIdentificationReceiverTest.newParents_areSavedAsPlaceholders_andPublishedOnce`: an answer with a new family and genus → both saved with `RankDescriptionWriter.FALLBACK_DESCRIPTION`; a recording `DomainEvents` received exactly one `InsectRanksToDescribe` naming both; the scripted text generator was never called.
  - `InsectIdentificationReceiverTest.catalogedParents_publishNothing`: an answer under catalogued ranks → no event, no text call.
  - `InsectRedescribeWebMvcTest.redescribe_publishesTheRank_andSaysItIsBeingWritten`: POST on `vespidae` → one event with `vespidae`, flash notice `The description is being written: refresh in a moment.`, redirect to the family page. Keep the existing not-found and not-a-placeholder cases (answered from the controller's own read).
- [ ] **Step 2:** Run them. Expected: FAIL.
- [ ] **Step 3: Implement.** Grep every `new CatalogIdentification(` repo-wide before changing its arity. The receiver takes `DomainEvents` in its constructor and publishes after `transaction.execute(prepared)` when `parentsToDescribe` is non-empty. Remove `describeNewParentRanks`' describer call but keep finding the new ranks.
- [ ] **Step 4:** `mvn install -pl domains/insects/insects-core,domains/insects/insects-console,apps/management-console -am`. Expected: BUILD SUCCESS. Commit.

### Task 4: Plants describes in the background

**Files:**
- Create: `domains/plants/plants-api/.../PlantRanksToDescribe.java`; `domains/plants/plants-core/.../PlantRankDescriber.java` (mirrors `InsectRankDescriber`: `Map<PlantRankName, DescribedRank> describe(Map<PlantRankName, String>, EolProposedLineage, @Nullable EolPlacement)` and `cite(PlantRankName, List<OnlineSource>)`, anchor `Archaeplastida` in the lineage's `kingdom`); `PlantDescriptionCommandImpl.java`; `PlantDescriptionWorker.java`
- Modify: `PlantCommand.java` (`descriptions()` + `DescriptionCommand`), `PlantCommandImpl` or wherever `PlantCommand` is assembled, `PlantOrder`/`PlantFamily`/`PlantGenus` (each gains `withDescription(Description)`), `PlantIdentificationReceiver.java` (drop step 4's loop; read EOL facts only when the required-field call runs; `descriptionOf` answers `FALLBACK_DESCRIPTION` for a rung with no written description; publish in `commit`), `PlantCatalogIdentification.java` (gains `Set<PlantRankName> toDescribe`), `PlantsTestContextInternal.java`
- Test: create `PlantDescriptionCommandImplTest.java`, `PlantDescriptionWorkerTest.java`; extend `PlantIdentificationReceiverTest.java`; `PlantOrderTest`/`PlantFamilyTest`/`PlantGenusTest` for `withDescription`

**Interfaces:**
- Produces: `plantCommand.descriptions().describe(Set<PlantRankName>)`, `PlantRanksToDescribe.of(…)`.

- [ ] **Step 1: Failing tests:** the six `describe_*` cases of Task 2 Step 1 for plants (no features case: plants keeps none); `PlantDescriptionWorkerTest.anEvent_describesItsRanks`; receiver tests `newParents_areSavedAsPlaceholders_andPublishedOnce`, `catalogedParents_publishNothing`, and `aSpeciesWithoutGrowthHabit_isDescribedInline_andNotQueued` (model block lacks `growthHabit` → one text call for the species, species not in the event, parents in it).
- [ ] **Step 2:** Run them. Expected: FAIL.
- [ ] **Step 3: Implement.** Grep every `new PlantCatalogIdentification(` repo-wide first. The receiver's inline required-field path keeps its current code.
- [ ] **Step 4:** `mvn install -pl domains/plants/plants-api,domains/plants/plants-core,apps/management-console -am`. Expected: BUILD SUCCESS. Commit.

### Task 5: Arachnids describes in the background

**Files:** the arachnids counterparts of Task 4: `ArachnidRanksToDescribe`, `ArachnidRankDescriber` (lineage `className` `Arachnida`), `ArachnidDescriptionCommandImpl`, `ArachnidDescriptionWorker`, `ArachnidCommand.descriptions()`, `withDescription` on `ArachnidOrder`/`ArachnidFamily`/`ArachnidGenus` (family keeps its `huntingStrategy`), `ArachnidIdentificationReceiver` (step 4 loop dropped; the family call at step 3 runs only when the model's block lacks a strategy, and a family it describes keeps that description and is not queued), `ArachnidCatalogIdentification` (`Set<ArachnidRankName> toDescribe`), `ArachnidsTestContextInternal`.

- [ ] **Step 1: Failing tests:** as Task 4 Step 1, with `aFamilyWithoutStrategy_isDescribedInline_andNotQueued` in place of the plant species case, and `aFamilyWithTheModelsStrategy_isQueued` (no text call during `prepare`).
- [ ] **Step 2:** Run them. Expected: FAIL.
- [ ] **Step 3: Implement.** Grep every `new ArachnidCatalogIdentification(` first.
- [ ] **Step 4:** `mvn install -pl domains/arachnids/arachnids-api,domains/arachnids/arachnids-core,apps/management-console -am`. Expected: BUILD SUCCESS. Commit.

### Task 6: Docs and the whole-branch gate

**Files:**
- Modify: `domains/insects/CLAUDE.md` (`InsectIdentificationReceiver` paragraph: `prepare` writes no description; the background worker; the button), `domains/plants/CLAUDE.md` and `domains/arachnids/CLAUDE.md` ("Receiving identifications": descriptions arrive in the background; the required-field call), `domains/identification/CLAUDE.md` if it says the receivers describe in `prepare`, the design doc (worker relies on `Subscriptions` noticing a failure).

- [ ] **Step 1:** Update the docs.
- [ ] **Step 2:** Full `mvn install`. Expected: BUILD SUCCESS, 0 failures.
- [ ] **Step 3:** `mvn install -DskipTests && mvn rewrite:run`; fix markers; credential grep returns nothing. Commit.
