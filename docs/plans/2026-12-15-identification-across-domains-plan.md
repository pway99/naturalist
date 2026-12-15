# Identification across domains Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** One `/identify` page where a naturalist says what to identify. EOL's tree decides whether the photo
goes to insects, arachnids or plants, and that domain's receiver catalogues it.

**Architecture:** EOL gains a pure `place` read over its existing name-matching and lineage reads. A new
`identification` domain (api, core, console) owns the usage gates, one neutral vision call, placement,
routing and the photo hand-off. Each organism domain's core implements `IdentificationReceiver` and writes its
own ranks, observation and image in its own transaction. Shared rank-description writing goes into the
`kernels/identification` kernel, because rule 2 forbids one domain's core from importing another domain's core.

**Tech Stack:** Java 25 records, Spring Boot 4 (`@DomainService`), JTE, MyBatis/Postgres rdbms adapters,
JUnit 5 + AssertJ, `NaturalistTestExtension` + `@Wired` test graphs, OpenRewrite gates.

**Spec:** [`docs/plans/2026-12-15-identification-across-domains-design.md`](2026-12-15-identification-across-domains-design.md)
(approved 2026-12-15). It builds on [`2026-12-09-eol-identification-design.md`](2026-12-09-eol-identification-design.md).
Executors read both.

**Scope of this plan:** the spec's order of work, items 1–4 (PRs 1–4). Item 5 (the EOL design's remaining steps
against the receiver port) gets its own plan once PR 4 has merged. The later slices are out of scope.

## Global Constraints

- Root `CLAUDE.md` and `domains/CLAUDE.md`:
  - typed ids, UUIDv7 through the kernel generator;
  - no `var`, no star imports, IntelliJ format;
  - every third-party version only in the root `pom.xml` `<properties>`;
  - no "Service" suffix on new types;
  - never name a credential.
- Worktree Maven: every command passes `-Dmaven.repo.local=$PWD/temp/m2` (run from the worktree root).
- Observability by `docs/observability-standards.md`:
  - new ports open with `arguments(...)` checks (J7);
  - refusals are `state(...)` + `throwWhenInvalid()` at ERROR (J2);
  - swallowed failures go through `noticeError(..., Handling.SWALLOWED)`;
  - outcomes are observed at INFO.
- N+1 gates: no repository or query select inside a loop or stream op (`EnforceQueryHygiene`). Batch instead.
- Store-before-charge stays: rate gate → bulkhead → store (staging) → budget reserve → vision.
- One vision call per photo (plus insects' existing optional follow-up turn). No routing call.
- A photo the model flags with `revealsAddress` is never handed to a receiver. The staged copy is deleted.
- The address check covers street names, house or address numbers (mailbox numbers included) and licence
  plate numbers on cars.
- New anchors:
  - insects: `Insecta`;
  - arachnids: `Arachnida`;
  - plants: `Archaeplastida`. That is EOL DH 3.2's accepted taxon for "Plantae". The seed slice records
    "Plantae" as a synonym of it.
- Staging image space: `identification`. Receiver spaces stay `insects`, `arachnids`, `plants`.
- Target words ("What should we identify?"): required, 1–200 characters after trimming.
- Git: Pat's workflow. Tasks stage only (`git add`); the controller commits at each PR boundary when Pat says
  "commit". Never push or merge without his go-ahead.
- PR size ~400 meaningful lines (ADR-019). The PR boundaries below are the spec's.
- Gate before each PR: scoped `mvn verify -pl <changed> -amd`, then
  `mvn install -DskipTests && mvn rewrite:run` (no `-q`, no trailing command), then the credential grep, then
  the observability review (`observability-reviewer`, with `pin:`).

## Review Focus

1. **The model omits `revealsAddress` or sends a malformed reply.** Expected: treat it as "reveals" and do not
   keep the photo. Pinned in Task 6 (`parse_missingRevealsAddress_treatedAsRevealing`).
2. **A receiver's commit fails after the photo has moved into its space.** Expected: the photo is deleted
   from that space, the failure propagates, the budget stays spent and nothing is half-written. Pinned in
   Task 8 (`identify_receiverCommitFails_deletesMovedPhoto`).
3. **No current EOL release.** The model says kingdom "Plantae" or class "Insecta". Expected: it is routed
   by the receiver's anchor aliases and marked not checked against EOL. Pinned in Task 7
   (`route_noPlacement_byModelKingdomAlias`).
4. **A required domain field can't be filled.** EOL routes a spider the model called an insect, and the
   description call returns no valid `huntingStrategy`. Expected: cataloguing is cut to the deepest rank
   whose required fields are known (like C4), counted at WARN. The identification never fails over it.
   Pinned in Task 14 (`prepare_newFamilyWithoutHuntingStrategy_cutsToOrder`) and Task 17.
5. **A blank or whitespace-only target, or a target over 200 characters.** Expected: a form error, with
   nothing stored and nothing spent. Pinned in Task 11 (`identify_blankTarget_formErrorNoSpend`).

---

## PR 1 — EOL placement

### Task 1: Seed slice gains a spider species

**Files:**
- Modify: `external-authorities/eol/eol-repository-test/src/main/resources/eol/eol-taxa.json`
- Modify: `external-authorities/eol/eol-repository-test/src/main/java/com/naturalist/authority/eol/hierarchy/TestEolHierarchyIdentifiers.java`
- Test: the existing `EolTaxonTestEntitySourceTest`, `EolTaxonTestEntitySourceForeignKeyTest`

**Interfaces:**
- Produces: `TestEolHierarchyIdentifiers.Taxa.Thomisidae` (family under `Araneae`, with a page id) and
  `Taxa.MisumenaVatia` (species, with a page id). It also exposes a genus `Misumena` between them, plus
  `PageIds` entries for all three.

- [ ] **Step 1:** Add three taxa under `Araneae`: `Thomisidae` (family), `Misumena` (genus) and `Misumena vatia` (species).
  - Use the existing `eol-000…` name scheme. Take the page ids DH 3.2 gives these taxa from the import; if the import isn't to hand, use any ids unused in the file.
  - Use provenance `patch3.2`.
- [ ] **Step 2:** Add the identifier classes following `Araneae`'s pattern.
- [ ] **Step 3:** Run the slice's entity-source tests.
  - Run: `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl external-authorities/eol/eol-repository-test -am test -Dtest='EolTaxon*' -Dsurefire.failIfNoSpecifiedTests=false`
  - Expected: PASS.
- [ ] **Step 4:** If the standing test DB is seeded from this file (`apps/test-db-seeder`), reseed it, then checksum-diff it as the standing-DB memory says.
- [ ] **Step 5:** Stage: `git add external-authorities/eol/eol-repository-test`.

### Task 2: Placement value types

**Files:**
- Create in `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/hierarchy/`:
  `EolProposedLineage.java`, `EolFinding.java`, `EolPlacement.java`
- Test: `external-authorities/eol/eol-api/src/test/java/com/naturalist/authority/eol/hierarchy/EolPlacementTypesTest.java`

**Interfaces:**
- Produces:
  - `record EolProposedLineage(@Nullable String kingdom, @Nullable String className, @Nullable String order, @Nullable String family, @Nullable String genus, @Nullable String species) implements ValueObject`.
    - `species` is the full binomial.
    - Invariant: at least one name is non-blank.
    - `List<Map.Entry<EolRank, String>> deepestFirst()` returns the non-blank names, species first.
    - The `EolRank` values are `kingdom`, `class`, `order`, `family`, `genus`, `species` (lower-case, as the DH file spells ranks).
  - `record EolFinding(EolRank rank, String proposed, Kind kind, @Nullable EolTaxonName resolved) implements ValueObject` with `enum Kind { ACCEPTED, SYNONYM, DISAGREES, UNKNOWN, AMBIGUOUS }`.
  - `record EolPlacement(@Nullable EolTaxon placed, @Nullable EolLineage lineage, List<EolFinding> findings, EolReleaseName release) implements ReadModel`.
    - Invariant: `placed` and `lineage` are both null or both non-null.
    - `boolean isPlaced()`.
    - `boolean lineageContains(String canonicalName)` compares canonical names case-sensitively.

- [ ] **Step 1: Write the failing tests:**
  - `proposedLineage_allBlank_isInvalid`;
  - `deepestFirst_speciesThenGenus_skipsNulls` (kingdom "Animalia", genus "Apis", species "Apis mellifera" gives species, genus, kingdom);
  - `placement_placedWithoutLineage_isInvalid`;
  - `lineageContains_insecta_onApisLineage_true` (build the lineage with `EolLineage.of` from `EolTaxon` values).
- [ ] **Step 2:** Run them. Expected: FAIL (types missing).
  - Run: `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl external-authorities/eol/eol-api test -Dtest=EolPlacementTypesTest`
- [ ] **Step 3:** Implement the three records with `invariants()` (J7 style, as `EolLineage`).
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 3: `TaxonQuery.place`

**Files:**
- Modify: `external-authorities/eol/eol-api/src/main/java/com/naturalist/authority/eol/hierarchy/EolHierarchyQuery.java`. Add to `TaxonQuery`: `EolPlacement place(EolProposedLineage proposed);`
- Modify: `external-authorities/eol/eol-core/src/main/java/com/naturalist/authority/eol/hierarchy/EolTaxonQueryImpl.java`
- Test: `external-authorities/eol/eol-core/src/test/java/com/naturalist/authority/eol/hierarchy/EolHierarchyQueryImplTest.java`
- If any other class implements `TaxonQuery` (run `kecli java_find_subtypes`), it gets the method too.

**Interfaces:**
- Consumes:
  - `matching(EolSearchName, @Nullable EolRank)`;
  - `lineages(Set<EolPageId>)`;
  - `lineage(EolTaxonName)`;
  - `releases().current()`;
  - Task 2's types.
- Produces: `place` as above. With no current release it throws `IllegalStateException`, after a `state(...)` named `currentRelease` at WARN. The pipeline catches that (Task 8).

**Rule** (from the EOL design, section 1, with the anchor removed):
- Try names deepest-first.
- A match counts only if its lineage contains every higher proposed name the lineage has a step of that rank for. Compare against the canonical name of the accepted taxon each higher name matches, so "Animalia" counts as Metazoa and "Plantae" as Archaeplastida.
- One match places the proposal. Every higher proposed name then gets `ACCEPTED`, `SYNONYM` or `DISAGREES` against the placed lineage.
- `UNKNOWN` or `AMBIGUOUS` records a finding and moves to the next name up.
- **No select in a loop.** Resolve all proposed names in one batched read. Add a batched `matching(Set<EolSearchName>)` to the repository port and its mock and rdbms adapters if the existing reads cannot do it. Read the candidate lineages with one `lineages(Set<EolPageId>)`. Candidates without a page id use a batched by-name lineage read added the same way.

- [ ] **Step 1: Write the failing tests** (seed slice):
  - `place_apisMellifera_allAccepted`: proposed kingdom "Animalia", class "Insecta", order "Hymenoptera", family "Apidae", genus "Apis", species "Apis mellifera".
    - `placed` is `ApisMellifera`.
    - Findings: kingdom `SYNONYM` (resolved Metazoa); the rest `ACCEPTED`.
    - `lineageContains("Insecta")`.
  - `place_spiderCalledInsect_placesInArachnida`: class "Insecta", order "Araneae", family "Thomisidae", species "Misumena vatia".
    - Placed `MisumenaVatia`.
    - Class finding `DISAGREES`.
    - `lineageContains("Arachnida")` and not `"Insecta"`.
  - `place_morusUnderPlantae_isMulberry`: kingdom "Plantae", genus "Morus". Placed `HomonymPlant`.
  - `place_morusUnderAves_isGannet`: kingdom "Animalia", class "Aves", genus "Morus". Placed `HomonymAnimal`.
  - `place_unknownSpecies_placesGenus`: genus "Danaus", species "Danaus imaginarius". Placed `Danaus`; species finding `UNKNOWN`.
  - `place_nothingKnown_isUnplaced`: species "Nonexistus nullus". `isPlaced()` false, one `UNKNOWN`.
  - `place_rejectsNull`.
  - `place_anchorsCarryPageIds`: `byPageId` finds Insecta, Arachnida and Archaeplastida in the seed. This guards the routing assumption; also check DH 3.2 by hand once at PR time.
  - **Select-count test:** `place_apisMellifera_selectsBounded`. Use the existing `nofanout` recorder pattern in this test class, or note that `NaturalistTestExtension` already arms the gate.
- [ ] **Step 2:** Run. Expected: FAIL.
  - Run: `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl external-authorities/eol/eol-core -am test -Dtest=EolHierarchyQueryImplTest -Dsurefire.failIfNoSpecifiedTests=false`
- [ ] **Step 3:** Implement `place` in `EolTaxonQueryImpl` (plus the batched reads, if added, with contract tests in `eol-repository-test` and the rdbms IT).
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** PR 1 gate (see Global Constraints), scoped to `external-authorities/eol`. Stage.

---

## PR 2 — The identification domain, with insects as the first receiver

### Task 4: `ImageStore.move`

**Files:**
- Modify: `kernels/observation/src/main/java/com/naturalist/observation/ImageStore.java`. Add `void move(String fromSpace, String toSpace, FileName name);`
- Modify: `kernels/image-store-filesystem/src/main/java/com/naturalist/observation/filesystem/FilesystemImageStore.java`
- Modify: `domains/ecology/ecology-core/src/test/java/com/naturalist/ecology/journal/EcologyRecordingImageStore.java` (the only other implementer)
- Test: `kernels/image-store-filesystem/src/test/java/.../FilesystemImageStoreTest.java` (existing class)

**Interfaces:**
- Produces: `move` moves every stored variant (photo and tile) atomically per file, using `Files.move` with `ATOMIC_MOVE` within one root.
  - A missing source fails with the same not-found failure `read` reports.
  - The target space directory is created if absent.

- [ ] **Step 1: Write the failing tests:**
  - `move_photoAndTile_readableFromTargetOnly`;
  - `move_missingSource_throws`;
  - `move_rejectsBlankSpaces`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement, with J7 argument checks.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 5: `identification-api` and the shared description writer

**Files:**
- Create the aggregator `domains/identification/pom.xml`.
  - Its artifactId is `identification-domain`, because `identification` is the kernel's.
  - Its modules are `identification-api`, `identification-core` and `identification-console`.
  - Add `<module>identification</module>` to `domains/pom.xml`.
- Create `domains/identification/identification-api/pom.xml`.
  - Dependencies: `framework`, `identifiers`, `field-notes`, `observation`, `catalog`, `identification` (kernel), `eol-api`.
- Create in `domains/identification/identification-api/src/main/java/com/naturalist/identification/`:
  - `IdentificationCommand.java`
  - `IdentificationOutcome.java`
  - `IdentificationReceiver.java`
  - `ProposedAnswer.java`
  - `PlacedAnswer.java`
  - `ReceiverExtras.java`
  - `FollowUpTurn.java`
- Create `kernels/identification/src/main/java/com/naturalist/identification/RankDescriptionWriter.java`, its `RankDescription.java`, and its test.
- Modify `kernels/identification/pom.xml`: add `field-notes`, `text-generation`, `vision`.
- Update the DAG block in root `CLAUDE.md`:
  - `identification → framework, field-notes, text-generation, vision`;
  - `identification-api → framework, identifiers, field-notes, observation, catalog, identification, eol-api`;
  - `identification-core → identification-api, vision, usage-api`;
  - each organism core `→ identification-api`.
- Update rule 1's list in root `CLAUDE.md`.
- Tests:
  - `identification-api/src/test/java/.../IdentificationTypesTest.java`;
  - `kernels/identification/src/test/java/.../RankDescriptionWriterTest.java`.

**Interfaces:**
- Produces (exact):
  - **`ProposedAnswer`** `implements ValueObject`, with these components:
    - `EolProposedLineage lineage`;
    - `String identifiedRank`, one of ORDER, FAMILY, GENUS, SPECIES;
    - `String commonName`;
    - `Description description`;
    - `List<String> features`;
    - `double confidence`;
    - `String evidence`;
    - `List<Identification.Candidate> alternatives`;
    - `@Nullable String sightingNotes`;
    - `@Nullable WebAddress referenceUrl`;
    - `@Nullable String routingNote`;
    - `Map<String, String> extrasJson`, keyed by receiver extras key, holding the raw JSON object text.
    - `Identification toIdentification()` builds the kernel summary the observation keeps.
  - **`ReceiverExtras`** is `record ReceiverExtras(String key, String schemaJson, String instruction)`.
    - `key` is, e.g., `"insect"`.
    - `schemaJson` is a JSON-schema object's properties.
    - `instruction` is one prompt line.
  - **`PlacedAnswer`** `implements ValueObject`, with these components:
    - `ProposedAnswer proposed`;
    - `@Nullable EolPlacement placement` (null when not checked against EOL);
    - `NaturalistName naturalist`;
    - `String target`;
    - `@Nullable String notes`;
    - `@Nullable String location`;
    - `@Nullable GridCell area`;
    - `Instant observedOn`;
    - `FileName storedFile`.
  - **`FollowUpTurn`** is `record FollowUpTurn(String toolResultJson, ToolSchemaText nextTool)`.
    - Its nested `record ToolSchemaText(String name, String description, String parametersJson)` exists so the api does not depend on `vision`.
  - **`IdentificationReceiver<P>`**:
    ```java
    DomainId domain();
    String anchor();                      // EOL canonical name, e.g. "Insecta"
    Set<String> anchorAliases();          // model-side names for the no-release fallback, e.g. {"Insecta"}; plants {"Plantae", "Archaeplastida"}
    String expertWord();                  // "entomologist"
    Optional<ReceiverExtras> extras();
    String space();                       // image space, e.g. "insects"
    Optional<FollowUpTurn> followUp(PlacedAnswer answer);           // empty = no second turn
    P prepare(PlacedAnswer answer, @Nullable String followUpReplyJson); // outside any transaction
    EntityRef commit(P prepared);                                    // one domain transaction; returns the identified rank
    ```
  - **`IdentificationOutcome`**, sealed:
    - `record Received(EntityRef landing, @Nullable String routingNote, boolean checkedAgainstEol)`;
    - `record NotKept(Reason reason, @Nullable ProposedAnswer answer, @Nullable EolPlacement placement, @Nullable String addressSeen)`;
    - `enum Reason { NOT_FOUND, TOO_MANY, NO_RECEIVER, REVEALS_ADDRESS }`.
  - **`IdentificationCommand`**: `IdentificationOutcome identify(ImageUpload upload, ImageMetadata metadata, NaturalistName naturalist, String target, @Nullable String notes, @Nullable GridCell area);`
    - `int MAX_TARGET_LENGTH = 200;`
    - It throws `IdentificationRefused` (kernel) for the gates.
  - **`RankDescriptionWriter`** (kernel):
    - It is a `final class` constructed with a `TextGenerationService`.
    - `RankDescription describe(String taxonName, String expertWord, @Nullable String sourceText, @Nullable ReceiverExtrasSchema extras)`.
      - `ReceiverExtrasSchema` is the kernel's own `record ReceiverExtrasSchema(String schemaJson)`. Keep the kernel free of the api.
    - Returns `record RankDescription(Description description, List<String> features, @Nullable String extrasJson, boolean fallback)`.
    - It is today's `InsectIdentificationCommandImpl.generateEnrichment` moved here, with "expert entomologist" replaced by `expertWord`, and the extras properties merged into the tool schema when given.
    - On any generation or parse failure it returns the fallback description (today's `FALLBACK_DESCRIPTION` text), sets `fallback=true`, and calls `noticeError(..., SWALLOWED)`.

- [ ] **Step 1: Write the failing tests:**
  - `IdentificationTypesTest`:
    - `placedAnswer_blankTarget_isInvalid`;
    - `placedAnswer_targetOver200_isInvalid`;
    - `notKept_revealsAddress_carriesWhatWasSeen`;
    - `proposedAnswer_toIdentification_keepsConfidenceAndAlternatives`.
  - `RankDescriptionWriterTest`, with a fake `TextGenerationService` returning a canned `ToolResult`:
    - `describe_usesExpertWordInPrompt` (capture the system prompt; it contains "arachnologist");
    - `describe_withExtras_mergesExtrasIntoSchemaAndReturnsThem` (the schema contains `huntingStrategy`, and `extrasJson` holds `{"huntingStrategy":"AMBUSH"}`);
    - `describe_generationThrows_returnsFallback`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement. Copy `generateEnrichment`'s tool schema and prompt text from `InsectIdentificationCommandImpl:567-616` as the starting point.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 6: The neutral prompt, tool and reply parser

**Files:**
- Create `domains/identification/identification-core/pom.xml`.
  - Dependencies: `identification-api`, `vision`, `usage-api`, `observation`, `catalog`, `resilience` facade (as `insects-core` uses it).
- Create `identification-core/src/main/java/com/naturalist/identification/IdentificationPrompt.java` and `IdentificationReply.java`.
- Test: `identification-core/src/test/java/com/naturalist/identification/IdentificationPromptTest.java`

**Interfaces:**
- Consumes: `ReceiverExtras`, `ProposedAnswer`, `EolProposedLineage`.
- Produces:
  - `static final String TOOL_NAME = "propose_identification"`.
  - `static final String PROMPT_VERSION = "2026-12-15.1"` (a constant the EOL design's `ModelAnswer` will store later).
  - `ToolSchema toolSchema(List<ReceiverExtras> extras)`:
    - Required fields: `outcome` (enum IDENTIFIED/NOT_FOUND/TOO_MANY), `revealsAddress` (boolean), `kingdom`, `identifiedRank`, `commonName`, the four `description*` fields, `features`, `confidence`, `evidence`.
    - Optional fields: `addressSeen`, `class`, `order`, `family`, `genus`, `species` (full binomial), `alternatives`, `sightingNotes`, `referenceUrl`, `routingNote`.
    - Each receiver's extras is an optional object property named by its `key`.
  - `String systemPrompt(String target, @Nullable String location, List<String> expertWords)`. The prompt must:
    - be a naturalist's prompt;
    - quote the target words;
    - say to return `NOT_FOUND` when the target is not in the photo, and `TOO_MANY` when no single organism matches the target;
    - say to set `revealsAddress` when any street name, house or address number (mailbox numbers included) or licence plate number on a car is readable, naming what was seen in `addressSeen`;
    - say to fill the extras block of the group the subject belongs to;
    - write `routingNote` as one child-level sentence on what kind of organism it is and why, e.g. "Spiders are arachnids, not insects: eight legs, two body parts";
    - keep today's Durrell-level and confidence instructions (`InsectIdentificationCommandImpl:762-800`).
  - `IdentificationReply parse(ToolResult result)` returns `record IdentificationReply(Outcome outcome, boolean revealsAddress, @Nullable String addressSeen, @Nullable ProposedAnswer answer)`.
    - `answer` is non-null only when the outcome is IDENTIFIED.
    - A missing or non-boolean `revealsAddress` parses as `true`.
    - Unparseable JSON throws (J4-style `state` at ERROR). The pipeline treats it as a failed identification after spend, as today.

- [ ] **Step 1: Write the failing tests:**
  - `toolSchema_includesEachReceiversExtrasAsOptionalObject`;
  - `systemPrompt_quotesTargetAndAddressRule`;
  - `parse_identified_buildsLineageWithKingdomAndClass`;
  - `parse_notFound_hasNoAnswer`;
  - `parse_revealsAddress_carriesAddressSeen`;
  - **Review Focus 1:** `parse_missingRevealsAddress_treatedAsRevealing`;
  - `parse_extrasBlock_keptAsRawJsonByKey`.
- [ ] **Step 2:** Run. Expected: FAIL.
  - Run: `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/identification/identification-core -am test -Dtest=IdentificationPromptTest -Dsurefire.failIfNoSpecifiedTests=false`
- [ ] **Step 3:** Implement. Move today's `parseAlternatives` and `referenceUrl` handling from `InsectIdentificationCommandImpl`.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 7: Routing

**Files:**
- Create `identification-core/src/main/java/com/naturalist/identification/ReceiverRouting.java`, with its test.

**Interfaces:**
- Produces: `Optional<IdentificationReceiver<?>> route(ProposedAnswer answer, @Nullable EolPlacement placement, List<IdentificationReceiver<?>> receivers)`.
  - With a placed placement: the receiver whose `anchor()` the lineage contains (`lineageContains`).
  - With no placement: the receiver whose `anchorAliases()` contains the model's class or kingdom name.
  - Two receivers matching is a defect (`state` at ERROR, throws).
- Also produces `boolean classDisagrees(@Nullable EolPlacement placement)`: true when the class or kingdom finding is `DISAGREES`. It triggers the routing line.

- [ ] **Step 1: Write the failing tests** (fake receivers with anchors Insecta, Arachnida and Archaeplastida):
  - `route_spiderLineage_toArachnids`;
  - `route_birdLineage_toNone`;
  - **Review Focus 3:** `route_noPlacement_byModelKingdomAlias` (kingdom "Plantae", no placement, goes to plants);
  - `route_noPlacement_unknownGroup_toNone`;
  - `route_twoReceiversSameAnchor_throws`;
  - `classDisagrees_spiderCalledInsect_true`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 8: The pipeline, `IdentificationCommandImpl`

**Files:**
- Create `identification-core/src/main/java/com/naturalist/identification/IdentificationCommandImpl.java` (`@DomainService`).
- Create `identification-core/src/test/java/com/naturalist/identification/IdentificationCommandImplTest.java`.
- Create a test context if the house pattern needs one: `identification-core/src/test/java/.../IdentificationTestContext.java`, with `@Wired`/`@Fake` doubles for the vision, image store, budget, rate limiter, bulkhead and EOL query, and two fake receivers.

**Interfaces:**
- Consumes:
  - Tasks 4–7;
  - `VisionService.identify(Image, ToolSchema, String)` and `VisionExchange.respond`;
  - `IdentificationBudget.reserve` and `refused`;
  - `EolHierarchyQuery.taxa().place`;
  - `ImageStore`;
  - the `vision.identification` rate limiter and bulkhead, exactly as `InsectIdentificationCommandImpl` acquires them (same strategy names, so existing config applies);
  - `List<IdentificationReceiver<?>>`, injected.
- Produces: `IdentificationCommand.identify`, which does this in order:
  1. Argument checks: `target` trimmed is non-blank and at most 200 characters; notes within `OrganismObservation.MAX_NOTES_LENGTH`.
  2. Resolve the `GridCell`, strip the metadata, `requireStorable`.
  3. Rate gate, then bulkhead (`IdentificationRefused` as today, with `budget.refused`).
  4. Store in `identification`, then reserve. A budget refusal deletes the staged photo.
  5. One vision call, then `parse`.
  6. If the outcome is not IDENTIFIED, or `revealsAddress` is set: delete the staged photo and return `NotKept`.
  7. Place.
     - If `place` throws or there is no current release: `noticeError(..., SWALLOWED)` (WARN for no release) and continue with `placement = null`.
     - If there is a working release but `!isPlaced()`, and the model named one of the receivers' alias groups: throw an unplaceable refusal (`state("placeable")`, ERROR, `throwWhenInvalid`) after deleting the staged photo.
  8. Route. With no receiver, delete the staged photo and return `NotKept(NO_RECEIVER, answer, placement, null)`.
  9. Move the staged photo into `receiver.space()`.
  10. `followUp`: if present, send it on the open exchange and pass the reply JSON to `prepare`.
  11. `prepare`, then `commit`, then return `Received`.
      - The routing line is the `routingNote` when `classDisagrees` is true or the receiver's anchor is `Arachnida`.
      - Any failure in steps 9–11 deletes the photo from the receiver's space and rethrows (today's `discardStored`).
  - Each outcome is observed with `state(...)` at INFO, named `identified.<domainId>`, `notFound`, `tooMany`, `noReceiver`, `revealsAddress` and `classDisagrees`.

- [ ] **Step 1: Write the failing tests:**
  - `identify_spider_routedToArachnidReceiver_photoMovedToItsSpace`;
  - `identify_revealsAddress_notKept_stagedPhotoDeleted_budgetSpent`;
  - `identify_notFound_notKept_budgetSpent`;
  - `identify_bird_noReceiver_notKept`;
  - `identify_noCurrentRelease_routesByAlias_checkedAgainstEolFalse`;
  - `identify_unplaceableWithRelease_refused_photoDeleted`;
  - **Review Focus 2:** `identify_receiverCommitFails_deletesMovedPhoto`;
  - `identify_followUpOffered_secondTurnSent_replyPassedToPrepare`;
  - `identify_rateLimited_refusedBeforeStore_noReservation` and `identify_bulkheadFull_refusedBeforeStore`;
  - `identify_budgetRefused_stagedPhotoDeleted`;
  - `identify_oneVisionCallPerPhoto` (the fake counts `identify` calls: 1);
  - `identify_rejectsTargetOver200`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement. Move the gate code and comments from `InsectIdentificationCommandImpl` lines 178–240 and 996–1043 (`reserveStoreAndCatalogue`, `discardStored`, `refusal`, `locationContext`).
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 9: Insects receiver (today's code moved)

**Files:**
- Create `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectIdentificationReceiver.java`.
- Modify `insects-core/pom.xml`: add `identification-api` and the `identification` kernel.
- Delete:
  - `InsectIdentificationCommandImpl.java`;
  - `InsectCommand.IdentificationCommand` and `InsectCommand.identification()`, together with `InsectCommandImpl`'s field;
  - `InsectIdentificationResult` if it ends up unused.
- Move tests:
  - `InsectIdentificationCommandImplTest` becomes `InsectIdentificationReceiverTest` for the catalogue, enrichment, features and citations cases;
  - the gate cases already live in Task 8.
- Modify `InsectsTestContext` for the wiring.

**Interfaces:**
- Consumes: `PlacedAnswer`, `RankDescriptionWriter`, and the existing `InsectCatalogIdentificationTransaction`, `ExternalAuthority`, `FeatureSearch` and `LibraryCommand`.
- Produces: `IdentificationReceiver<InsectCatalogIdentification>`, with:
  - `domain()` = `new InsectsDomain()`;
  - `anchor()` = "Insecta";
  - `anchorAliases()` = {"Insecta"};
  - `expertWord()` = "entomologist";
  - `space()` = "insects";
  - `extras()` key "insect", carrying `guilds` (today's enum list) and `beneficial`;
  - `followUp` = today's turn-2 candidates JSON and `buildResolveToolSchema()` as `ToolSchemaText`;
  - `prepare` = today's `catalogue(...)` up to building `CatalogIdentification`. It uses the **model's** names (unchanged until the EOL design's step 3 in PR 5). Parent descriptions come through `RankDescriptionWriter` with `ExternalAuthority` content as the source text, as today;
  - `commit` = `transaction.execute(...)`, returning `new EntityRef(new InsectsDomain(), rankName)`.

- [ ] **Step 1:** Move the tests. Rename them to the receiver and keep every assertion. Run them. Expected: FAIL (the class is missing).
  - Run: `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl domains/insects/insects-core -am test -Dtest='InsectIdentificationReceiverTest,InsectCatalogIdentificationTransactionTest' -Dsurefire.failIfNoSpecifiedTests=false`
- [ ] **Step 2:** Implement the receiver by moving code. Delete the old command.
- [ ] **Step 3:** Run. Expected: PASS.
- [ ] **Step 4:** Search the repo for `IdentificationCommand` users (`kecli jvm_find_type`) and fix every site: the controller, the skill docs under `.claude/skills/identify-insect` if they cite the class, and the test contexts.
- [ ] **Step 5:** Stage.

### Task 10: `identification-console`: `/identify`

**Files:**
- Create `domains/identification/identification-console/pom.xml`, following `arachnids-console/pom.xml`.
- Create `identification-console/src/main/java/com/naturalist/identification/console/IdentificationController.java`.
- Create the templates in `identification-console/src/main/jte/identification/`:
  - `identify.jte`, moved from `insects/identify.jte`, plus the target field and the examples;
  - `not-kept.jte`.
- Add example images under `identification-console/src/main/resources/static/identification/examples/`:
  - `works-skipper.jpg`, `works-carpenter-bee.jpg`, `works-painted-lady.jpg`;
  - `place-garden-bed.jpg`.
  - **Pat supplies or approves the final images.** The garden-bed example must be cropped so that no house, garage, car or licence plate shows.
- Test: `identification-console/src/test/java/.../IdentificationControllerWebMvcTest.java`, a slice test using `adapters/spring-console-test`.

**Interfaces:**
- Consumes: `IdentificationCommand`, `EntityRefLinker`.
- Produces:
  - `GET /identify` shows the form.
  - `POST /identify` takes these params: `image`, `target`, `location`, `capturedAt`, `notes`, `areaLat`, `areaLon`.
    - `Received` redirects to `linker.linkFor(landing)`, adding `?routed=<urlencoded routingNote>` when a routing line applies. The rank page shows it as a one-time banner; the template change goes in each domain's rank page, starting with insects here.
    - `NotKept` renders `not-kept.jte`, with the copy for each reason.
    - Address copy, exactly: "Your photo shows {addressSeen}. We don't keep photos that could show where someone lives. Crop it out or take a closer photo, then try again."
    - `NO_RECEIVER` copy: "The Backyard Naturalist can't keep {commonName} yet." followed by the answer and placement.
    - `NOT_FOUND` copy: "We couldn't find {target} in this photo." followed by the model's reply and a "try different words" link.
    - `TOO_MANY` copy: "Too much in this photo to pick one organism: get closer to the one you mean."
    - The refusal redirects (`?error=…`, `?limit=…`) behave as today's insects identify handler, with paths under `/identify`.

- [ ] **Step 1: Write the failing tests:**
  - `get_identify_showsTargetFieldAndExamples`;
  - `post_received_redirectsToLinkedRank`;
  - `post_revealsAddress_rendersNotKeptCopy`;
  - `post_noReceiver_rendersCantKeepYet`;
  - **Review Focus 5:** `identify_blankTarget_formErrorNoSpend` (the command is never called) and `identify_targetOver200_formError`;
  - the moved image-refused, over-budget and rate-limited cases from `InsectsControllerIdentifyImageRefusedTest`, `InsectsControllerOverBudgetTest` and `InsectsControllerRateLimitedTest`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement the controller by moving `InsectsController` lines 520–650 (identify GET/POST and their helpers) and adapting them.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 11: Wiring, security and the old route

**Files:**
- Modify `domains/insects/insects-console/.../InsectsController.java`:
  - `GET /insects/identify` and `POST /insects/identify` become `redirect:/identify` (POST with 307, so a cached form still posts);
  - delete `insects/identify.jte`;
  - delete or retarget the three moved tests.
- Modify `apps/management-console/pom.xml`:
  - add the `identification-console` dependency;
  - add the `identification-core` dependency;
  - add a `gather-templates` resource line for `domains/identification/identification-console/src/main/jte`.
- Modify `apps/management-console/.../auth/ObservedAccessDeniedHandler.java`: `IDENTIFY = {"/identify", "/insects/identify", "/plants/identify"}`.
- Modify `apps/management-console/.../auth/IdentifyRateLimitFilter.java`:
  - add a second matcher for `POST /identify`;
  - redirect it to `/identify?limit=RATE`.
- Tests:
  - `IdentifyRateLimitFilterTest`, `IdentifyClientRateLimitWebMvcTest`, `InsectsRouteSecurityWebMvcTest` and `AccessDeniedObservabilityWebMvcTest`, extended;
  - `PackagedJarIT`: assert `/identify` renders from the fat jar.

- [ ] **Step 1: Write the failing tests:**
  - `postIdentify_withoutVision_denied`;
  - `postIdentify_overClientLimit_redirectsToIdentifyLimitRate`;
  - `insectsIdentify_redirectsToIdentify`;
  - `packagedJar_rendersIdentify`.
- [ ] **Step 2:** Run. Expected: FAIL.
  - Run: `mvn -Dmaven.repo.local=$PWD/temp/m2 -pl apps/management-console -am test -Dtest='Identify*,InsectsRouteSecurityWebMvcTest,AccessDeniedObservabilityWebMvcTest' -Dsurefire.failIfNoSpecifiedTests=false`
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS. Then run `PackagedJarIT` as the module's ITs run.
- [ ] **Step 5:** PR 2 gate: `mvn verify` in full (kernel changes), then rewrite, the credential grep and the observability review. Stage.

---

## PR 3 — Arachnids receive (closes tracker row 16)

### Task 12: Arachnid write ports

**Files:**
- Create `domains/arachnids/arachnids-api/src/main/java/com/naturalist/arachnids/ArachnidCommand.java`.
  - Nested `OrderCommand`, `FamilyCommand`, `GenusCommand`, `SpeciesCommand`, `ImageCommand` and `ObservationCommand`, each `extends EntityCommand<…>`, as in `InsectCommand`.
- Create in `arachnids-core`: `ArachnidOrderCommandImpl`, `ArachnidFamilyCommandImpl`, `ArachnidGenusCommandImpl`, `ArachnidSpeciesCommandImpl`, `ArachnidImageCommandImpl`, `ArachnidObservationCommandImpl` (each `extends AbstractEntityCommand`, as `InsectOrderCommandImpl`), plus `ArachnidCommandImpl` and `ArachnidEntityCommands`.
- Test: `arachnids-core/src/test/java/.../ArachnidCommandImplTest.java`.

**Interfaces:**
- Produces: `ArachnidCommand` with accessors `orders()`, `families()`, `genera()`, `species()`, `images()`, `observations()`.

- [ ] **Step 1: Write the failing tests:**
  - `insertFamily_thenQueryFindsIt`;
  - `insertObservationThenImage_imageReferencesObservation`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 13: `ArachnidCatalogIdentificationTransaction`

**Files:**
- Create in `arachnids-core`:
  - `ArachnidCatalogIdentification.java` (an `Aggregate`);
  - `ArachnidCatalogIdentificationTransaction.java` (`extends Transaction<ArachnidCatalogIdentification>`, `@DomainService`).
- Test: `ArachnidCatalogIdentificationTransactionTest.java`.

**Interfaces:**
- Produces:
  - `record ArachnidCatalogIdentification(@Nullable ArachnidOrder newOrder, @Nullable ArachnidFamily newFamily, @Nullable ArachnidGenus newGenus, @Nullable ArachnidSpecies newSpecies, ArachnidRankName identified, OrganismObservation<ArachnidObservationId, ArachnidRankName> observation, OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image) implements Aggregate`.
    - Invariants: each new rank's parent is either the next new rank or already named; the image's `observationId` equals the observation's id; `identified` is the deepest rank present.
  - `doExecute` inserts the new ranks top-down, then the observation, then the image.
    - Ranks are inserted with `insert` after a batched existence read done in `prepare` (Task 14), never `save` in a loop that selects.

- [ ] **Step 1: Write the failing tests:**
  - `execute_newFamilyGenusSpecies_insertedTopDown`;
  - `execute_existingGenus_onlySpeciesInserted`;
  - `aggregate_imageForOtherObservation_isInvalid`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 14: `ArachnidIdentificationReceiver`

**Files:**
- Create `arachnids-core/src/main/java/com/naturalist/arachnids/ArachnidIdentificationReceiver.java`.
- Modify `arachnids-core/pom.xml`: add `identification-api`, the `identification` kernel, `library-api`, `eol-api`, `text-generation`.
- Test: `ArachnidIdentificationReceiverTest.java`.

**Interfaces:**
- Consumes:
  - `PlacedAnswer`, `RankDescriptionWriter`;
  - `ArachnidQuery` (a batched existence read for the four candidate names; add `findByNameSet` use per rank query, no loop selects);
  - `LibraryCommand.attributeCitation`;
  - Task 13.
- Produces: `IdentificationReceiver<ArachnidCatalogIdentification>`:
  - `anchor()` = "Arachnida"; aliases {"Arachnida"}; `expertWord()` = "arachnologist"; `space()` = "arachnids"; `followUp` empty;
  - `extras()` key "arachnid", with `huntingStrategy` = the enum's constants (`ACTIVE_PURSUIT`, `AMBUSH`, `WEB_BUILDER`, and any others the enum declares) and a one-line description.
  - **Names:** from the EOL lineage's steps at ranks order, family, genus and species when `placement` is non-null (EOL design section 3 step 2, C4: cut at the first missing rung, with a WARN finding). Otherwise from the model's names. Slugs go through the domain's existing name factories.
  - **`placedIn`:** set on a new `ArachnidOrder` only. It is the deepest clade on its EOL lineage through library's `TreeOfLifeQuery`, as `InsectCatalogIdentificationTransaction` resolves placements. It falls back to the Arachnida floor clade, at WARN.
  - **Descriptions:** the identified rank's description comes from the proposed answer. Every new parent rank gets `RankDescriptionWriter.describe(name, "arachnologist", null, extrasSchema)`, where the source text is the EOL lineage summary (rank names and the child count, if cheaply known; otherwise names only).
  - **Required fields (Review Focus 4):** a new family's `huntingStrategy` comes from the model's "arachnid" extras block, else from that family's description call. If neither yields a valid constant, the catalogue is cut to the order. The observation's subject becomes the order, and this is counted at WARN as `missingRequiredField`.
  - **Citations:** each new rank whose lineage step has a page id gets an `OnlineSource` citation `https://eol.org/pages/{id}`, attributed to `new EntityRef(new ArachnidsDomain(), rank)`, through `attributeCitation` (best-effort, `noticeError` SWALLOWED, as insects' `writeCitations`). A step without a page id is skipped and counted at INFO as `noPageId`.
  - **`commit`:** `transaction.execute`. Returns the identified rank's `EntityRef`.

- [ ] **Step 1: Write the failing tests:**
  - `prepare_misumenaVatia_newFamilyGenusSpecies_namesFromEol`;
  - `prepare_modelCalledItInsect_extrasEmpty_huntingStrategyFromDescriptionCall`;
  - **Review Focus 4:** `prepare_newFamilyWithoutHuntingStrategy_cutsToOrder`;
  - `prepare_noPlacement_usesModelNames`;
  - `prepare_stepWithoutPageId_noCitation_counted`;
  - `commit_returnsSpeciesEntityRef`;
  - `prepare_existenceReadIsBatched` (select count bounded under the gate).
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 15: Arachnids end to end

**Files:**
- Modify `apps/management-console/pom.xml` so `arachnids-core` reaches the app (it may already).
- Modify `ObservedAccessDeniedHandler.MEMBER_WRITES` only if arachnids gains member write routes. It does not here.
- Modify the arachnids rank page templates in `arachnids-console`:
  - show the `routed` banner;
  - show the new photo (the image reads exist).
- Test: one `@SpringBootTest` in `apps/management-console`.
  - It follows the existing identify end-to-end test, if there is one; otherwise it is a new `IdentifyRoutingIT`.
  - A fake `VisionService` returns the spider-called-insect reply from Task 3's seed names.
  - It asserts a redirect to the arachnids species page, a banner containing "arachnid", and that no insect rank named Thomisidae exists.

- [ ] **Step 1:** Write the failing test `identify_spiderPhoto_landsInArachnids`.
- [ ] **Step 2:** Run it. Expected: FAIL.
- [ ] **Step 3:** Wire and template.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** PR 3 gate, scoped: `-pl domains/arachnids,apps/management-console -amd`. Then rewrite, the credential grep and the observability review. Stage.

---

## PR 4 — Plants receive

### Task 16: Plant write ports and transaction

Same shape as Tasks 12–13, for `PlantOrder`, `PlantFamily`, `PlantGenus`, `PlantSpecies`, the plant image and the plant observation:

- `PlantCommand` (api);
- the `*CommandImpl`s and `PlantEntityCommands` (core);
- `PlantCatalogIdentification` and `PlantCatalogIdentificationTransaction`.

Plants already has `PlantObservationTransaction` in rdbms for multi-row observation writes. The core transaction calls the observation command, and the adapter keeps its own transaction (it joins the caller's).

- [ ] **Step 1: Write the failing tests:**
  - `insertSpecies_thenQueryFindsIt`;
  - `execute_newGenusAndSpecies_insertedTopDown`;
  - `aggregate_imageForOtherObservation_isInvalid`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 17: `PlantIdentificationReceiver`

As Task 14, with:
- `anchor()` = "Archaeplastida"; aliases {"Plantae", "Archaeplastida"}; `expertWord()` = "botanist"; `space()` = "plants";
- `extras()` key "plant", with `growthHabit` = `GrowthHabit`'s constants and `lifeCycle` = `LifeCycle`'s constants;
- a new `PlantSpecies` gets `nativeBioregions = Set.of()`;
- **required fields:** a new species needs `growthHabit` and `lifeCycle`, from the extras or from the species' own description call (one call, site cost). Missing either cuts the catalogue to the genus, at WARN `missingRequiredField`;
- `placedIn` on a new `PlantOrder` only. The floor clade is the one the plants clades work uses for plants: read it from `PlantsController`'s Plantae/Eukaryota bridge or the clades seed, and name the constant.

- [ ] **Step 1: Write the failing tests:**
  - `prepare_quercusAgrifolia_namesFromEol`;
  - `prepare_modelFilledInsectExtras_growthHabitFromDescriptionCall`;
  - **Review Focus 4:** `prepare_newSpeciesWithoutLifeCycle_cutsToGenus`;
  - `prepare_existenceReadIsBatched`;
  - `commit_returnsSpeciesEntityRef`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** Stage.

### Task 18: Plants end to end

- [ ] **Step 1:** Write the failing test `identify_geraniumTarget_landsInPlants` in the Task 15 IT class.
  - The fake vision returns kingdom "Plantae" and species "Quercus agrifolia", the seed's plant.
  - Assert a redirect to the plants species page.
  - Also add `identify_plantsIdentifyRoute_redirectsToIdentify`, if `/plants/identify` exists as a route; otherwise drop it from `IDENTIFY`.
- [ ] **Step 2:** Run. Expected: FAIL.
- [ ] **Step 3:** Wire, and add the `routed` banner to the plants rank page templates.
- [ ] **Step 4:** Run. Expected: PASS.
- [ ] **Step 5:** PR 4 gate, scoped: `-pl domains/plants,apps/management-console -amd`. Then rewrite, the credential grep and the observability review. Stage.

---

## After PR 4

- Tracker (`~/dev/naturalist-notes/work-tracker.md`, never this repo):
  - delete row 16 when PR 3 ships;
  - add rows for the later slices: several subjects, tapping, blurring addresses and plates, zone photos, more domains, and PR 5's own plan.
- Write PR 5's plan: the EOL design's remaining steps against the receiver port.
