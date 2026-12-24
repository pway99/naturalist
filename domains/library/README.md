# Library

The domain that binds claims to sources. When the catalog asserts something about
a species, a compound, or a clade, the library is where that assertion is tied to
an external authority — and where the reference material that explains the
catalog's own vocabulary lives.

It is a service domain: it attaches citations to entities in *other* domains
without importing any of their apis, reaching them through a domain-agnostic
reference instead.

---

## Core concepts

**A citation is an external-authority reference.** `Citation` is a sealed
`NamedEntity` (its one permit today is `OnlineSource`) carrying an
`AuthorityReference` — a deep link into an external catalogue such as the
Encyclopedia of Life. The type itself lives in `kernels/authority`; the library
domain hosts its query, collection, and repository.

**A citation association is the binding, and it points anywhere.**
`CitationAssociation` is an `Entity<CitationAssociationId>` linking one citation
to one cataloged entity through an `EntityRef` — a `(domain, slug)` pointer from
`kernels/catalog` that can name an insect species, a compound, a plant, or
anything else. Because the subject is a generic reference, the library never
depends on the domain it cites. It is looked up by its FK axes (`citationName`,
`subject`), not by its own surrogate id.

**Inheritance is the consumer's job, not the library's.** The library exposes the
raw associations; a consuming domain owns any aggregation over them. The insects
domain, for example, walks the Linnaean hierarchy to collect citations inherited
from ancestor ranks — the library just answers "what is attached to this
subject."

**Reference entries explain the vocabulary itself.** `Concept` is a
`NamedEntity<ConceptName>` — a human-titled, four-level Durrell `Description` of
something the catalog needs to explain (what a clade is, how ranks relate to
taxonomy). These are a parallel sub-context: a citation never references a
concept.

**Reference sites say where a model's suggestion may point.** An identification's reply may
suggest a reference page, and the reply comes from a photo and words anyone may have written.
`ReferenceSite` is an `Entity<ReferenceSiteId>` holding one `ReferenceSiteHost`; the administrator
keeps the list at `/admin/reference-sites` (`LibraryCommand.referenceSites()`), and
`ReferenceSiteCollection.allows(WebAddress)` admits only an `https` page of a listed site or of a
subdomain. It gates the model's links alone, never a naturalist's correction or EOL's own pages, and
an empty list admits none.

**Clade navigation is a read-side projection over the tree of life.** `CladeView`
(a `ReadModel`) and `CladeStep` (a `ValueObject`), served by `TreeOfLifeQuery`
(`getByName`, `ancestry`, `tree`), are the port every console reads the tree through; each step
carries its `CladeRegion`, which the consoles route its page by. Library owns the port and its
read models, but not their implementation: `clades-core` implements it, overlaying the clades
domain's bookmarks and between-rungs clades on EOL's lineage (Pat's ruling, 2026-12-08: clades-core
already reads library's `CitationQuery`, so library-core cannot also read clades). Tests reach it
through `clades-test-context`.

---

## Module layout

Follows the standard domain split described in the
[top-level README](../../README.md#architecture-at-a-glance). The api depends only
on kernels — `framework`, `identifiers`, `field-notes`, `authority`, `catalog`,
`taxonomy`, `eol-api` — and on no other domain. Domain-specific notes:

- The module is organized as parallel, non-interacting sub-contexts (reference
  entries, citation, citation-association, clade-navigation) that share one
  package. The first three apply ADR-020's N=1 collapse; clade-navigation is a port
  only, implemented in `clades-core`.
- **`library-core`** — `CitationAssociationQueryImpl` and the other query and command
  implementations; nothing of the tree of life.
- **`library-repository-rdms`** — production persistence adapter (currently
  delegating to the in-memory mock; see the top-level README).

---

## Learn more

- [`docs/briefings/library-domain.md`](../../docs/briefings/library-domain.md) —
  a full type-by-type tour of the four sub-contexts, the JSON catalogs, and the
  cross-domain consumer pattern.
- [ADR-020 — Namespace interface pattern](../../docs/adr/ADR-020-namespace-interface-pattern.md) —
  the N=1 collapse and standalone-query shapes this domain uses.
