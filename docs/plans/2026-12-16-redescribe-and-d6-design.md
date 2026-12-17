# Redescribe a placeholder rank, and finish D6: descriptions grounded in TraitBank

**Status:** Approved by Pat, 2026-12-16.
**Builds on:** [EOL identification design](2026-12-09-eol-identification-design.md) step 5 / D6
(parent-rank descriptions, PL-13), [EOL TraitBank design](2026-12-09-eol-traits-design.md) (the
trait model and `EolTraitQuery`).

## Why

Twelve insect ranks still show "Identified via vision -- description pending." in all four Durrell
levels: order Odonata; families Vespidae, Pentatomidae, Libellulidae, Aeshnidae, Lygaeidae; genera
Lygaeus, Anax, Libellula, Papilio, Agraulis, Bagrada (live database, 2026-12-16). They were
catalogued while the authority lookup missed every parent rank (PL-13). The lookup now passes, but a
rank's description is written only when the rank is new, so nothing ever rewrites these.

D6 asked for parent-rank descriptions written from EOL facts, "and TraitBank traits once that source
exists and its facts carry per-resource attribution". TraitBank is now imported and every fact carries
an `EolAttribution`, but nothing gives those facts to the description writer: its only source is the
name, rank and lineage. Pat, 2026-12-16: use the redescribe action as the occasion to complete D6's
missing steps.

## Goals

1. **Grounded descriptions.** The description writer's source for a parent rank holds its lineage, its
   number of child taxa, and its TraitBank facts, in all three organism domains (insects, plants,
   arachnids).
2. **Every fact used is cited.** Each TraitBank record folded into a description becomes a library
   citation on that rank (`EolAttribution.citation()`), as the TraitBank design intends.
3. **Redescribe.** An admin can rewrite a placeholder rank's four descriptions from the same source,
   from that rank's page. Insects only: no plant or arachnid rank holds the placeholder.
4. **One placeholder.** `RankDescriptionWriter.FALLBACK_DESCRIPTION` and
   `InsectCatalogIdentificationTransaction.PLACEHOLDER` collapse into one constant (they differ today
   only by `--` versus an em dash), so "is this a placeholder" has one answer.
## Non-goals

- **The model-written label** (D6, goal 5 of the identification design). No current signal tells
  model text from hand-written text, and a reliable one needs a stored flag in three domains. Parked
  as PL-33 (Pat, 2026-12-16). The facts in the text are still cited.
- **Field marks.** Pat first asked for field marks too; the data check (below) showed TraitBank holds
  no morphology for these ranks, so field marks written now would come from the model's general
  knowledge, against the writer's "only reshape what the source says" rule. Redescribe writes
  descriptions only and discards the `features` the writer returns. Field marks still arrive from a
  photo identified at that rank.
- **Common names.** D6 lists them, but our EOL import holds no vernacular names. Left for when one does.
- **Redescribing hand-written text.** Only a rank still holding the placeholder can be redescribed.
- **Bulk redescribe.** One rank per click; there are twelve.
- **Near-duplicate feature dedup for parent ranks.** Unchanged.

## Anti-goals

- A description that states something no source holds. The writer's grounding rule stays as it is.
- Overwriting a curated (seeded or hand-written) description.
- A fact in a description with no citation on the page.

## What the data holds (checked 2026-12-16)

Vespidae is EOL page 5242 (31072 is Polistes). Its TraitBank facts: habitat *temperate*, distribution
*Mozambique*, and inherited *diurnal*, *holometabolous*, *bilaterally symmetric*, *multicellular*;
the rest are bookkeeping (record counts in GBIF, iNat, BOLD, GenBank, GGBN, BHL and "records in X?"
flags). Polistes adds fossil range and *skeleton contains chitin*. No morphology on either. The
written articles on eol.org are not in our import.

## Approaches (Pat picked A, 2026-12-16)

| | Approach | Trade-off |
|---|---|---|
| **A** | **The EOL side builds the source.** | **Picked.** One place formats lineage, child count and TraitBank facts, and lists the citations. Costs a component on the kernel record `AuthorityContent`. |
| B | Each receiver reads TraitBank itself. | `AuthorityContent` unchanged, but the fact formatting is written three times and insects-core gains an `eol-api` dependency. |
| C | The writer takes structured facts instead of text. | Most control over the prompt, but `kernels/identification` cannot see EOL types; it needs a new generic fact type first. More work, no gain today. |

**Correction to A, found while writing this:** only insects reaches EOL through `ExternalAuthority`
(`EolHierarchyAuthority.fetchContent`). Plants and arachnids build their own `lineageSummary` text
from the `EolLineage` their placement returns and pass it to the writer directly. So "put it in the
authority" alone would reach insects only. A as built: **one source builder on the EOL side**, called
by `EolHierarchyAuthority.fetchContent` (insects) and by the plants and arachnids receivers in place of
their `lineageSummary`. The formatting still lives in one place, which was the point of A.

**Amendment, Pat 2026-12-16 (after the build):** the EOL data is our own Postgres import, so batching
across ranks is possible and the single-reference `ExternalAuthority` seam was the only obstacle. Pat
ruled that insects-core, and any other `<domain>-core`, may depend on `eol-api`. Insects now describes
from `EolRankSource` directly, like plants and arachnids: one placement of the lineage, then one
`factsFor` call for every new rank. `fetchContent` and `AuthorityContent.citations` (§2) have no
production caller; `ExternalAuthority` stays for the "Identified via vision" reference. The batched
query ports answer behavioral collections with `forPage(EolPageId)` instead of maps (Pat: "consider a
behavioral collection rather than a map"), and the redescribe command throws a typed refusal per case
(`RankNotCataloguedException`, `DescriptionNotAPlaceholderException`, `DescriptionNotWrittenException`)
so the controller answers by type without a second read. Where §2 and §3 say insects goes through
`fetchContent`, this amendment wins.

## Design

### 1. The rank source (eol-api port, eol-core implementation)

A read port on the EOL side, given a page (and the lineage, which every caller already holds),
answers a **rank source**: the source text for the writer, and the citations for the facts the text
uses (`List<OnlineSource>`, from each fact's `EolAttribution.citation()`).

The text holds, in this order:
- the rank line and lineage, as `EolHierarchyAuthority.describe` writes them today;
- its number of direct child taxa in the Dynamic Hierarchy ("It has 37 direct child taxa in the hierarchy.");
- its TraitBank facts from `EolTraitQuery.pageTraits().forPage(page)`, one line per predicate:
  label, then values; an inherited fact says it was inherited and from which taxon.

**Excluded predicates:** the bookkeeping ones (the record-count "number of …" predicates and the
"… ?" presence flags). The list is a constant of URIs beside the builder, so it is visible and
reviewable. *Claude's call.* Everything else goes in, including odd records such as Vespidae's
*Mozambique*; the writer reshapes, and the citation lets a reader check it.

A page with no TraitBank release loaded, or no facts, answers the lineage and child count alone, and
no citations; that is observed at INFO (expected on a fresh database), not WARN.

Placement of the port, its name and whether it sits on `EolHierarchyQuery`, `EolTraitQuery` or beside
them: builder's call, within the DAG (eol-core may read both).

### 2. `AuthorityContent` carries its citations (kernels/authority)

`AuthorityContent(reference, content)` gains `List<OnlineSource> citations` (empty, never null).
`EolHierarchyAuthority.fetchContent` fills it from the rank source. Construction sites: the
authority, `EolClientMock`, `InsectIdentificationReceiverTest` (grep the whole repo; record arity
changes ripple).

### 3. The receivers

- **Insects:** `describeIfNew` already passes `content.content()` to the writer; it now also hands
  `content.citations()` to its citation step, attributed to that rank. The citation note says what the
  citation is for (a fact the description uses), not "Identified via vision". Exact note text:
  builder's call.
- **Plants, arachnids:** replace `lineageSummary(lineage, rung)` with the rank source for the rung's
  page (`EolLineage.Step.pageId()`), and attribute its citations to the new rank in their existing
  `writeCitations`. A rung with no page id keeps today's lineage-only text. This path also writes the
  identified species (plants line 233, arachnids the same), so species descriptions get the same
  source and citations. *Claude's call:* one describe path for every rung, rather than a parent-only
  split.

**Which facts, which citations.** The source takes what `pageTraits().forPage` answers: at most
`EolPageTraits.FIRST_PER_GROUP` (5) entries per predicate, own before inherited; no paging through
every record. The writer cannot say which facts it used, so every fact put into the source is cited.
"Done when" below means exactly that. *Claude's call.*

### 4. One placeholder

One constant, in `kernels/identification` (where the writer lives), used by the writer, the insects
receiver and `InsectCatalogIdentificationTransaction`. A static `isPlaceholder(Description)` beside it
answers whether a description is the placeholder, so redescribe and the page ask the same question.
The live database holds both spellings (2026-12-16: 11 rows with the em dash, 1 with `--`), so the
transaction's `PLACEHOLDER` is reached in production, not only in tests as PL-13 assumed: it is what a
rank gets when `parentDescriptions` has no entry for it. `isPlaceholder` accepts both spellings; the
one constant keeps the `--` text. Why the transaction's path fires for 11 of 12 ranks: the builder
finds out and says so; if it is a live gap that the D6 path leaves open, it is fixed here.

### 5. Redescribe (insects)

- **Command:** a use-case command on `InsectCommand` (name: builder's call, no "Service" suffix) taking
  an `InsectRankName` (order, family or genus). It reads the rank, refuses (observed as state) when
  its description is not the placeholder, looks the rank up in the authority, fetches its content,
  writes the description with `RankDescriptionWriter`, attributes the citations, and updates the
  rank's `Info` record with the new `Description` through the existing `OrderCommand` /
  `FamilyCommand` / `GenusCommand`. The model call happens outside any transaction; the update is one
  transaction.
- **Failure:** if the lookup misses or the writer falls back, the rank keeps the placeholder and the
  admin sees that it could not be redescribed. Nothing half-written.
- **Shared code:** redescribe and `describeIfNew` share one "describe this rank from the authority"
  method in insects-core; only the existence check differs.
- **Route and button:** a POST under `/admin/` (so `SecurityConfiguration`'s ADMIN gate covers it, and
  the controller joins `AdminOnlyMetrics.ADMIN_CONTROLLERS`). The rank page shows a "Redescribe"
  button only to an admin (`naturalistAdmin` request attribute) and only when the description is the
  placeholder. After the POST, redirect back to the rank page with a one-line flash note.
- **Cost:** site cost, not a naturalist's allowance, as enrichment is today.

## Left to the builder

Port and type names; exact fact-line format; the citation note text; how the child-count is read (add a count query if `children(...)` paging cannot answer it in one
select); test shape, following insects as the reference domain.

## Done when

- Vespidae, redescribed from its page by an admin, shows four descriptions that mention only what its
  lineage and TraitBank facts say, with a citation per fact given to the writer.
- A new parent rank from an identification, in any of the three domains, gets the same grounded text
  and citations.
- The redescribe button is absent for a non-admin and for a rank with real text; the POST refuses both.
- `mvn verify` on the changed modules, the rewrite gate, and the observability review are clean.
