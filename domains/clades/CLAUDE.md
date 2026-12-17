# Clades Domain

Clades are a student's bookmarks on the tree of life. EOL's Dynamic Hierarchy owns the tree: every node, its parent
and its rank. A clade copies none of that. It exists because it has something to teach (its four-level
`Description`), and its placement says where it sits on EOL's tree. Design:
[`docs/plans/2026-12-08-clades-domain-design.md`](../../docs/plans/2026-12-08-clades-domain-design.md).

## Vocabulary

- **`Clade`** is the aggregate: a `CladeInfo` (the clade itself, one row) with its `CladeReference`s (the citations
  that recognise it, one row each). It is read through `CladeQuery` and written whole through `CladeCommand.save`.
- **Bookmark** (`CladeInfo.OnEol`): a clade on one EOL node (Anthophila on EOL page 95037). EOL supplies its
  position. `displayName` is ours and may differ from EOL's name for the node (Holometabola on EOL's Endopterygota).
- **Between rungs** (`CladeInfo.BetweenRungs`): a published group EOL's tree does not have (Fabids, Troidini). It is
  placed by its two boundaries: the EOL node above it (`upper`) and the EOL nodes it gathers below (`lower`). The
  lower set holds only what the catalogue has met so far and grows over time. A student sees it flagged as "not in
  EOL's tree", which is a learning opportunity, so its `Clade` must carry at least one reference.
- **Reference** (`CladeReference`): one library citation slug recognising one clade, under a UUIDv7
  `CladeReferenceId`. The EOL page ids are not references: they point at EOL's tree, not at objects this app stores,
  so they stay in `CladeInfo`'s placement.
- Every clade is accountable to a source: an EOL page id, or a reference.

## Rules

- **On `CladeInfo`**: a between-rungs lower set is non-empty and does not hold its upper node.
- **On `Clade`** (`Clade.invariants()`), since they span its two entities: every reference belongs to this clade
  (`referencesBelongToClade`), no citation twice (`distinctCitations`), and a between-rungs clade has a reference
  (`betweenRungsHasReference`).
- **On the command** (`CladeSaveTransaction`), since they span clades or domains: one bookmark per EOL node
  (`uniqueBookmark`); two between-rungs clades under one upper node gather disjoint lower sets, or one gathers all of
  the other's (`nestedOrDisjoint`), and never the very same set (`distinctPlacement`); every reference names a
  library citation (`referencesKnown`). Each save reads three times: the clades touching its nodes, the citations it
  names, and its stored references. A broken rule is a refusal, counted at WARN under its name and thrown as an
  `InvariantViolationException`. A stored neighbour or reference that fails its own invariants is counted at WARN and
  left out.
- **Only whole clades are written.** `CladeCommand` has `save(Clade)` and no entity-level writes, since writing a
  `CladeInfo` alone could leave a between-rungs clade without a reference. A save overwrites the info, deletes the
  references whose citation the clade no longer names, and inserts new ones; a kept citation keeps its stored id.
- `uniqueBookmark` is also held by the database: a partial unique index on `clade.eol_node` for bookmarks
  (`clade_bookmark_eol_node_uq`), so two concurrent saves cannot both pass the command's check. The rdbms adapter
  turns a violation into a `UniqueConstraintException` named `eolNode`; `CladeInfoTestEntitySource` holds the same
  rule in memory. The other three rules span rows or domains and are held by the command alone.
- A clade has no rank: EOL's node carries one, and a between-rungs clade has none of its own.

## Layout

```
clades-api/com/naturalist/clades/
  Clade (Aggregate), CladeInfo (with nested Placement,
  OnEol, BetweenRungs), CladeReference                  — the aggregate and its two entities
  CladeRepository (package-private: InfoRepository,
  ReferenceRepository), CladeQuery (InfoQuery,
  ReferenceQuery), CladeEntityCollections,
  CladeCollection, CladeCommand                         — ADR-020 namespaces
clades-core/
  CladeQueryImpl + CladeFactory, CladeInfoQueryImpl,
  CladeReferenceQueryImpl                                — reads; the factory adds references in one read
  CladeCommandImpl → CladeSaveTransaction                — writes (reads library's CitationQuery)
  library/TreeOfLifeQueryImpl + CladeForest              — library's tree port, over EOL's lineages (reads
                                                           library's CitationQuery for reference titles)
clades-test-context/
  CladesTestContext                                      — facade for other domains' tests
clades-repository-test/
  clades/clades.json, clades/clade-references.json      — the 32 curated clades and their 10 references
  CladeInfo/CladeReference TestEntitySource, RepositoryMock, RepositoryTest
clades-repository-rdbms/
  clade, clade_lower_boundary                           — CladeInfo (CladeInfoTransaction writes both);
                                                          one bookmark per EOL node by partial unique index
  clade_reference                                       — CladeReference, unique on (clade_id, citation_name)
```

EOL ids and citation slugs are plain columns with no FK. `CladeName` and `CladeReferenceId` live in
`domains/identifiers` (package `com.naturalist.clades`). `EolPageId` lives in `domains/identifiers` (package `com.naturalist.authority.eol`).

## The tree read (library's `TreeOfLifeQuery`)

library-api owns the port (`TreeOfLifeQuery`, `CladeView`, `CladeStep`, `CladeRegion`); clades-core implements it
(Pat's ruling C, 2026-12-08), since clades-core already reads library's `CitationQuery` and library-core depending on
clades would close a cycle. library-core has no clade dependency.

- `TreeOfLifeQueryImpl` and `CladeForest` sit in package `com.naturalist.library` inside clades-core: the dynamic test
  contexts find a port's implementation only in the package of the context that owns the port.
- The tree is a snapshot of structure: every clade info and one batched `lineages(...)` read of their EOL anchors. It is
  built in the constructor and built again, off to the side and swapped in with one reference write, on `CladesChanged`
  (published on a clade save) or `EolHierarchyChanged` (published by the admin "Refresh tree of life" action). Readers
  never wait. A build already running absorbs events that arrive concurrently (one more build at most). On the app's bus
  events are delivered one by one, so sequential events each rebuild on the bus thread. A failed build is noticed and
  the snapshot before it stays. A failed first build (the database unreachable at startup) leaves the empty tree and
  schedules one retry a minute later; a build that succeeds before then cancels it, and a retry that fails is noticed
  and not retried again (Pat, PL-31).
- Readers never block: each read takes the current snapshot once.
- An empty database gives a bare root with no children. `/clades` links the root only when it has a page
  (`outline` answers it), so the bare root is plain text (Pat, PL-29, 2026-12-10).
- References are not in the snapshot. `getByName` reads those of every step it shows in one batched read, and the
  library citations they name in one more (none when no step shows a reference), once per clade detail page, so they
  are never stale. A step carries each as its `Citation`, and the clade pages show its title linked to its source, as
  `/citations` does (Pat, PL-29, 2026-12-10). A reference naming a citation library lacks is counted at WARN
  (`citationKnown`) and left out. `outline` answers the same view with every step's references empty and
  reads nothing: trails and ancestor intros use it, so they select nothing. `outlineOf(EolLineage)` answers the same
  structure-only view for any EOL node, the lineage's last node its subject: eol-console's taxon pages use it, so
  they carry the clade pages' trail.
- A trail is EOL's lineage of the anchor (a bookmark's node, a between-rungs clade's `upper`), root first, with
  bookmarks overlaid (`BOOKMARK`, carrying EOL's name as `eolName`), between-rungs clades inserted where the lineage
  enters their lower set (`BETWEEN_RUNGS`, flagged "not in EOL's tree"), and every other node a plain `EOL_NODE`.
  The region is Arachnida (165), else Archaeplastida (42430800), else Metazoa (1), else root.
- A clade whose anchor has no lineage is counted at WARN (`anchorOnEol`) and stands alone in the root region.
- `CladeStep.eolPage()` answers null for a step on no node, and for a malformed node id, which it counts at WARN
  (`CladeStep.eolPage.node`): the page shows the step unlinked.
- Other domains' tests reach it through `clades-test-context` (test scope), never clades-core.

## Persistence

Clades are seeded by `apps/test-db-seeder` (`CladesSeeding`, after library) and are in the deployment schema
(`DeploymentDbInitializer`). The rdbms ITs run against the standing test database like every other domain's. A
database initialized before clades gets them from `deploy/migrations/2026-12-08-add-clades.sql`.

## Test data

`clades.json` is deployed data: each clade's text is copied verbatim from the kernel record it replaces, and each EOL
page id comes from EOL Dynamic Hierarchy 3.2. The between-rungs clades cite the four sources in library's
`citations.json` (`apg-iv-2016`, `finet-2021-drosophyla`, `silva-brandao-2005-troidini`,
`eggleton-2007-termitoidae`), through `clade-references.json`. `CladeSeedDataTest` holds the seed to the command's
rules.
