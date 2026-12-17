# Correct a Sighting to an EOL Page Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** On a journal sighting, "Correct the identification" accepts an EOL page plus other source links; the app
catalogues the page's taxon when needed, cites every link on that rank's page, and moves the sighting and its photo
to it.

**Architecture:** identification-api gains a page-driven entry (`IdentificationCommand.catalogue`) that reads the
page from the EOL import, routes it by EOL lineage to the receiver that keeps it (insects, plants, arachnids), and —
only when the rank is new — checks VISION, reserves budget and has the receiver create it through a second
`prepare` that takes no model answer. identification-core then writes the links as library citations. The ecology
console calls it, then the existing `JournalCommand.SightingCommand.correctIdentification`.

**Tech Stack:** Java 25 records, Spring MVC + JTE (ecology-console), MyBatis/Postgres adapters unchanged, JUnit 5,
the repo's Observer/MethodObserver, OpenRewrite gate.

**Spec:** [docs/plans/2026-12-16-correct-to-eol-page-design.md](2026-12-16-correct-to-eol-page-design.md)

## Global Constraints

- No `var`, no star imports, IntelliJ format (`mvn rewrite:run`); typed ids only (`EolPageId`, never a raw `String`
  page across a boundary).
- Every argument check and refusal goes through the Observer (`observer.arguments(...)`, `methodObserver.refused(...)`),
  counted where thrown (`docs/observability-standards.md`).
- No vision call in a correction. A correction that **creates** a rank requires VISION and reserves one unit through
  `IdentificationBudget.reserve(naturalist)` before any model call; a correction to an already-catalogued rank needs
  neither and makes no model call.
- Ranks the catalogue already holds win: only ranks below the deepest catalogued rank on the page's lineage are
  created, under the catalogue's own ancestors. Vision identifications keep today's behaviour.
- The identified rank created from a page is described inline in `prepare` (one text-generation call). The background
  queue (`*RanksToDescribe`) still takes orders, families and genera only — do not relax `aSpecies_isNotDescribable`.
- The new rank has no common name (`Set.of()`), no features, no `Identification`.
- Citations: every link the naturalist gave, the EOL page included, attributed to the landed rank's `EntityRef`, note
  exactly `"Cited by a naturalist's correction"`. The EOL page uses `Eol.SOURCE` and `Eol.citation`'s slug scheme, so it
  dedupes with an existing EOL citation; other links use a source derived from the host.
- Exactly one EOL page per correction; two different EOL pages, or none, refused. Max 10 links per correction.
- Never weaken a gate; never commit — stage only, Pat commits.

## Review Focus

1. **`from` is not a participant, or the sighting is not the viewer's, but the page is new:** the catalogue must not
   grow and no budget is spent. The controller checks the participant with its existing `StoredSighting` read before
   calling `catalogue` (Task 7 test `notAParticipant_cataloguesNothing`).
2. **A page under a catalogued genus whose EOL family differs (Polistes/Eumenidae):** no Eumenidae row, species under
   the existing genus (Task 3 test `speciesUnderCataloguedGenus_createsNoEolFamily`).
3. **The same links submitted twice** (retry after `correctFailed`): no second rank, no duplicate citation, no second
   budget charge (Task 6 test `samePageTwice_chargesOnce`).
4. **An eol.org link in another shape** (`http://`, `www.eol.org`, trailing `/media`, query string) or a bare number
   with spaces: accepted as that page; a non-EOL host with `/pages/123` is a citation, not a page (Task 1 tests).
5. **A naturalist without VISION correcting to a page already catalogued:** allowed, citations written, nothing charged
   (Task 6 test `cataloguedPage_withoutVision_citesAndChargesNothing`).

---

### Task 1: Correction links and the Polistes test data

**Files:**
- Create: `domains/identification/identification-api/src/main/java/com/naturalist/identification/CorrectionLinks.java`
- Test: `domains/identification/identification-api/src/test/java/com/naturalist/identification/CorrectionLinksTest.java`
- Modify: `external-authorities/eol/eol-repository-test/src/main/resources/eol/eol-taxa.json` (add *Polistes* page
  31072 and *Polistes aurifer* page 985049 with EOL's real ancestry: … Hymenoptera › Apocrita › Aculeata › Vespoidea ›
  Eumenidae › Polistes › Polistes aurifer; reuse ancestors already in the file, add the missing ones)
- Modify: `domains/insects/insects-repository-test/src/main/resources/insects/insect-genera.json` (genus `polistes`,
  family `vespidae`; add `vespidae` to the families fixture if absent, under `hymenoptera`)

**Interfaces:**
- Produces: `record CorrectionLinks(EolPageId page, List<WebAddress> citations) implements ValueObject` with
  `static CorrectionLinks parse(String text)` — throws `InvariantViolationException` naming the broken rule:
  `oneEolPage`, `atMostTenLinks`, `linksAreWebAddresses`. Also `static final int MAX_LINKS = 10`.
  `citations()` excludes the EOL page; `pageLink()` returns `Eol.deepLink(page)`.

- [ ] **Step 1: Write the failing tests**

```java
@Test void bareNumber_isThePage() { assertThat(CorrectionLinks.parse(" 985049 ").page()).isEqualTo(EolPageId.of("985049")); }
@Test void eolUrlVariants_areThePage() {
    for (String s : List.of("https://eol.org/pages/985049", "http://www.eol.org/pages/985049/media",
            "https://eol.org/pages/985049?foo=1"))
        assertThat(CorrectionLinks.parse(s).page()).isEqualTo(EolPageId.of("985049"));
}
@Test void otherLinks_areCitations() {
    CorrectionLinks l = CorrectionLinks.parse("https://eol.org/pages/985049\nhttps://bugguide.net/node/view/7546\n"
            + "https://www.inaturalist.org/taxa/129588");
    assertThat(l.citations()).extracting(WebAddress::value).containsExactly(
            "https://bugguide.net/node/view/7546", "https://www.inaturalist.org/taxa/129588");
}
@Test void samePageTwice_isOnePage() { assertThat(CorrectionLinks.parse("985049\nhttps://eol.org/pages/985049").citations()).isEmpty(); }
@Test void twoPages_refused()   { assertRefused("985049\n31072", "oneEolPage"); }
@Test void noPage_refused()     { assertRefused("https://bugguide.net/node/view/7546", "oneEolPage"); }
@Test void otherHostPagesPath_isACitation() { assertRefused("https://example.org/pages/123", "oneEolPage"); }
@Test void elevenLinks_refused() { /* 1 page + 10 citations */ assertRefused(..., "atMostTenLinks"); }
@Test void notAUrl_refused()    { assertRefused("985049\nnot a link", "linksAreWebAddresses"); }
```

- [ ] **Step 2: Run to verify they fail**

Run: `mvn -pl domains/identification/identification-api test -Dtest=CorrectionLinksTest`
Expected: compilation failure, `CorrectionLinks` not found.

- [ ] **Step 3: Implement `CorrectionLinks.parse(String)`** — split on whitespace/newlines, blank lines dropped; a
  token of digits is a page; a URL whose host is `eol.org`/`www.eol.org` (either scheme) with path `/pages/{n}` (any
  trailing segments) is a page; everything else must be a valid `WebAddress`. Distinct pages counted after
  normalising. Refusals through `observer.arguments("parse", ...)`.

- [ ] **Step 4: Add the fixture rows**, then run `mvn -pl external-authorities/eol/eol-repository-test,domains/insects/insects-repository-test -amd test` — Expected: PASS (fixture loaders validate FKs both ways).

- [ ] **Step 5: Run the CorrectionLinks tests** — Expected: PASS. Stage the files.

---

### Task 2: The receiver port's page entry

**Files:**
- Create: `domains/identification/identification-api/src/main/java/com/naturalist/identification/PagePlacement.java`
- Modify: `domains/identification/identification-api/src/main/java/com/naturalist/identification/IdentificationReceiver.java`
- Modify: `domains/identification/identification-core/src/main/java/com/naturalist/identification/ReceiverRouting.java`
- Test: `domains/identification/identification-core/src/test/java/com/naturalist/identification/ReceiverRoutingTest.java`

**Interfaces:**
- Produces:
  - `record PagePlacement(EolPlacement placement, NaturalistName naturalist) implements ValueObject` — invariant
    `placement.isPlaced()` (`pagePlaced`).
  - On `IdentificationReceiver<P>`: `Optional<EntityRef> catalogued(EolPlacement placement)` — the rank the
    catalogue holds for the placed taxon, empty when it holds none; `P prepare(PagePlacement page)` — the catalogue
    write for a page, no model answer; `commit(P)` unchanged. Not defaults: each receiver implements them (Tasks 3–5).
  - `static Optional<IdentificationReceiver<?>> ReceiverRouting.route(EolPlacement placement, List<IdentificationReceiver<?>> receivers)`
    — by `placement.lineageContains(anchor())` alone; the existing overload delegates to it when placed.

- [ ] **Step 1: Failing tests** in `ReceiverRoutingTest`: `routeByPage_insectLineage_isInsects` (P. aurifer lineage →
  the insects stub), `routeByPage_noAnchor_isEmpty` (a fungus lineage), `routeByPage_unplaced_isRefused`
  (`InvariantViolationException`, rule `placement`).
- [ ] **Step 2: Run** `mvn -pl domains/identification/identification-core -am test -Dtest=ReceiverRoutingTest` — Expected: FAIL (no such method).
- [ ] **Step 3: Implement** the record, the two port methods (stub receivers in identification-core tests implement
  them returning `Optional.empty()` / throwing `UnsupportedOperationException`), and the routing overload.
- [ ] **Step 4: Run** — Expected: PASS for identification-core. Insects, plants and arachnids now fail to compile;
  Tasks 3–5 fix them. Stage.

---

### Task 3: Insects — catalogue a page, species described inline

**Files:**
- Modify: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectIdentificationReceiver.java`
- Modify: `domains/insects/insects-core/src/main/java/com/naturalist/insects/InsectRankDescriber.java` (`rankWord`
  gains `InsectSpeciesName -> "species"`; the describer's `rankDescribable` admits species)
- Test: `InsectIdentificationReceiverTest.java`, `InsectRankDescriberTest.java` (same package, insects-core)

**Interfaces:**
- Consumes: `PagePlacement`, `IdentificationReceiver.catalogued/prepare(PagePlacement)` (Task 2).
- Produces: `InsectIdentificationReceiver.catalogued(EolPlacement)` and `prepare(PagePlacement) -> CatalogIdentification`.

Rules for `prepare(PagePlacement)`: rank from `placement.placed().rank()` mapped ORDER/FAMILY/GENUS/SPECIES (else
refused, rule `identifiableRank`); EOL names by rank from the lineage steps; find the deepest of order/family/genus
the catalogue holds by slug (one read per rank kind) and take the taxonomy **above it** from the catalogue's records
(genus → its family → its order), EOL's names only below it; build the identified entity with `Set.of()` common
names, `sightingNotes` null; describe the identified rank now with `InsectRankDescriber.describe(Map.of(rank,
displayName), lineageOf(taxonomy), placement)` and use its description (features from it are ignored); no
`newFeatures`, no assignments; `ranksToDescribe` = new parents and catalogued placeholders above, never the
identified rank. No `writeCitations` here (identification-core cites, Task 6).

- [ ] **Step 1: Failing tests**
  - `InsectRankDescriberTest.describesASpecies` — a species rank on a placed lineage gets a non-placeholder description.
  - `InsectIdentificationReceiverTest.speciesUnderCataloguedGenus_createsNoEolFamily` — P. aurifer page; after `commit`,
    `insectQuery.families().getByName(InsectFamilyName.of("eumenidae"))` is empty and
    `species("polistes-aurifer").genusName()` is `polistes`; returned ref is `insects|SPECIES|polistes-aurifer`.
  - `pageSpecies_hasNoCommonName_andNoFeatures` — `commonNames()` empty; no feature assignments for the rank.
  - `pageSpecies_describedInline_notQueued` — description not the placeholder; published `InsectRanksToDescribe` (if
    any) excludes the species.
  - `catalogued_returnsHeldRank` / `catalogued_emptyForNewRank`.
  - `pageOfUnsupportedRank_refused` — a subspecies/unranked page, rule `identifiableRank`.
- [ ] **Step 2: Run** `mvn -pl domains/insects/insects-core -am test -Dtest='InsectIdentificationReceiverTest,InsectRankDescriberTest'` — Expected: FAIL.
- [ ] **Step 3: Implement** as above. Vision `prepare(PlacedAnswer, String)` is untouched.
- [ ] **Step 4: Run** — Expected: PASS, and `InsectRanksToDescribeTest.aSpecies_isNotDescribable` still passes. Stage.

---

### Task 4: Plants — catalogue a page

**Files:** Modify `domains/plants/plants-core/src/main/java/com/naturalist/plants/PlantIdentificationReceiver.java`;
Test `PlantIdentificationReceiverTest.java`.

**Interfaces:** as Task 3, returning `PlantCatalogIdentification`. Reuse `rungsOf(EolLineage, ...)` and `catalogued(...)`
(already the deepest-catalogued rule). The new identified rank's description, and for a species its growth habit and
life cycle, come from one `describe(rung, lineage, factsOf(List.of(rung)))` call. A species whose call names no habit
or cycle is **refused** (rule `growthHabitNamed` / `lifeCycleNamed`), not cut to the genus: the correction must not
land on a rank the naturalist did not give. Common names `Set.of()`.

- [ ] **Step 1: Failing tests** `pageSpecies_takesHabitAndCycleFromOneCall` (text-generation stub counts 1 call),
  `pageSpecies_withoutHabit_refused`, `pageGenus_underCataloguedFamily_createsOnlyGenus`, `catalogued_returnsHeldRank`.
- [ ] **Step 2: Run** `mvn -pl domains/plants/plants-core -am test -Dtest=PlantIdentificationReceiverTest` — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** — PASS. Stage.

---

### Task 5: Arachnids — catalogue a page

**Files:** Modify `domains/arachnids/arachnids-core/src/main/java/com/naturalist/arachnids/ArachnidIdentificationReceiver.java`
and `ArachnidRankDescriber.java` (admit species, as Task 3); Test `ArachnidIdentificationReceiverTest.java`.

**Interfaces:** as Task 3, returning `ArachnidCatalogIdentification`. A new family needs its hunting strategy from its
`describe` call as the vision path does; a page whose required field stays unnamed is refused (rule as today's
WARN check), never cut to a shallower rank.

- [ ] **Step 1: Failing tests** `pageSpecies_describedInline`, `pageFamily_withoutStrategy_refused`,
  `catalogued_returnsHeldRank`.
- [ ] **Step 2: Run** `mvn -pl domains/arachnids/arachnids-core -am test -Dtest=ArachnidIdentificationReceiverTest` — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** — PASS. Stage.

---

### Task 6: `IdentificationCommand.catalogue` — read, route, gate, charge, create, cite

**Files:**
- Modify: `domains/identification/identification-api/src/main/java/com/naturalist/identification/IdentificationCommand.java`
- Modify: `kernels/identification/src/main/java/com/naturalist/identification/IdentificationRefused.java` (reasons)
- Modify: `domains/identification/identification-core/src/main/java/com/naturalist/identification/IdentificationCommandImpl.java`
  (constructor gains `LibraryCommand`), its Spring wiring in management-console, `identification-core/pom.xml`
  (+ `library-api`), `CLAUDE.md` DAG line `identification-core → … library-api`
- Test: `IdentificationCommandImplTest.java`

**Interfaces:**
- Consumes: `CorrectionLinks` (Task 1), `PagePlacement`, `ReceiverRouting.route(EolPlacement, …)`, receivers' page methods.
- Produces: `EntityRef IdentificationCommand.catalogue(NaturalistName naturalist, CorrectionLinks links, boolean visionEntitled)`.
  New `IdentificationRefused.Reason` values: `UNKNOWN_PAGE`, `RANK_NOT_IDENTIFIABLE`, `NO_RECEIVER`, `NEEDS_VISION`
  (existing `BUDGET_EXHAUSTED` reused).

Order: no current release or `taxa().byPageId` empty → `UNKNOWN_PAGE`; build `EolPlacement(taxon, lineage,
List.of(), release)`; rank not in `ProposedAnswer.IDENTIFIABLE_RANKS` → `RANK_NOT_IDENTIFIABLE`; route → none →
`NO_RECEIVER`; `receiver.catalogued(placement)` present → cite and return it; else `!visionEntitled` → `NEEDS_VISION`;
`budget.reserve(naturalist)` (`BudgetExceededException` → `BUDGET_EXHAUSTED`, through the existing `refuse`);
`prepare(new PagePlacement(...))`, `commit`; cite; return. Citing: `Eol.citation(...)` for the page link,
`OnlineSource` with `AuthoritySource(hostSlug, host)` and slug `<hostSlug>-<rankSlug>-<8 hex of sha256(url)>` for each
other link, each through `libraryCommand.attributeCitation(new CitationAttribution(source, ref, "Cited by a naturalist's correction"))`;
a failing citation is noticed (`Handling.SWALLOWED`) and the rest proceed. No rate limiter, bulkhead or staging.

- [ ] **Step 1: Failing tests**
  - `newPage_withVision_createsChargesOnceAndCites` — budget stub `reserve` called once; ref `insects|SPECIES|polistes-aurifer`;
    library stub got 3 attributions with note `"Cited by a naturalist's correction"` for that ref.
  - `newPage_withoutVision_refusedNothingWritten` — `NEEDS_VISION`; no reserve, no prepare, no attribution.
  - `cataloguedPage_withoutVision_citesAndChargesNothing` — no reserve, no prepare; attributions written.
  - `samePageTwice_chargesOnce` — second call finds it catalogued: total reserves 1.
  - `unknownPage_refused`, `unrankedPage_refused`, `pageOutsideReceivers_refused` (`NO_RECEIVER`).
  - `budgetExhausted_refusedBeforePrepare`.
  - `citationFailure_stillReturnsRank`.
- [ ] **Step 2: Run** `mvn -pl domains/identification/identification-core -am test -Dtest=IdentificationCommandImplTest` — FAIL.
- [ ] **Step 3: Implement**, with each refusal counted through `identifyObserver`-style `methodObserver.refused(...)`.
- [ ] **Step 4: Run** — PASS. Stage.

---

### Task 7: The sighting page's EOL form

**Files:**
- Modify: `domains/ecology/ecology-console/src/main/java/com/naturalist/ecology/console/JournalController.java`
  (constructor gains `IdentificationCommand`; `correctIdentification` gains `@RequestParam("links") @Nullable String links`)
- Modify: `domains/ecology/ecology-console/src/main/jte/ecology/sighting.jte` (third form in "Correct the identification")
- Modify: `domains/ecology/ecology-console/pom.xml` (+ `identification-api`), `CLAUDE.md` DAG line for ecology-console,
  the controller's Spring/test wiring
- Test: `JournalControllerCorrectWebMvcTest.java`

**Interfaces:**
- Consumes: `CorrectionLinks.parse`, `IdentificationCommand.catalogue` (Tasks 1, 6); the request attribute
  `"naturalist.hasVision"` (`Boolean`) for `visionEntitled`.

Flow: `to` and `links` both present or both blank → `?error=correct`. With `links`: parse (refusal → `?error=correctLinks`),
check `from` is one of the viewer's sighting's participants with the existing `StoredSighting` read (else 404 / `?error=correct`),
`catalogue(...)` (an `IdentificationRefused` → `?error=correctRefused&reason=<REASON>`), then the existing
`correctIdentification(me, id, from, landed)` and its existing error handling. The sighting page shows one sentence per
error/reason: unknown page, rank not supported ("EOL page must be an order, family, genus or species"), outside the
app's organisms, needs VISION ("Adding a new organism to the catalogue needs identification access"), budget, links
malformed / two EOL pages / none / more than ten. Form: `<textarea name="links" rows="3"
placeholder="EOL page, e.g. https://eol.org/pages/985049 — then any other sources, one per line">`, hidden `from`,
CSRF, button "Correct". Declare display/margin on the new markup (Pico details/nav defaults).

- [ ] **Step 1: Failing tests**
  - `links_correctsToCataloguedRank` — `catalogue` stub returns `insects|SPECIES|polistes-aurifer`; `correctIdentification`
    called with it; redirect to the sighting.
  - `notAParticipant_cataloguesNothing` — `catalogue` never called.
  - `bothToAndLinks_refused`, `badLinks_showsMessage`, `needsVision_showsMessage`, `withoutVisionAttribute_passesFalse`.
  - `sightingPage_rendersEolForm` — the textarea and placeholder are present for a participant.
- [ ] **Step 2: Run** `mvn -pl domains/ecology/ecology-console -am test -Dtest=JournalControllerCorrectWebMvcTest` — FAIL.
- [ ] **Step 3: Implement.**
- [ ] **Step 4: Run** — PASS. Stage.

---

### Task 8: Gates and the real case

- [ ] **Step 1:** `mvn install -DskipTests && mvn verify -pl domains/identification,domains/insects,domains/plants,domains/arachnids,domains/ecology,apps/management-console -amd` — Expected: BUILD SUCCESS (the console `PackagedJarIT` included).
- [ ] **Step 2:** `mvn rewrite:run` (no `-q`); review `git diff`; fix every `/*~~>*/` marker by hand; re-run only if markers were fixed — Expected: second run changes nothing.
- [ ] **Step 3:** the credential grep from CLAUDE.md — Expected: no output.
- [ ] **Step 4:** after Maven finishes, dispatch `observability-reviewer` with checkout, base `37c84fe78`, and pin
  (`git diff 37c84fe78 -- '*/src/main/java/*' | git hash-object --stdin`); fix main-section findings; re-dispatch until `No findings`.
- [ ] **Step 5:** run the console (`mvn install` first), sign in as Pat, open the Polistes sighting, give
  `https://eol.org/pages/985049` plus a BugGuide link; Expected: the sighting shows *Polistes aurifer*, the photo is on
  `/insects/species/polistes-aurifer`, its Citations list both links with the correction note, `/insects/families/eumenidae`
  is 404, and `/admin/usage` shows one unit charged. Stage; Pat commits.
