# Domains

Per-domain CLAUDE.md files under each domain directory cover domain-specific vocabulary
(chemistry, soil, plants, apiary, etc.). This file covers conventions shared across all
domains: identity model, record conventions, field annotations, test fixtures,
test contexts, repositories, and new-module scaffolding.

## Identity Model

Every domain class implements exactly one of nine `kernels/framework` markers; all
extend `Observable` and require `invariants()`. The two identity-bearing branches —
`NamedEntity<NAME>` (natural-key slug) and `Entity<ID>` (surrogate UUIDv7) — and their
`EntityName`/`EntityId` rules live in the root [`CLAUDE.md`](../CLAUDE.md#identity)
(ADR-022; note it supersedes the older ADR-021 adapter-key framing). Observations and
events are `Entity` records: immutable, equality by value. The other seven markers:

- **Aggregate** — consistency boundary, owns child entities and value objects.
  Declares explicit `with*` methods per field.
- **ReadModel** — read-side composition assembled from already-persisted parts.
  Immutable, identity optional, NOT a consistency boundary; `invariants()` assert
  the projection's structural well-formedness, not owned cross-entity consistency.
  Use instead of `Aggregate` when the type owns nothing and is never mutated as a
  unit (e.g. insects' `InsectTaxon` and its permits, soil's `SoilProfile`).
- **Criteria** — what a lookup is asked with: a key, filter, position or page. May hold a primary
  key; never stored, never asks for a change (e.g. `PageRequest`, `JournalCursor`).
- **Request** — asks for something to be done; it can be refused or fail (e.g. `InsectRanksToDescribe`).
  Sent with `DomainEvents.request`.
- **DomainEvent** — says that something happened; others can only react (e.g. `CladesChanged`). A message,
  never stored, sent with `DomainEvents.publish`. The stored `*Event` records (`IrrigationEvent`) are `Entity`.
- **ValueObject** — immutable, no identity, equality by value. Must satisfy all four
  ADR-013 constraints: no Entity/Aggregate members, does not uniquely identify an entity,
  cohesive ubiquitous-language concept, members have collective meaning (not a projection
  of an entity's fields).
- **BehavioralCollection\<T extends Observable\>** — abstract base class in
  `kernels/framework` for multi-result query return types. Extended by `final class` per
  domain (e.g. `CompoundCollection`). Not a record. See ADR-011.

## Field Annotations

- `@EntityIdentifier` — marks a *secondary* `EntityName` component as unique within its
  data source. The canonical `name()` component is automatically enforced — do not
  annotate it. Cross-domain FK `EntityName` references carry no annotation.
- `@UniqueValue` — marks plain value components (`String`, `int`, enums) that must be
  unique. Both annotations require explicit declaration in `uniqueConstraints()`.

## Java Record Conventions

Entity, Aggregate, and ValueObject are Java records. No Lombok. `BehavioralCollection` is
the single exception — `final class` to enable package-private construction (see ADR-011).

Reference implementations: `Compound` (NamedEntity), `InsectSpeciesInfo` (NamedEntity),
`CompoundInfo` (ValueObject), `CompoundCollection` (BehavioralCollection). Reading the
source is faster than a spec.

Rules:

- Accessor names match component names exactly: `name()`, `someField()` — never
  `getName()`
- Boolean components use plain names: `active`, `beneficial`. Predicate methods use `is*`
  prefix only when they are behavior methods, not component accessors
- Every mutable field on a `NamedEntity` needs an explicit `with*` method on the concrete
  record; `name()` is immutable
- Jackson 2.19.x natively deserializes records. No `@JsonCreator` on entity/aggregate/
  value object records. JSON field names must match component names exactly
- Named values (`EntityName`, `EntityId`, `NamedValue<T>` subtypes) declare one
  `public static of(String | BigDecimal | UUID)` and **no** `@JsonCreator`: the supertype's
  `@JsonDeserialize` reads JSON, map keys and request parameters through that factory
  (`NamedValues`). `NamedValueHasFactory` and `NoSubtypeJsonCreator` enforce both
- `@EntityIdentifier` placed before the type: `@EntityIdentifier FooName name`
- Optional-returning query methods must not share a name with any component: a component
  `String biologicalCatalyst` needs accessor `biologicalCatalystOptional()`, not
  `biologicalCatalyst()`
- Static factory methods (`of(...)`, `empty()`, `from(...)`) are the public instantiation
  API for all domain types. `new Foo(...)` at a call site outside the type's own class is
  a review flag. See ADR-012

## Test Identifiers

`domains/identifiers-test` contains one `Test<Domain>Identifiers` class per domain —
the single source of truth for `EntityName` constants used in repository contract tests.
Never inline these into test classes.

Structure rules:

- Class structure mirrors the domain object graph — ownership and composition reflected
  as nested static classes.
- **Child entities nest inside their parent species/entity class — never as a sibling
  top-level class.** An `InsectImage` owned by `PotatoLeafhopper` goes inside
  `PotatoLeafhopper.Images`, not a parallel `InsectImages` class at the same level as
  `InsectSpecies`. A flat sibling class implies peer status in the domain graph, which is wrong.
- **Promote flat constants to parent classes the moment a child collection is added.**
  If a parent is currently held as a top-level `EntityName` constant
  (e.g. `Plants.CaliforniaPipevine = PlantSpeciesName.of("aristolochia-californica")`) and a child
  entity collection (programs, images, life stages, …) is introduced, replace the
  constant with a static class carrying `name` plus the child inner classes —
  `Plants.CaliforniaPipevine { name; Programs { … } }`. Declaring the child collection
  as a sibling of the constant (`Plants.Programs` next to `Plants.CaliforniaPipevine`)
  flattens the ownership graph and forces every consumer to re-cross-reference plant
  ↔ program by hand. Update existing call sites to `Parent.name` in the same change.
- Every entity type must define **at least two** known `EntityName` constants, enabling both
  single-entity and set-based lookup tests. Partial-match tests for `getByEntityNameSet`
  must include at least two known values plus the `NotFound` value — a single known value
  does not distinguish partial-match behavior from single-entity lookup.
- Each parent scope defines a **single** `NotFound` inner class with one fictitious
  `EntityName` constant per entity type within that scope. Child scopes do not define their
  own `NotFound` — the parent's covers them all.
- Fictitious names must be obviously synthetic — `"unobtainium-oxide"`, `"Xx"` — so they
  can never accidentally collide with real catalog data added later.
- Element names in a compound's `Elements` inner class must reference the top-level
  `Elements` constants, not re-declare `ElementName.of(...)` inline.

Reference implementation: `TestInsectsIdentifiers`, `TestChemistryIdentifiers`.

## Test Entity Sources

Test data follows model/data separation: Java defines schema, JSON defines instances.

Use `/test-entity-source <EntityClassName> in <domain> module` to scaffold all three files.

`TestEntitySource<KEY, ENTITY extends Named<KEY>>` is the in-memory analog of an RDBMS
table. It keys on the entity's `key()` (an `EntityName` for `NamedEntity`, an `EntityId`
for `Entity`) and enforces:

- **Key uniqueness** — the canonical `key()` is automatically checked on every insert;
  no subclass declaration required
- **Secondary unique constraints** — declared per entity via `uniqueConstraints()`, which
  defaults to `List.of()`. Override only for fields annotated `@EntityIdentifier` (secondary
  unique `EntityName` fields) or `@UniqueValue` (plain value fields).
- **Intra-domain foreign keys** — declared per entity via `foreignKeyConstraints()`, which
  defaults to `List.of()`. Override with one `ForeignKeyConstraint.of(field, accessor,
  ForeignSourceClass.class)` per reference so a fixture whose parent is missing fails at
  load. Cross-*domain* references declare none (the DAG forbids in-memory resolution).

Every source declares a `(NaturalistDatabase)` constructor and is acquired through
`NaturalistDatabase#getNamed(...)`, which builds and caches the single shared instance —
`NaturalistDatabase` is the only object that constructs a source (see Repository
Architecture below).

Conventions for JSON catalog files:

- `"name": "<slug>"` — the `EntityName` natural key of a `NamedEntity`
  (e.g. `"calcium-sulfate-dihydrate"`); no `id` field (ADR-022)
- `"id": "<uuidv7>"` — the `EntityId` of an `Entity` record (observations, images, fact
  records); these carry an id and no slug `name`. A `name` component that is a `NamedValue`
  title rather than a key is an ordinary field (e.g. `zone-info.json`: `"id"` plus the title `"name"`)
- Remaining fields match the record component names exactly
- Enum values serialize by constant name (`"ROOT_MASS_FLOW"`, `"INORGANIC_SALT"`)
- `PeriodicElement` uses chemical symbols (`"Ca"`, `"Mg"`, `"K"`)
- JSON location: `<domain>-repository-test/src/main/resources/<domain>/<subpackage>/`
  (resource sub-directory mirrors the Java sub-package)

Reference implementation: `InsectSpeciesTestEntitySource` + `insects/species/insect-species.json` in the insects module.

## Test Contexts

### Dynamic test contexts (every domain whose core has code)

A `<domain>-core` test no longer builds its graph by hand. It registers
`@RegisterExtension NaturalistTestExtension`, declares what it uses as `@Wired` fields and its
substitutions as `@Fake` fields, and the extension fills them before each test:

```java
@Fake Resilience resilience = Resilience.noOp();
@Wired InsectQuery insectQuery;
```

`nte.get(X.class)` and `nte.context(...).fake(...)` are for fakes that vary per test method.
Design: [`docs/plans/2026-11-07-dynamic-test-context-design.md`](../docs/plans/2026-11-07-dynamic-test-context-design.md).

- **One context per package**, in `<domain>-core/src/test`, named `*TestContextInternal`, registered in
  `META-INF/services/com.naturalist.test.context.TestContext` and shipped in the core's test-jar.
  It holds that package's knowledge of how its classes are built.
- **`*TestContextInternal` holds a package's knowledge and is the registered context. `*TestContext`
  (`<domain>-test-context`) is the public facade, and the only module other domains depend on.** The facade
  keeps its public API and serves Spring adapter tests.
- **A core module depends only on other domains' apis in main code. Its tests reach another domain only
  through that domain's `-test-context`.** Insects reaches library through `library-test-context`, never
  `library-core`.
- **Outside-world ports have one provider per graph.** A type whose package has no context of its own
  (`Resilience`, `ImageStore`, ...) comes from the test's own context when it provides one,
  otherwise from the only registered context that does, so every domain's classes share one instance. Two
  providers and no choice by the test's own context fail loudly: provide the port there to choose.
- **No test fakes the language model.** `VisionService` and `TextGenerationService` have contexts of their own
  (`language-model-test-context`), so the graph hands every test the one shared mock and refuses a fake of either.
  It answers from the request (text) or from a JSON catalogue keyed by EOL page (vision); set a reply only for a
  special case, and assert `requests()` is empty where no call is expected
  ([`language-model`](../external-services/language-model/README.md)).
- **No test writes its own `ImageStore`.** A test that watches or breaks the store declares
  `@Fake(ImageStore.class) ImageStoreMock store = new ImageStoreMock();` (`kernels/image-store-mock`). It is a real
  `FilesystemImageStore` in a directory of its own, so uploads are stripped, scaled and refused as in production. Read
  `stored()`, `deleted()`, `files()` and `calls()`; set `failStores`, `failNextStore`, `failDeletes`, `afterStore`
  or `beforeDelete` for a special case. It has no test context: the port stays the test's own choice, as insects' context
  already provides a store and a second provider would be refused.
- **No test writes its own `EmailSender` or `ChallengeVerifier`.** Use `EmailSenderMock` and `ChallengeVerifierMock`
  (`kernels/framework-test`). Read `messages()` and `submissions()`; `failNext()` fails one send and `answer(...)` sets
  another verdict. Call `reset()` before each test when a shared Spring context keeps the mock between tests.
- **The graph is a DAG, and `TestGraph` enforces it.** Each type is built once and shared, so a dependency
  that two paths reach (a diamond) is one instance. A cycle is refused: requesting a type that is already being
  resolved fails with `cycle: A > B > A`, and building a class that is already under construction fails with
  `cycle building`, each a `TestGraphException` naming the chain. The graph builds only through constructors and
  static factories, so a back-edge between domain services fails the first core test that reaches it, before the
  composition root or a console test meets it. Fix the dependency rather than routing around the check.
- Every object the graph hands out is traced for the N+1 gate (see
  `kernels/framework-test/.../nofanout/CLAUDE.md`).
- Every domain whose `<domain>-core` has code is converted: insects, library, plants, usage, chemistry, soil,
  garden, accounts, naturalists and photos (the other cores, apiary to zone, are still empty shells). Accounts has contexts but no `-test-context` facade, since no
  test outside its core builds its objects; naturalists' facade (`naturalists-test-context`) serves zone-console's tests. What is left is surveyed in
  [`docs/notes/2026-11-07-hand-built-test-graphs.md`](../docs/notes/2026-11-07-hand-built-test-graphs.md).

### Hand-wired contexts (legacy; no domain uses them now)

Before the dynamic contexts, each domain had a `<Domain>sTestContext` class in `<domain>-test-context/src/main/java/`
that simulates DI by constructing the full object graph — mock repositories, `*QueryImpl`
adapters, `*CommandImpl` adapters, and `Transaction` subclasses — then exposing the
assembled result through public methods (`insectQuery()`, `insectCommand()`,
`catalogIdentificationTransaction()`, etc.).

The pattern works because the test-context class lives in the **same package** as the
`*-core` implementations (split-package across Maven modules). Package-private `*Impl`
constructors are visible to it. Consumers — controller bootstraps, integration tests —
see only the public contract and never wire dependencies directly.

### TestContextInternal — breaking the Maven cycle (legacy, hand-wired)

This is the **legacy hand-wired pattern**. No domain follows it any more: insects, library, plants, usage,
chemistry, soil, garden, accounts and naturalists all register their `*TestContextInternal` classes as
dynamic contexts, described in
"Dynamic test contexts" above, which are not a reference for this section. It is kept for the history only.

`<domain>-test-context` depends on `<domain>-core` (compile scope) to access the
package-private implementations. This means `<domain>-core` **cannot** depend on
`<domain>-test-context` (even at test scope) — Maven rejects the direct cycle.

When a `<domain>-core` test of an unconverted domain needs a wired object graph, it uses a
**`<Domain>TestContextInternal`** class in `<domain>-core/src/test/java/`. This
class follows the same pattern — same package, same split-package access to
package-private impls — but lives in core's own test classpath
instead of a separate module.

Rules:

- **Naming:** `<Domain>TestContextInternal` — the `Internal` suffix distinguishes it
  from the module-level `<Domain>TestContext`.
- **Scope:** visible only to tests in `<domain>-core`.
- **Another domain's services are never stubbed** in the internal context: take them from that domain's
  `-test-context` (rule 1 of the dynamic design: only outside-world ports get a stand-in).
- **Not a replacement.** `<Domain>TestContext` in `<domain>-test-context/` remains
  the canonical wiring used by console controllers and integration tests in other
  modules. The internal variant exists only to serve `<domain>-core`'s own tests.
- **Both go away** when the domain converts to dynamic test contexts.

## Repository Architecture

See [ADR-001](../docs/adr/ADR-001-repository-architecture.md) and
[ADR-002](../docs/adr/ADR-002-repository-behavioral-contract.md). For the RDBMS adapter layer
— how natural-key (`NamedEntity` slug) and sequence-based (`BIGINT IDENTITY`) keys map to
PK/FK/columns, how cross-references resolve (names in the DBO, ids in the DB), and the
surrogate-UUID case — see [`docs/rdbms-key-management.md`](../docs/rdbms-key-management.md).

Quick-reference constraints:

- Repository interfaces are **package-private** in `<domain>-api`
- A repository has exactly four responsibilities: entity cache, referential integrity,
  unique constraints, transactional consistency — no logic
- `NaturalistDatabase` is the only object permitted to instantiate `TestEntitySource` instances;
  acquire a source via `NaturalistDatabase#getNamed(...)`
- Cross-domain references use `EntityName` slug; `Entity` records are referenced
  cross-domain by their typed `EntityId`, never a raw `UUID`, as `ZoneId` is (ADR-022 and its 2026-12-14 amendment, superseding the ADR-021 `PersistenceId` framing)
- Cross-domain joins are prohibited; cross-domain FK enforcement is deferred to the RDBMS layer
- Each repository manages its own secondary indexes. No cross-repository queries within a
  sub-context. No cross-sub-context repository access.
- **A read checks its arguments and hands on what it read, unobserved and never thrown on.** A
  repository read is a producer (ADR-017): an invalid entity read from storage is handed to the
  consumer, which observes it and decides whether the invalid aspects matter to it (rule 26 of
  `docs/observability-standards.md`). Each domain-specific read checks its arguments with
  `observer().arguments("getByX", ...).throwWhenInvalid()` and returns the result. Reference:
  `InsectLifeStageEntityRepositoryRdbms.getByParentName`. Decided 2026-11-27.
- **Fan-out must batch — never per-element in a loop.** Calling a repository or query once
  per element of a prior result (`for` / `stream().map` / `computeIfAbsent` / recursive
  descent) is an N+1 that scales with catalog size and degrades production; it passes on
  seed data and fails in prod. Add a batched sibling — `getByXNames(Set<NAME>)` /
  `forXNames(Set<NAME>)` — and resolve the whole set in one call, or use the inherited
  `EntityQuery.findByNameSet(Set<NAME>)` for by-name lookups. Validate the set argument with
  `observableCollection(...)` for `RankName` sets and `entityNameCollection(...)` for concrete
  `EntityName` sets (`entityIdCollection(...)` for ids, `namedValueCollection(...)` for named values). Reference: `InsectImageQueryImpl.forRankHierarchy` (subtree resolved in a
  handful of batched calls, not a per-node walk) and the `getByRankNames`/`getByParentNames`
  repository methods. **This is enforced at test time** by the N+1 no-fan-out gate
  (`com.naturalist.test.query.nofanout`): a `RepeatedSelectException` in a test means one
  call from the test read the same select twice: an N+1 in the query or command it exercised. **Fix the fan-out to batch — never disable the gate, drop the
  test's `@RegisterExtension NaturalistTestExtension`, or blanket-`@SuppressRepeatedSelect` to
  make it pass** (root `CLAUDE.md` non-negotiable). See that package's `CLAUDE.md`.

### Repository Behavioral Contract

Every `NamedEntityRepository` has a behavioral contract defined as a `@Test default`
interface in `<domain>-repository-test/src/main/java/`. Domain-specific contract
interfaces extend `EntityRepositoryTest<NAME, ENTITY>` from
`kernels/framework-test`. The concrete interface supplies only identity constants and
entity construction hooks — no test logic.

Each select method requires three test cases per ADR-002: argument validation (null
rejection via `InvariantViolationException`), empty result (not-found), and expected
result. Write methods (`insert`, `update`) follow the same three-case pattern with
constraint violations and entity-not-found replacing empty result.

Insert and update expected-result tests observe the persisted entity via the Observer
framework (ADR-017), walking its full constraint graph to catch adapter serialization drift.

Concrete test interface hooks:

| Hook                       | Purpose                                                                                           |
|----------------------------|---------------------------------------------------------------------------------------------------|
| `repository()`             | The repository under test                                                                         |
| `source()`                 | The `TestEntitySource` backing the test data                                                      |
| `notFoundName()`           | A fictitious `NAME` guaranteed absent from the catalog                                            |
| `knownEntityNames()`       | At least two known `NAME` constants from the test data                                            |
| `newEntity()`              | A valid entity with a unique name, using `RandomValue` where field constraints permit             |
| `ghostEntity()`            | An entity with a name absent from the catalog, using `RandomValue` where field constraints permit |
| `modifiedEntity(original)` | The original with every mutable field changed via `RandomValue`                                   |

`assertEntityEquals` defaults to recursive comparison — override for entities with custom
equality semantics. `NamedEntity` records carry no surrogate id to ignore (ADR-022);
`Entity` records carry an `id` component that is part of their identity and included
in the comparison.

**Update expected-result convention:** modify **every mutable field** to a value distinct
from the original using `RandomValue` helpers where field constraints permit. `EntityName`
is immutable — carried forward from the original and asserted unchanged. If the entity
carries a foreign key `EntityName` referencing another entity, the referenced entity must
exist in the test data. Equality is verified via recursive structural comparison; the
Observer walks the full constraint graph.

Use `/entity-repository <EntityClassName>` to scaffold the full repository stack.

## API Surface: Namespace Patterns

The driving concern behind these patterns is cognitive complexity. A naturalist
navigates many domains; reducing noise in the object graph — both in the IDE tree
and at the fluent, discoverable api surface — is what keeps the ecological nature
of a given domain legible. Structural organization exists to serve that end. The
specific shapes below (class for repositories, interface for queries, nested
value-object graphs) are the mechanical consequences of honest visibility rules
applied to that goal.

See [ADR-020](../docs/adr/ADR-020-namespace-interface-pattern.md) for the full
rationale.

Coordinated namespace types organize a domain api around discoverability and
visibility:

| Outer                           | Java type   | Visibility      | Nested types                                            |
|---------------------------------|-------------|-----------------|---------------------------------------------------------|
| `<DomainNoun>Repository`        | `class`     | package-private | `<EntitySubject>Repository` (`protected interface`)     |
| `<DomainNoun>Query`             | `interface` | public          | `<EntitySubject>Query`, `<EntitySubject>AggregateQuery` |
| `<DomainNoun>EntityCollections` | `interface` | public          | `<EntitySubject>Collection` (`final class`)             |
| `<DomainNoun>Views`             | `interface` | public          | presentation read models (records implementing `ReadModel`) |
| `<DomainNoun>ViewQuery`         | `interface` | public          | none — flat methods returning `<DomainNoun>Views` models |

`EntitySubject` drops the domain prefix — `InsectImage` → `Image`, `InsectFeature`
→ `Feature`. The outer namespace carries the prefix.

This bare-`EntitySubject` rule is for **nested** namespace types (and the N=1-collapsed
ports that stand in for one). **Standalone concrete classes invert it**: query/command
impls, repository mocks, test-entity-sources, contract tests, and their concrete unit
tests carry `<DomainNoun><EntitySubject>` — `InsectSpeciesQueryImpl`,
`PlantImageTestEntitySource`, `InsectSpeciesRepositoryMockTest` — because a loose class
is navigated by its simple name alone and a bare name collides across domains. Ports and
outer namespace types stay bare (or already-prefixed, like `InsectQuery`). See ADR-020 §5.

Why repositories use a `class` and queries use an `interface`: nested types inside
an `interface` are implicitly `public static` — visibility cannot be restricted. A
`class` keeps repository contracts hidden (`protected` = package-private + subclass
access) at both source and bytecode level. Queries and collections *want* their
nested types public; they are the consumer surface.

**Views namespace.** A read model that exists for a viewer or a list layout — viewer state, page wrappers, list cards — nests in `<DomainNoun>Views`, and only `<DomainNoun>ViewQuery` returns one, so the domain's file tree and its `<DomainNoun>Query` show only the domain's nature. The view-query impl depends only on `<DomainNoun>Query`: views are derived from the biology, and no biology type refers to a view. Types that are components of the composed biological read model (`InsectTaxon` and its permits, `InsectCitations`) are biology, not views, and carry no `View` suffix. Plants adopts this when ported.

**Info pattern.** When a composed biology read model and its persisted root would want the same name, the persisted
`NamedEntity` takes the `Info` suffix and the composed `ReadModel` takes the bare name, so the bare name is the fuller
thing a biologist means: `SoilProfileInfo` / `SoilProfile`, `InsectSpeciesInfo` / `InsectSpecies` (the species with its
photographs). The `<DomainNoun><EntitySubject>` stack (query/command impls, mocks, test-entity-sources, DBOs) keeps
the rank subject (`InsectSpeciesQueryImpl` persists `InsectSpeciesInfo`). It renames only where, as in soil, both
types own a stack of their own. A sealed family whose permits are top-level records spells `permits` explicitly.
`CompoundInfo` in chemistry predates this and means a field group inside `Compound`, so do not copy it.
Plants adopts this when ported.

**N=1 collapse rule.** When a package contains exactly one entity, skip the
namespace: declare a top-level package-private `<Entity>Repository` interface and
a top-level public `<Entity>Query` interface. The namespace adds no value when
there is nothing to group.

**Aggregate value-object nesting.** A `ValueObject` exclusively reachable through
a single `Entity` or `Aggregate` nests inside that entity's file as a `static
record`. Promote it back to top-level the moment any of these becomes true: it
acquires a standalone lifecycle, it is referenced cross-domain by name, or it
appears in more than one entity's component graph.

### Query Implementation

See [ADR-010](../docs/adr/ADR-010-query-design-contract.md) for the full contract.
Short version:

- **Thin — observe, dispatch, delegate.** A query adapter validates arguments via
  `observer().arguments(...)`, then forwards to the repository (or to an aggregate
  factory). No logic, no multi-step composition.
- **Aggregate queries delegate to a package-private factory** in `<domain>-core`.
  The query never assembles an aggregate inline. The factory is a single
  package-private concrete class — no interface, no `Impl` suffix, and no
  declaration in `<domain>-api` under any circumstance. A factory type surfacing
  in the api module is a review blocker: it leaks assembly concerns to consumers
  and makes the implementation detail Spring-injectable across module boundaries.
- **Return types are `Optional<Entity>`, `Optional<Aggregate>`, `Optional<ReadModel>`,
  or a `BehavioralCollection` subclass.** Raw `List<T>` at the port boundary is a
  review flag.

**Reference implementation:** `domains/insects/insects-api/` — `InsectRepository`
(namespace class), `InsectQuery` (namespace interface), `InsectEntityCollections`
(collection namespace), `InsectSpeciesInfo` (nested value-object graph). Adapters
live in `insects-core/`: `InsectQueryImpl`, `SpeciesQueryImpl`, `ImageQueryImpl`,
and the read-model factory `InsectFactory` (concrete, no interface — the
template for factory placement).

## Test Fixtures Use Real Data

Test fixtures use actual measurements. `TestEntitySource` seeds repositories with real
FGL data, real sensor readings, real amendment history. A failing test indicates a domain
model error or a real-world change.

## Organism Domains: Rank, Identification, Clade

Domains that catalogue organisms — insects, plants, arachnids, fungi, molluscs,
vertebrates, worms, microbes — share a design the insects domain worked out and the
others should inherit rather than re-derive. Load
[`docs/plans/organism-domain-blueprint.md`](../docs/plans/organism-domain-blueprint.md)
before starting rank, identification, or clade work in any of them.

The three load-bearing ideas, so you know whether the blueprint applies:

- **Every rank a domain catalogues is its own `NamedEntity`** with a typed upward FK to
  its parent, and a sealed `<Domain>RankName` over those names so photos, observations
  and roles can attach at whichever rank was resolved.
- **An organism is catalogued at the most specific rank the evidence supports, and that
  record is permanent** — not a placeholder for a later species identification. The
  confidence bound is expressed in the identifier's elicitation contract, not applied
  afterwards.
- **Dimensions that are not ranks are separate axes**, carried as their own component
  over the same records — never as extra permits on `<Domain>RankName`. Clade is one
  (`@Nullable Clade placedIn`); plants' `Cultivar` is another.

**The ladder is per-domain, and the ladder is Linnaean.** `LinealRank` is shared, but
which rungs get entities is a domain decision — four for plants, five for insects. Copy
the mechanism, never insects' rank list.

**Before adding a permit to a rank name, check it is a rank.** If it has no `LinealRank`
value, or admitting it forces `rank()` to become nullable, it is an axis and belongs in
its own component. The blueprint's section D carries the test and two worked examples.

Reference implementation: `domains/insects/`.

## Creating a New Module

When creating a new domain or kernel module:

1. **Directory structure and pom.xml:**
    - `kernels/<module>/pom.xml` (parent `<artifactId>kernels</artifactId>`) or
      `domains/<domain>/<domain>-<type>/pom.xml` (parent `<artifactId><domain></artifactId>`)
    - Create `src/main/java/com/naturalist/<module>/`
    - Specify dependencies (framework, identifiers, etc. for kernels; framework, identifiers
      for apis; nothing for cores/tests)

2. **Add to parent module pom.xml:**
    - Kernel: add `<module><name></module>` to `kernels/pom.xml` in `<modules>`, alphabetical
    - Domain: add `<module><type></module>` to `domains/<domain>/pom.xml` in `<modules>`

3. **CRITICAL — add dependency-management entry to root pom.xml:**
    - Add a `<dependency>` entry to root `<dependencyManagement>`
    - Kernels: KERNELS section (first in file), alphabetical
    - Domains: appropriate DOMAIN section, alphabetical within that section
    - **Version must always be `${project.version}`**
    - Required — all other modules depend on this entry for consistent versioning.
      Forgetting this step causes build failures when other modules reference the new module.

4. **Update pom.xml files that depend on the new module:**
    - Add as a dependency in `<dependencies>` (no version tag — inherited from
      dependencyManagement), alphabetical within the section

## Pull Request Size Discipline

One concern per PR. When multiple skills scaffold infrastructure for the same entity, they
produce separate PRs merged in dependency order: (1) entity + identifiers,
(2) TestEntitySource + JSON catalog, (3) repository + mock + behavioral contract. Target
≤ 400 lines of meaningful diff. The goal is reviewable PRs where a reviewer can hold the
entire change in working memory and catch domain model errors — not small PRs for their
own sake. See ADR-019.
