# EOL TraitBank, part 3: the EOL console — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A public browser for EOL under `/eol`. Search a name, open any EOL taxon, walk its lineage and children, and read its TraitBank facts by kind. Every fact carries its attribution.

**Architecture:** A new console module, `external-authorities/eol/eol-console`, with one controller, `EolController`. The controller reads only the two namespace ports, `EolHierarchyQuery` and `EolTraitQuery`. A package-private assembler, `EolTaxonPages`, collates a taxon page in a fixed number of calls, and JTE templates under `eol/` render it. Tests are `@WebMvcTest` slices plus template-render tests over a new `eol-test-context` facade. `management-console` composes the module (it already wires `eol-core` and `eol-repository-rdbms`).

**Tech Stack:** Spring MVC (Boot 4), JTE, JUnit 5 with AssertJ, `adapters/spring-console-test`.

**Spec:** [`2026-12-09-eol-traits-design.md`](2026-12-09-eol-traits-design.md), sections "The browser" and "Licence and attribution". Part 1 is [`2026-12-09-eol-traits-plan.md`](2026-12-09-eol-traits-plan.md) and part 2 [`2026-12-10-eol-traits-queries-plan.md`](2026-12-10-eol-traits-queries-plan.md); both shipped the ports this plan reads.

## Scope

This plan is design order-of-work item 7, as two PRs:
- **PR 6:** the module, its pages and its wiring.
- **PR 7:** catalogue rank pages link to `/eol/lookup`, and clade pages link to `/eol/pages/{pageId}` instead of eol.org.

Left out:
- the "On EOL" search section (item 8, `TaxonQuery.startingWith`);
- the release watch and its status on `/eol` (item 9). `/eol` shows each current release, and nothing about newer published ones;
- the record count per resource on `/eol/resources`. No port gives it, and a count over 19.6M records per page view is a query of its own. The resource page links to eol.org's resource page, which has the count.

## Global Constraints

- Every rule in the root `CLAUDE.md` applies: no `var`, no star imports, Observer chains with one constraint per line, and every third-party version in the root pom only.
- Console conventions (`apps/CLAUDE.md`, memory):
  - `eol-console` is an adapter. It depends on `eol-api`, never on `eol-core` at compile scope, and `eol-core` only through `eol-test-context` at test scope.
  - Controller tests are `@WebMvcTest` slices with `ConsoleSliceRenderConfiguration`; template tests render through `ConsoleSliceTemplates`. Never copy a `TestTemplateEngine`.
  - `layout/page.jte` is untouched. Templates reference only spring-web types beyond the EOL model.
  - Any new `nav` list, `li`, link or `summary` declares `display` and `margin` explicitly (Pico leaks).
- Pages are public: `GET /eol/**` joins the anonymous-browse `permitAll` list in `SecurityConfiguration`.
- **Attribution on every fact:** each rendered fact shows its `EolAttribution`:
  - the resource title, and the partner when present;
  - the licence `label()`, linked to `deed()` when it has one;
  - "source ↗" when `source` is present;
  - "record ↗" to `record`, EOL's record page.
- **Observability** (`docs/observability-standards.md`):
  - A path variable or request parameter that is not a valid value is counted at `INFO` and answered with the not-found page and a 404, without a lookup.
  - A valid page id or term with nothing behind it is counted at `INFO` (`taxonFound`, `termFound`) and answered the same way.
  - Assembled read models are observed at `WARN` and left out (list rows), or answered with the not-found page (the one subject of a page).
- **Selects per taxon page are fixed**, whatever the page holds:
  - taxon by page id;
  - lineage;
  - one page of children;
  - `pageTraits().forPage`, which takes 7 selects. Its one terms read also covers every value, unit, sex,
    life-stage and statistical-method term the shown facts use, handed on as `EolPageTraits.terms()`;
  - `taxa().byPageIds` for the "inherited from" pages and the page values.

  The facts page reads one predicate's page of records, then `traits().attributions(TraitCollection)` on the
  records in hand (resources and metadata, no re-read by name) and one `terms().byUris`.
  No call runs per fact (`NoSelectInIteration`), and no select repeats within a request (the N+1 gate counts
  across the controller's calls).
- Paths: `/eol`, `/eol/pages/{pageId}`, `/eol/pages/{pageId}/traits/{term}` (`term` is the predicate's `EolTermName` slug), `/eol/lookup?name=&rank=`, `/eol/resources`, `/eol/resources/{resource}` (`EolResourceName` slug).

## Review Focus

1. **A page with no facts, or a taxon with no page.** A DH taxon with a page id but no TraitBank facts still renders: name, lineage and children, with "EOL TraitBank holds no facts for this taxon". Test: the Metazoa page id `1` renders with that sentence.
2. **The licence `unknown`.** It shows the label "licence not stated by EOL", with no deed link. It never hides the fact. Test: a template render with an `EolAttribution` whose licence is unknown.
3. **Values of every kind.** A term value shows its label (falling back to the URI), a measurement shows the value in its units' label, a literal its text, and a page value links to `/eol/pages/{id}` under that page's canonical name (falling back to "page {id}"). Test: render a group holding each kind.
4. **Paging past the own records into the inherited ones** on `/traits/{term}`. Every fact on page 2 still carries its attribution and its "inherited from" line. Test: the Danaus straddle case from part 2, page size 1.
5. **Lookup with no match, one match without a page id, or a rank that does not parse.**
   - No match: 404 with "EOL has no taxon named …".
   - One match without a page id: listed, not redirected (there is no page to open).
   - A blank or invalid name, or an invalid rank: counted at `INFO`, and answers the lookup page with a 404.

   Tests in `EolControllerWebMvcTest`.

---

### Task 1 (PR 6): `eol-test-context` and the `eol-console` module skeleton

**Files:**
- Create `external-authorities/eol/eol-test-context/pom.xml` and `src/main/java/com/naturalist/authority/eol/EolTestContext.java`. It is shaped like `GardenTestContext`: it depends on `eol-api`, `eol-core`, `eol-repository-test` and `eol-core`'s test-jar. Its accessors are `EolHierarchyQuery hierarchy()` and `EolTraitQuery traits()`.
- Create `external-authorities/eol/eol-console/pom.xml`, shaped like `garden-console`'s: `eol-api`, `spring-web`, `spring-context`, and `jakarta.servlet-api` provided. At test scope: `eol-test-context`, `eol-repository-test`, `spring-console-test` and `framework-test`.
- Modify `external-authorities/eol/pom.xml` (modules) and the root pom's `dependencyManagement` (two entries).
- Modify `adapters/spring-console-test/.../ConsoleSliceTemplates.java` and `apps/management-console/.../JteConfiguration.java`. Both also scan `external-authorities/*/*/src/main/jte`, after `domains`.

**Interfaces:** `EolTestContext.create(NaturalistDatabase)`, `.hierarchy()`, `.traits()`.

- [ ] Build both modules: `mvn -o install -pl external-authorities/eol/eol-test-context,external-authorities/eol/eol-console -am -DskipTests`. It should end with BUILD SUCCESS.

### Task 2 (PR 6): the taxon page

**Files:**
- Create in `eol-console`, package `com.naturalist.authority.eol.console`:
  - `EolController`: `@Controller`, `@RequestMapping("/eol")`, with a bean constructor taking `EolHierarchyQuery` and `EolTraitQuery`.
  - `EolTaxonPages`, package-private, which assembles the view.
  - `EolTaxonPage`, a `ReadModel` record:
    ```java
    record EolTaxonPage(
            EolTaxon taxon,
            EolLineage lineage,
            Page<EolTaxon> children,
            @Nullable EolPageTraits traits,
            Map<EolTermUri, EolTerm> terms,
            Map<EolPageId, EolTaxon> pages
    )
    ```
    `label(EolTermUri)` gives the term's label, else its URI. `pageName(EolPageId)` gives the canonical name, else `"page " + id`.
- Templates `src/main/jte/eol/`:
  - `taxon.jte`;
  - `fact.jte`, one fact with its value and attribution line, shared with the traits page;
  - `attribution.jte`;
  - `not-found.jte`.
- Tests:
  - `EolConsoleTemplateTest`: render tests over `EolTestContext`.
  - `EolControllerTestConfig` and `EolControllerWebMvcTest`: slices, as garden does.

**Interfaces:**
- Consumes `EolHierarchyQuery.taxa().byPageId / lineage / children / byPageIds`, `EolTraitQuery.pageTraits().forPage` and `terms().byUris`.
- Produces `GET /eol/pages/{pageId}` (view `eol/taxon`, model attribute `page`). `fact.jte` takes `(EolTrait trait, @Nullable EolPageId inheritedFrom, EolAttribution attribution, EolTaxonPage page)`.

- [ ] **Tests first:**
  - `taxon_apisMellifera_showsNameLineageAndFactsByKind`: the body contains "Apis mellifera" and "species". It has a lineage link to `/eol/pages/1` (Metazoa). Its group headings carry their counts, the largest group first. It has "CC BY 4.0" linked to the deed, and a `https://eol.org/records/` link.
  - `taxon_metazoa_hasNoFacts_saysSo`.
  - `taxon_danaus_marksInheritedFacts`: contains "inherited from" and a link to the inheriting page.
  - `taxon_pageIdNotANumber_isNotFound_countedAtInfo` (`EolController.taxon.pageId`).
  - `taxon_unknownPageId_isNotFound_countedAtInfo` (`taxonFound`).
  - Template test `fact_rendersEachValueKind` (Review Focus 3), and `attribution_unknownLicence_saysNotStated_noDeed` (Review Focus 2).
- [ ] Implement. Every group with more than `FIRST_PER_GROUP` records shows "show all n", linking to `/eol/pages/{id}/traits/{term slug}`. Children use `PageRequest.console(page)` and `components.pager`. The header links to eol.org through `Eol.deepLink`.
- [ ] Run `mvn -o verify -pl external-authorities/eol/eol-console`. It should end with BUILD SUCCESS.

### Task 3 (PR 6): one kind of fact, lookup, resources, index

**Files:** `EolController` gains the routes below. Templates `eol/traits.jte`, `eol/lookup.jte`, `eol/resources.jte`, `eol/resource.jte`, `eol/index.jte`.

**Routes:**
- `GET /eol/pages/{pageId}/traits/{term}?page=`: `terms().getByName(term)`, then `traits().forPage(pageId, uri, PageRequest.console(page))`. Then one `traits().attributions(names)`, one `terms().byUris` and one `taxa().byPageIds` per rendered page. Every row goes through `fact.jte`.
- `GET /eol/lookup?name=&rank=`: `taxa().matching(EolSearchName.of(name), rank == null ? null : EolRank.of(rank))`.
  - Exactly one match with a page id: redirect to `/eol/pages/{id}`.
  - Otherwise: list each match with its rank, and the synonym it came through, if any.
  - None: 404.
- `GET /eol/resources?page=`: `resources().all(PageRequest.console(page))`, with invalid rows left out at `WARN` through `Pages.validRows`.
- `GET /eol/resources/{resource}`: the title, partner (linked to `partnerHome`), licence and its origin, description, the Zenodo record, and a link to `https://eol.org/resources/{id}`.
- `GET /eol`: the lookup form (name, optional rank), and the current DH release and TraitBank release, each with its counts, snapshot and Zenodo record, "none imported" when empty. It also links to `/eol/resources`.

- [ ] **Tests first** (`EolControllerWebMvcTest`):
  - `traits_danausPaged_straddlesOwnAndInherited` (Review Focus 4);
  - `traits_unknownTerm_isNotFound`;
  - `lookup_apisMellifera_redirectsToItsPage`;
  - `lookup_noMatch_isNotFound`;
  - `lookup_blankName_isNotFound_countedAtInfo`;
  - `resources_listsTheSampleResourcesWithLicences`;
  - `resource_unknownSlug_isNotFound`;
  - `index_showsBothReleases`.
- [ ] Implement, then run `mvn -o verify -pl external-authorities/eol/eol-console`.

### Task 4 (PR 6): wiring into `management-console`

**Files:**
- `apps/management-console/pom.xml`: add the `eol-console` dependency, and a `gather-templates` line for `external-authorities/eol/eol-console/src/main/jte`.
- `SecurityConfiguration`: add `"/eol/**"` to the anonymous GET `permitAll` list.
- `layout/page.jte`'s nav: one `<li><a href="/eol">EOL</a></li>` in the existing Tree of Life group, beside "Tree of Life". It reuses that list's markup, so no new list is introduced.
- `PackagedJarIT`: `GET /eol/pages/1045608` answers 200 with "Apis mellifera". The standing DB's `eol_traits` is the seed.
- `EolConsoleWiringTest` (`@SpringBootTest`, mock-data): `GET /eol/pages/1045608` as an anonymous visitor answers 200 and shows the attribution line.
- Docs:
  - root `CLAUDE.md`: module layout and DAG, `eol-console → eol-api, spring-web`;
  - `external-authorities/eol/CLAUDE.md`: module list and a line on the console;
  - this plan's checkboxes.

- [ ] Run `mvn -o verify -pl apps/management-console` (unit and `@SpringBootTest`), then `mvn -o verify -pl apps/management-console -Dit.test=PackagedJarIT` against 5432.
- [ ] Run the console (`spring-boot:run` on 5432), open `/eol/pages/1045608` in the browser pane, and check:
  - the lineage;
  - the facts grouped with counts;
  - each fact's attribution line;
  - a "record ↗" link resolving to an eol.org record URL;
  - no layout leak in the nav.
- [ ] Gates, then commit PR 6 with this plan:
  - scoped verify;
  - `rewrite:run`;
  - the credential grep;
  - the observability review.

### Task 5 (PR 7): link the catalogue to the browser

**Files:**
- The insects, plants and arachnids rank-page templates (species, and genus where shown): a "Facts on EOL" link to `/eol/lookup?name=<scientific name, URL-encoded>&rank=<rank>`.
- The clade detail templates (insects, plants, arachnids, library): where the clade's `eolPage` is an `https://eol.org/pages/{id}` link, link `/eol/pages/{id}` beside the eol.org one.

  One helper in `eol-api`, `Eol.pageIdOf(WebAddress)`, gives `Optional<EolPageId>` parsed from an eol.org page link. The templates call it statically (each console already reaches `eol-api` through `clades-api` or `library-api`), so no console depends on another.
- Tests: each console's existing template test gains an assertion on the new link, and `EolTest` covers the parse (a valid link, another host, and a non-numeric id).

- [ ] Tests first, implement, run scoped verify `-pl <the four consoles> -amd`, run the gates, commit.
