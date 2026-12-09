# Clades Domain (Part 2a) Implementation Plan

> **Superseded in part (2026-12-08):** after review, Pat split the one `Clade` entity into a `CladeInfo` entity, a
> `CladeReference` entity and a `Clade` aggregate (design doc, "Model"). The file names below for the api,
> repository-test, core and rdbms layers are the single-entity ones this plan was built with; `domains/clades/CLAUDE.md`
> has the layout as built.

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A new `domains/clades` (api / core / repository-test / repository-rdbms) holding the 32
clades as data — bookmarks on EOL nodes and between-rungs clades placed by their EOL boundaries —
with nothing yet reading it.

**Architecture:** Built the way arachnids is (newest domain to the pattern; insects is the
tie-breaker). One `NamedEntity`, `Clade`, keyed by `CladeName`, with a sealed `Placement`
(`OnEol` / `BetweenRungs`). A `CladeCommand` enforces the cross-clade rules. `CladeName` moves to
`domains/identifiers` (design Part 1 step 1) so the new api does not depend on `kernels/clades`. No
consumer switches to it here: that is Part 2b, after the EOL import lands.

**Tech Stack:** Java 25 records, Jackson, MyBatis + Postgres, JUnit 5 / AssertJ, OpenRewrite gates.

**Spec:** [`2026-12-08-clades-domain-design.md`](2026-12-08-clades-domain-design.md) (Part 2, "Model"
and "Modules and storage"; Part 1 step 1).

## Global Constraints

- Root `CLAUDE.md`, `domains/CLAUDE.md`, `docs/observability-standards.md`; arachnids is the template.
- No `var`, no star imports, IntelliJ format (`mvn rewrite:run`). Every third-party version in root
  `pom.xml` `<properties>` only; module poms use reactor versions via `dependencyManagement`.
- Argument checks through the `Observer` (`observer.arguments("m", ...)`); bean constructors keep
  `Objects.requireNonNull`.
- Mock repository methods beyond the inherited ones validate their arguments and have a
  null-rejection contract test.
- Never weaken a gate or test to go green.
- Worktree builds pass `-Dmaven.repo.local=<worktree>/temp/m2`.
- Nothing in `kernels/clades` changes behaviour; no consumer of it changes.
- The 32 descriptions migrate **verbatim**.

## Review Focus

1. A `BetweenRungs` clade with no reference is refused at construction (record invariant), and
   from JSON load. — Task 2 test.
2. Two clades bookmarking the same EOL node are refused by the command, not silently both stored.
   — Task 4 test.
3. Two between-rungs clades under one upper with overlapping, non-nested lower sets are refused;
   nested (Sophophora inside Drosophilinae: different uppers) and disjoint (Fabids/Malvids) are
   accepted. — Task 4 tests.
4. A reference naming no library citation is refused by the command. — Task 4 test; and every
   seed reference exists in library's `citations.json` — Task 4 data test.
5. `touchingEolNodes` with an empty set answers empty without a select; with a node that is only
   some clade's *lower* boundary, it finds that clade. — Task 3 contract + Task 5 IT.

---

### Task 1: `CladeName` to identifiers

**Files:**
- Move: `kernels/clades/src/main/java/com/naturalist/clades/CladeName.java` →
  `domains/identifiers/src/main/java/com/naturalist/clades/CladeName.java` (same package); add
  `@JsonCreator` on `of`.
- Move: `kernels/clades/src/test/java/com/naturalist/clades/CladeNameTest.java` →
  `domains/identifiers/src/test/java/com/naturalist/clades/CladeNameTest.java` if it depends only on
  `CladeName`; otherwise keep it and leave the `Clade.find` cases in the kernel.
- Modify: `kernels/clades/pom.xml` (add `identifiers`).

- [ ] Run `mvn -Dmaven.repo.local=temp/m2 install -DskipTests -q -pl domains/identifiers,kernels/clades -am` then `mvn ... verify -pl kernels/clades,domains/identifiers` → PASS.
- [ ] Root `CLAUDE.md` DAG: `clades → framework, field-notes` becomes `clades → framework, identifiers, field-notes`.

### Task 2: `clades-api` model

**Files:** `domains/clades/{pom.xml,CLAUDE.md}`, `domains/clades/clades-api/pom.xml`; in
`clades-api/src/main/java/com/naturalist/clades/`: `Clade.java`, `Placement.java`,
`CladesRepository.java`, `CladeQuery.java`, `CladeCommand.java`, `CladeEntityCollections.java`;
test `CladeTest.java`. Root `pom.xml` dependencyManagement (DOMAIN section, alphabetical) for all four
modules; `domains/pom.xml` `<module>clades</module>`.

**Interfaces (Produces):**
- `record Clade(CladeName name, String displayName, Description description, Placement placement, Set<CitationName> references) implements NamedEntity<CladeName>`; `MAX_DISPLAY_NAME_LENGTH = 128`.
- `sealed interface Placement extends ValueObject permits Placement.OnEol, Placement.BetweenRungs`,
  Jackson `@JsonTypeInfo(use = NAME, property = "kind")`, names `ON_EOL`, `BETWEEN_RUNGS`;
  `Set<EolPageId> nodes()` = every EOL node the placement names.
  `record OnEol(EolPageId node)`; `record BetweenRungs(EolPageId upper, Set<EolPageId> lower)`.
- `class CladesRepository { protected interface CladeRepository extends EntityRepository<CladeName, Clade> { List<Clade> getByEolNodes(Set<EolPageId> nodes); } }`
  — `getByEolNodes`: every clade whose `OnEol.node`, `BetweenRungs.upper` or any `lower` is in `nodes`.
- `interface CladeQuery extends EntityQuery<CladeName, Clade, CladeCollection> { CladeCollection touchingEolNodes(Set<EolPageId> nodes); }`
- `interface CladeCommand extends EntityCommand<CladeName, Clade>`
- `CladeEntityCollections.CladeCollection` (copy `OrderCollection`).

- [ ] **Test** `CladeTest`: a valid `OnEol` clade with no references is valid; `BetweenRungs` with
  empty `references` is invalid (`InvariantViolationException` from the record's observed
  construction, as other records do); `BetweenRungs` with empty `lower` invalid; `upper` in `lower`
  invalid; blank `displayName` invalid; Jackson round-trip of both placements
  (`{"kind":"BETWEEN_RUNGS","upper":"47107717","lower":["4276"]}`).
- [ ] Implement; invariants: `entityName(name)`, `notBlank`+`maxLength(displayName)`,
  `valueObject(description)`, `valueObject(placement)`, `entityNameCollection(references)`,
  `isTrue(placement is OnEol || !references.isEmpty(), "betweenRungsHasReference")`. Placement
  records: `namedValue(node)`; `namedValue(upper)`, `notEmpty(lower)`, `isFalse(lower.contains(upper))`.
- [ ] `clades-api` deps: framework, identifiers, field-notes, authority, eol-api; test framework-test.
  Root `CLAUDE.md`: rule 1 gains "`eol-api` in clades"; DAG gains
  `clades-api → framework, identifiers, field-notes, authority, eol-api`.
- [ ] `mvn ... verify -pl domains/clades/clades-api -am` → PASS.

### Task 3: `clades-repository-test`: seed, mock, contract

**Files:** `clades-repository-test/pom.xml`; `CladeTestEntitySource`, `CladeRepositoryMock`,
`CladeRepositoryTest` (main); `CladeRepositoryMockTest`, `CladeTestEntitySourceTest` (test);
`src/main/resources/clades/clades.json`; `domains/identifiers-test/.../clades/TestCladesIdentifiers.java`;
a one-shot migration script in `temp/` (not committed) that writes `clades.json` from the kernel
records.

**Seed values** (EOL DH 3.2, page ids):

| name | placement |
|---|---|
| eukaryota 2908256, animalia 1 (EOL Metazoa), arthropoda 164, insecta 344, holometabola 3016961 (EOL Endopterygota), hemiptera 539, blattodea 413, lepidoptera 747, papilionoidea 854, papilionidae 884, apoidea 676, anthophila 95037, arachnida 165, plantae 42430800 (EOL Archaeplastida), angiosperms 282, magnoliids 47105706, monocots 8772139, eudicots 283, superrosids 47107716, rosids 47107717, superasterids 47127779, asterids 2515513 | `OnEol` |
| fabids | upper 47107717 (Rosids); lower 4276 Fabales, 4188 Malpighiales, 4385 Rosales; ref `apg-iv-2016` |
| malvids | upper 47107717; lower 4207 Brassicales, 284 Geraniales, 4311 Sapindales; ref `apg-iv-2016` |
| lamiids | upper 2515513 (Asterids); lower 6349111 Boraginales, 4300 Lamiales, 4430 Solanales; ref `apg-iv-2016` |
| campanulids | upper 2515513; lower 4199 Apiales, 4205 Asterales; ref `apg-iv-2016` |
| commelinids | upper 8772139 (Monocots); lower 4075 Poales; ref `apg-iv-2016` |
| drosophilinae | upper 462 Drosophilidae; lower 46807741 *Drosophila*; ref `finet-2021-drosophyla` |
| sophophora | upper 46807741; lower 733739 *D. melanogaster*; ref `finet-2021-drosophyla` |
| drosophila-sensu-stricto | upper 46807741; lower 733824 *D. funebris*; ref `finet-2021-drosophyla` |
| troidini | upper 884 Papilionidae; lower 46947847 *Battus*; ref `silva-brandao-2005-troidini` |
| termitoidae | upper 679 Blattoidea; lower 744 Rhinotermitidae; ref `eggleton-2007-termitoidae` |

Lower sets are the EOL nodes of the taxa whose `placedIn` (or `InsectCladeAnchors` override) names
the clade today. `displayName` and `description` are copied from each record verbatim.

- [ ] **Contract** `CladeRepositoryTest extends EntityRepositoryTest<CladeName, Clade>` (copy
  `ArachnidOrderRepositoryTest`; `newEntity` an `OnEol` at a random numeric page id) plus:
  `getByEolNodes(Set.of(4276))` contains `fabids`; `getByEolNodes(Set.of(47107717))` contains
  `rosids`, `fabids`, `malvids`; `getByEolNodes(Set.of())` is empty; `getByEolNodes(null)` throws.
- [ ] Mock: filter `entityStream()` by `placement().nodes()` intersecting `nodes`; validate
  `notNull(nodes)` + `noNullElements`.
- [ ] `mvn ... verify -pl domains/clades/clades-repository-test -am` → PASS (32 records load).

### Task 4: `clades-core`: query and command

**Files:** `clades-core/pom.xml` (deps clades-api, framework, library-api; test clades-repository-test,
library-test-context or library-repository-test, framework-test; test-jar plugin as arachnids);
`CladeQueryImpl`, `CladeCommandImpl`; tests `CladeCommandImplTest`, `CladeQueryImplTest`,
`CladeSeedDataTest`, `CladesTestContextInternal` + `META-INF/services/com.naturalist.test.context.TestContext`.
Library `citations.json` gains the four citations below (library-repository-test).

**Citations** (`kind` `ONLINE_SOURCE`, source `{"id":"doi","displayName":"Digital Object Identifier"}`):
- `apg-iv-2016` — "An update of the Angiosperm Phylogeny Group classification for the orders and
  families of flowering plants: APG IV", The Angiosperm Phylogeny Group, 2016,
  `https://doi.org/10.1111/boj.12385`
- `eggleton-2007-termitoidae` — "Response to Lo et al.", Eggleton, Beccaloni & Inward, 2007,
  `https://doi.org/10.1098/rsbl.2007.0367`
- `silva-brandao-2005-troidini` — "Phylogenetic relationships of butterflies of the tribe Troidini
  (Lepidoptera, Papilionidae, Papilioninae) based on COI, COII, and EF-1α genes", Silva-Brandão et
  al., 2005, `https://doi.org/10.1016/j.ympev.2005.04.007`
- `finet-2021-drosophyla` — "DrosoPhyla: resources for drosophilid phylogeny and systematics",
  Finet et al., 2021, `https://doi.org/10.1093/gbe/evab179`

**Command rules** (`CladeCommandImpl extends AbstractEntityCommand`, overriding `doInsert`,
`doUpdate`, `doSave` through one `checkPlacement(Clade)`; one `getByEolNodes(placement.nodes())`
read, the clade itself excluded by name; one `CitationQuery.findByNameSet(references)` read):
1. `OnEol`: no other clade is `OnEol` at the same node (`uniqueBookmark`).
2. `BetweenRungs`: for every other `BetweenRungs` with the same `upper`, the two `lower` sets are
   disjoint or one contains the other (`nestedOrDisjoint`).
3. Every reference names a library citation (`referencesKnown`).
Each is an observed state constraint that throws (`InvariantViolationException`).

- [ ] Tests: each rule refused, plus accepted cases: Fabids beside Malvids; Sophophora beside
  Drosophilinae; an update of a clade to itself (no self-collision). `CladeSeedDataTest`: every seed
  clade passes `checkPlacement` against the rest, and every seed reference resolves.
- [ ] `CladeQueryImpl.touchingEolNodes` validates and delegates; `findByNameSet` as arachnids.
- [ ] `mvn ... verify -pl domains/clades/clades-core -am` → PASS. Root `CLAUDE.md`: `clades-core →
  clades-api, library-api` (rule 2).

### Task 5: `clades-repository-rdbms` + seeder

**Files:** `clades-repository-rdbms/pom.xml` (copy arachnids'); `schema/clades.sql`; `CladeDbo`,
`CladeLowerBoundaryDbo`, `CladeReferenceDbo`, `CladeMapper`, `CladeEntityRepositoryRdbms`,
`CladeTransaction`; ITs `CladeEntityRepositoryRdbmsIT`, `CladesSchemaDriftIT`,
`CladesRdbmsTransactionProxyTest`. Seeder: `apps/test-db-seeder/.../clades/CladeSeeder.java`,
`seeder/CladesSeeding.java`, a `clades` line in `TestDbSeeder`, poms.

**Schema:**
```sql
CREATE TABLE clade (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(64) NOT NULL UNIQUE,
    display_name VARCHAR(128) NOT NULL,
    placement_kind VARCHAR(16) NOT NULL CHECK (placement_kind IN ('ON_EOL','BETWEEN_RUNGS')),
    eol_page_id VARCHAR(32) NOT NULL,          -- OnEol.node or BetweenRungs.upper
    description_preschool TEXT NOT NULL, description_elementary TEXT NOT NULL,
    description_secondary TEXT NOT NULL, description_university TEXT NOT NULL);
CREATE INDEX clade_eol_page_id ON clade (eol_page_id);
CREATE TABLE clade_lower_boundary (clade_id BIGINT NOT NULL REFERENCES clade(id),
    eol_page_id VARCHAR(32) NOT NULL, PRIMARY KEY (clade_id, eol_page_id));
CREATE INDEX clade_lower_boundary_eol_page_id ON clade_lower_boundary (eol_page_id);
CREATE TABLE clade_reference (clade_id BIGINT NOT NULL REFERENCES clade(id),
    citation_name VARCHAR(200) NOT NULL, PRIMARY KEY (clade_id, citation_name));  -- no FK: library
```
`getByEolNodes`: one select of names (`clade.eol_page_id IN (...)` UNION lower boundary join),
then the usual batched assemble (parents by name set + one select per child table). Empty set: no
select.

- [ ] ITs re-run the Task 3 contract on Postgres (copy arachnids); drift IT; proxy test lists
  `CladeTransaction`.
- [ ] Seed the standing DB: `mvn ... -pl apps/test-db-seeder exec:java -Dexec.args="clades"`; check
  `usage_event`/`usage_alert` stay empty.
- [ ] `mvn ... verify -pl domains/clades/clades-repository-rdbms -am` → PASS.
- [ ] Not wired into `management-console` or `DeploymentDbInitializer` (Part 2b).

### Task 6: Gates

- [ ] `mvn verify -pl domains/identifiers,kernels/clades,domains/clades/clades-api,domains/clades/clades-core,domains/clades/clades-repository-test,domains/clades/clades-repository-rdbms,domains/library/library-repository-test,apps/test-db-seeder -amd`.
- [ ] `mvn install -DskipTests && mvn rewrite:run` (worktree m2); review diff; fix markers.
- [ ] Credential grep from root `CLAUDE.md`.
- [ ] Observability reviewer on `src/main/java` diff against `main`; fix findings.
- [ ] Changes left on branch `feature/clades-domain` for Pat's review.
