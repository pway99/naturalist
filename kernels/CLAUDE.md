# Shared Kernels

The kernels are the foundation every other module builds on. Changes here ripple across
the entire codebase — treat them as stable contracts, not convenient places to add things.

## Core Kernels

### framework

DDD building blocks. `NamedEntity`, `Entity`, `Aggregate`, `ReadModel`, `Criteria`, `Request`, `DomainEvent`,
`ValueObject`, `BehavioralCollection`, `Observable`, `Constraints`, `EntityName`, `EntityId`, `Observer`.
No domain knowledge — pure structural vocabulary. Everything else depends on this.

Two entity branches sharing a `Named<KEY>` supertype (ADR-022). The shared port
method is `key()`; each branch declares its own semantic accessor and defaults
`key()` to it:

- `NamedEntity<NAME extends EntityName>` — natural-key slug identity. Declares
  `name()`; `key()` delegates to `name()`.
- `Entity<ID extends EntityId>` — surrogate UUIDv7 identity, generated at record
  construction. Declares `id()`; `key()` delegates to `id()`. `EntityId` validates
  `UUID.version() == 7` and qualifies equality by concrete class.

The framework also ships the **`Resilience` facade** (`com.naturalist.resilience`):
`Retry`, `Timeout`, `CircuitBreaker`, `Bulkhead`, plus `@Resilient` and
`@ResilienceExempt` annotations and a sealed `ResilienceConfig` record. Domain
`*-core` code references the facade only — never Resilience4j directly. The
production implementation lives in `adapters/resilience-resilience4j/`. Default
`Resilience.noOp()` is used in unit tests and unwired composition roots. See
ADR-026 and `docs/resilience-policy.md` for the cross-boundary policy and the
M9 build-time compliance gate.

The `@DomainService` marker (`com.naturalist.infrastructure.DomainService`)
also lives here — a runtime-retention `TYPE` marker with no third-party
meta-annotations. The `adapters/spring-runtime/` module discovers annotated
classes and registers them as Spring beans without domain code importing
Spring (ADR-025).

The framework also hosts the cross-boundary **ports** whose vendor adapters live
under `adapters/`, each with a zero-dependency default beside it so dev and CI run
with nothing external: `com.naturalist.notification.EmailSender`
(`LoggingEmailSender`), `com.naturalist.secrets.SecretProvider`
(`EnvironmentSecretProvider`, `FileSecretProvider`; ADR-028), and
`com.naturalist.challenge.ChallengeVerifier` (`LogOnlyChallengeVerifier`; ADR-027 D6:
a `ChallengeSubmission` in, a `ChallengeVerdict` of `PASSED | FAILED | UNAVAILABLE`
out; the fail-open/closed decision belongs to the caller, never the port). Every
default is an explicit composition-root opt-in, never a silent fallback.

The framework also ships **`DomainEvents`** (`com.naturalist.events`): an in-process port for
events and requests. `publish` hands over a `DomainEvent` (this happened) and `request` a `Request` (please do this);
every handler registered for the type, with `subscribe` or `onRequest`, receives it. A message that
breaks its own rules is refused where it is sent; a handler that throws is
counted (`noticeError`, tagged with the event's type as `event`) and never stops the handlers after it. `InMemoryDomainEvents` delivers each subscribed
event type on its own daemon thread, `domain-events-<SimpleName>`, in publish order, so a slow handler of one type
never delays another's; `DomainEvents.immediate()` delivers synchronously on the publishing thread,
for test graphs. Delivery stays inside one JVM: a second application instance would not hear the event and needs
another transport behind the same port.

### framework-test

Test infrastructure. `TestEntitySource`, `TestEntitySourceTest`,
`EntityRepositoryTest`, `UniqueConstraint`, `ForeignKeyConstraint`, and the
`NaturalistDatabase` source registry with its JUnit lifecycle wrapper
`NaturalistTestExtension`. Used by all `<domain>-repository-test` modules. Never a
compile-scope dependency.

`NaturalistDatabase` is the in-memory analog of the single production database
(ADR-001): it owns every `TestEntitySource` and is the only object that constructs
them. Acquire a source through `NaturalistDatabase#getNamed(SourceClass.class)`, which
lazily builds and caches one instance per class so the whole test (or unwired
composition root) shares one catalog. Each source subclass declares a
`(NaturalistDatabase)` constructor — the signature `getNamed` reflects on — and enforces
primary-key uniqueness, secondary `UniqueConstraint`s, and intra-domain
`ForeignKeyConstraint`s. `NaturalistTestExtension extends NaturalistDatabase implements
BeforeEachCallback`: registered as a static `@RegisterExtension` field, it resets the
registry before each test; main-wired code uses `NaturalistDatabase.create()` and carries
no JUnit coupling.

An N+1 select gate lives alongside in `com.naturalist.test.query.nofanout` (`SelectTrace`). It
is **wired and ARMED** in `NaturalistTestExtension`: each `TestEntitySource` read walks the stack
to the `@Test` method and counts per (source, repository method), and `afterEach` throws
`RepeatedSelectException` when one call from the test read a select twice. It sees Queries and
Commands alike; `<domain>-core` is what it watches, and rdbms adapters are not traced. Test contexts
hand out traced objects, so a test may loop over their commands and queries.

The `com.naturalist.test.context` package builds those contexts: `TestContext`, `Provisions`,
`TestGraph`, `PackageScan`, and the `@Wired` / `@Fake` field annotations that
`NaturalistTestExtension` fills before each test (`get` and `context` serve per-method fakes). Ports are
handed out as `SelectTrace` JDK proxies, non-final classes the graph builds through a constructor as ByteBuddy
`SelectTrace.Traced` subclasses.
An outside-world port, a type whose package has no context, has one provider per graph: the test's own
context, else the only context that provides it. ByteBuddy is excluded from `management-console`'s compile-scope
`framework-test`, which ships for `TestEntitySource`: the app never builds a graph. Its tests do, through
test-scoped domain `-test-context` facades, with ByteBuddy declared again at test scope; `PackagedJarIT`
keeps it out of the jar.
Contexts are discovered through `META-INF/services/com.naturalist.test.context.TestContext`. A fake stays in
the graph's memory, and only an outside-world port takes one: faking a type whose package has a test context
(a domain service) throws. See `domains/CLAUDE.md` "Test Contexts". Allow a genuinely
un-batchable repeat with `@SuppressRepeatedSelect(reason=…)` on the production method doing it.
A static backstop `NoSelectInIteration` (composite `com.naturalist.EnforceQueryHygiene`)
lives in `tooling/naturalist-rewrite`, flagging loop/stream fan-out of repository/query
selects in main source; it is **ARMED** (2026-08-23) — folded into the `EnforceArchitecture`
composite that the completeness gate runs, after all of the reckoning's findings were batched.

### field-notes  (`com.naturalist.fieldnotes`)

The Durrell principle in code. `Description` carries the same truth at four levels of
understanding — preschool, elementary, secondary, university — for any entity the system
can describe. Chemistry compounds, climate thresholds, plants, organisms: all of them.

**Every domain api depends on this.** If you are building a new named entity and it does
not have a `Description`, that is a deliberate omission worth questioning.

`CommonName.english(commonNames)` is the one rule for which common name labels an entry; without one, use the scientific
name.

```java
import com.naturalist.fieldnotes.Description;
```

### taxonomy  (`com.naturalist.taxonomy`)

Linnaean classification. `TaxonomicClassification` holds order, family, genus, and species
with `binomialName()` and `isSpeciesLevel()` convenience methods. Nullable genus and species
accommodate family-level field identifications where species cannot be confirmed.

`RankCriteria` is what a mapper is asked with to find the rows that belong to a rank: the two columns that store a
`RankName`. Build it with `RankCriteria.of(rankName)`; do not write another rank-and-name pair.

**Organism domain apis only** — insects, arachnids, worms, microbes, molluscs, vertebrates,
plants. Chemistry, climate, soil, zone, and sensors have no use for Linnaean taxonomy.

```java
import com.naturalist.taxonomy.TaxonomicClassification;
```

### catalog  (`com.naturalist.catalog`)

Cross-domain reference resolution. `Catalog`, `CatalogContribution`,
`CatalogAssembly`, `EntityRef`, `EntityReferences`, and the open `DomainId`
interface (ADR-023). Each domain ships its own `DomainId` subtype from its
`*-api` module; the kernel knows the name of no domain. `CatalogAssembly`
validates slug uniqueness across registered contributions and providers at
startup and fails fast on collision. The catalog kernel was renamed from
`atlas` in the runtime architecture refactor; the historical name appears
only in narrative records.

`OrganismRefCriteria` is what a mapper is asked with to find the rows that point at an organism: the three
columns that store its `EntityRef`. Build it with `OrganismRefCriteria.of(ref, rank)`. Other references, such as a
compound's, have no rank and cannot be looked up with it.

`OrganismPages` answers which catalogued organism (`CataloguedOrganism`, of any rank, with its `OrganismGroup`) stands on
an EOL page, in a fixed number of reads. Each organism core that catalogues by EOL page implements it
(`InsectsOrganismPages`, and the same in plants, arachnids and vertebrates); the caller holds the time limit and the
breaker the calls run in, which may be around several at once (`ClueQueryImpl` holds one of each around a whole lookup).

`RelationshipGraph.linksTouching(refs)` answers the links `touching(refs)` keeps and nothing about their ends
(`EntityLinks`), for a caller that only asks whether two entries are linked. It says whether every domain answered: a
caller that decides from a missing link checks `complete` first.

`AppLinks` is the one rule for where the naturalist app sends a reader for an entry: the app's own page (`AppRefLinker`),
else the console's (`EntityRefLinker`), else null. It is a plain class: whoever needs it builds it from the linker beans.

### catalog-inmem  (`com.naturalist.catalog.inmem`)

For tests only: its index is built once, at construction, so in a running app it never finds an entity
catalogued later. Every consumer declares it test-scoped; the app's catalog is `catalog-rdbms`.

Reference adapter for `Catalog` that fans out across registered
`EntityReferences` providers in-process. Light dependencies (only the
framework's existing third-party set) — that is why it lives in `kernels/`
rather than in `adapters/`. Production catalog backends with heavy
infrastructure dependencies (Solr) belong under `adapters/` per ADR-024.

Inverse-direction fan-out (`domainsReferencing`/`findReferencesTo`) is
storage-independent and lives in `ReferenceRouting` (kernel `catalog`), which
wraps each provider invocation with `resilience.circuitBreaker(...)` over
`resilience.timeout(...)` under the `catalog.fanout` name, so a wedged or
failing provider degrades only that domain's slice of the response
(ADR-026). Both `InMemoryCatalog` and `RdbmsCatalog` delegate to the same
`ReferenceRouting` instance and each keeps `@Resilient(name =
"catalog.fanout")` on its own `findReferencesTo` override.

### observation `ImageStore` / image-store-filesystem  (`com.naturalist.observation`, `com.naturalist.observation.filesystem`)

`observation` also owns the `ImageStore` port (`store(space, ImageUpload)` /
`read(space, FileName, ImageVariant)`, with `read(space, FileName)` the `PHOTO` default /
`requireStorable(ImageUpload)` / `delete`), the `ImageVariant` enum (`PHOTO`, `TILE`), the `ImageUpload` value (sniffs JPEG/PNG/WebP by magic
bytes, capped at `MAX_BYTES`) and the `StoredImage` read result. `store` mints the
file name itself (UUIDv7 + sniffed extension) and never trusts a client name.
`kernels/image-store-filesystem` is the reference implementation, `FilesystemImageStore`,
over a directory root, and it serves only what the root holds: photos are data, never classpath
resources. The seed photos ship as `<space>/images/<name>` resources of the `*-repository-test`
modules (which the packaged jar does not contain) and reach the root the way any file does, copied
by the seeder (`db-init` in a deployment) into the photo store's `photos` space under the file name their
`photos.json` row records: an organism catalogue image (`OrganismImage.photo`) names a `PhotoId`, served at
`/photos/{id}` by photos-console. It has no vendor dependency, so it lives in `kernels/` like `catalog-inmem`;
a `read` or `delete` runs under `resilience.timeout("image.store")`, and a `read` also under the
`image.store` bulkhead. **A read never loads a photo into the heap:** it stats the file, sniffs the
first 12 bytes, and returns a `StoredImage` whose `content()` the console streams to the client
(`InputStreamResource`, with `Content-Length`). Photos can be 20 MB, and buffering them whole
took the app down at 100 concurrent reads (PL-16). `StoredImage.readAllBytes()` is for tests and
one-image checks, never for serving. A full bulkhead throws `BulkheadFullException`; the image
endpoints answer it with an uncached 503 and `Retry-After: 1`.

**Photo sizes.** A stored photo's longest edge is at most 1024 px and its tile's at most 640 px; an
image is never enlarged. `store` writes two files, the photo at `<root>/<space>/<name>` and its tile at
`<root>/<space>/tiles/<name>` (same name). A stripped upload already within 1024 px is the photo byte for
byte (and keeps its format); a larger one is stored only as an upright re-encoded JPEG (named `.jpg`),
and the original is kept nowhere. The tile is always a JPEG. Both are written from the stripped upload,
so metadata is gone from each. `read(..., TILE)` never falls back to the photo: a missing tile is
observed (`tilePresent`, WARN) and answered empty. `requireStorable` refuses, through the Observer
(an `InvariantViolationException` naming `headerDecodes` or `pixels`), an upload whose header does not
decode or declares more than 100,000,000 pixels; it reads the header only and writes nothing, so the insects
controller (identify and add-photo) and the identify command call it before any charge. A body that does not
decode passes it and is refused by `store` itself with the port's `ImageRefusedException` (an
`InvariantViolationException` subtype, violation `FilesystemImageStore.store.decodable`, nothing written).
That is a refusal of the user's photo, counted at ERROR where `store` throws it. `PhotoScaler.fitJpeg`, which catches the
decoder's failure, counts it too, at INFO (`fitJpeg.decodable`), and answers it (a `Fitted` holding the JPEG, or
`undecodable` and no bytes, never a throw); the store's worker builds the `decodable` refusal and hands it back, and `store` throws it past its failure handler and the timeout adapter, so it is
never counted as a fault. A refusal the worker reaches after the timeout has fired is not counted: the caller was
answered with the timeout, which is. `conform` counts the same refusal at WARN and leaves the file alone. A decoded image that `fitJpeg`
cannot draw upright or re-encode is a fault: a `ReencodeFailedException` (package-private, an
`IllegalStateException`), noticed at ERROR (`fitJpeg.jpegEncode`), which `store` propagates (a 500) and which stops a
`conform` run, as a failed read or write does, wrapped once more to name the file (`conform.jpegEncode`). The outer
catches notice every failure that reaches them, counted or not upstream (`bulkheadExecute` / `timeoutExecute`,
`RETHROWN`).
Callers map only that subtype to a bad photo: any other `InvariantViolationException` from the pipeline
is a fault and surfaces as one (`InsectsControllerPipelineInvariantTest`). Store refusals are mapped before any charge: the identify
command stores the upload before it reserves the budget (and deletes it again on a budget refusal or a later
failure), so a refused photo or a full write bulkhead costs no identification; the controller answers every
refusal of the image (format, size, header, body, a photo vision cannot read) with `422`: identify with its
form, add-photo with a small "photo not added" page linking back to the insect, never a redirect, so the request metric shows which edge it came through (J2); a full write bulkhead with `?limit=BUSY` on identify and `?error=busy` on
add-photo. `store` runs its decode, re-encodes and both writes under the `image.store.write` bulkhead
(2 concurrent, 2 s wait) and timeout (10 s, `upload = true`). Its writes are atomic: each file goes to a
`.partial-` temp file in `tiles/` (the photo's too, deliberately: `conform` lists only the space directory, so
a temp file is never taken for a photo) and is moved into place with `ATOMIC_MOVE` (the helper `conform`
shares), the tile before the photo; a failed or timed-out store removes both files and any temp file. `FilesystemImageStore.conform(space)` backfills a space to
what `store` would have written (downscales any photo over 1024 px in place under its own name, writes
every missing tile, leaves an undecodable file alone at WARN and names it in the report, skips a file deleted
mid-run as a swallowed failure) and returns a `ConformReport(downscaled, tiled, unchanged, undecodable)`; it is idempotent, and the seeder and `db-init` run it for `insects` and `plants` on
every run.

**Location privacy.** Photo metadata and exact location never persist. `ImageUpload.gps()` reads
the EXIF fix (empty when absent or malformed) and `ImageUpload.withoutMetadata()` returns the upload
with EXIF, XMP, IPTC and comment segments removed and image data untouched (no transcoding); only the
EXIF Orientation survives, as a minimal APP1, so the picture still displays upright. A JPEG keeps only
`APP0` (JFIF), `APP2` (ICC) and `APP14` (Adobe) among its `APPn` segments, so `APP11` (JUMBF/C2PA) and every
other one goes; bytes appended after the image's end (a motion photo's MP4, a phone's trailer) are dropped;
the JPEG walk skips fill bytes and resynchronises past junk as a decoder does, dropping the junk. `gps()`
treats an exact 0°, 0° as no fix. The `ImageStore`
contract: every image a store writes is stripped first, and an upload that strips to something other than
the same kind of image is refused with nothing written; images a store serves without having written
(classpath seed photos) are stripped once where they are kept. `GridCell` is a 2.5-arc-minute cell of
the lat/lon lattice (`latIndex`, `lonIndex`) and the only form of location the app keeps:
`OrganismObservation.area` persists it as two nullable indices, and `GridCell.resolve(claimed, upload)`
is the one place the rule "client cell wins, else EXIF, else none" lives (commands call it, adapters never
do). `Coordinates` is the exact point, request-scoped: it is snapped to a cell and discarded, and
the ArchUnit `LocationPrivacyComplianceTest` (management-console) forbids it as a persisted component.

### observation-test  (`com.naturalist.observation.test`)

Shared `ImageFixtures` (synthetic JPEG/PNG/WebP bytes with and without EXIF, GPS, XMP, IPTC and
comments). It is a *main* source set so other modules can use it, and consumers depend on it at
test scope only, never compile scope. Its own tests (`ImageUploadStripTest`, `ImageUploadGpsTest`)
exercise the `observation` kernel's `ImageUpload`, which cannot host them without a cycle.

### image-store-mock  (`com.naturalist.observation`)

`ImageStoreMock`, the one `ImageStore` every test shares: a real `FilesystemImageStore` over a directory of its own that
records its calls and fails on request. A *main* source set, consumed at test scope only. It is apart from
`observation-test` because `image-store-filesystem`, which it wraps, tests itself with `observation-test`.

### catalog-rdbms  (`com.naturalist.catalog.rdbms`)

Postgres/MyBatis adapter for `Catalog`: per-domain `<domain>_catalog_token`
SQL views unioned into `catalog_search_token`, queried by `RdbmsCatalog` with
`pg_trgm` fuzzy/type-ahead search. It is the app's catalog: `RdbmsCatalog` is a
`@DomainService`, found by the scan when the jar is on the classpath. At construction it
validates that every `(domain, entity_type)` the view can emit resolves
against the registered `DomainId`s and each `CatalogContribution#entityNames()`.
A new searchable name goes in both the contribution's tokens and the domain's view. Its
matching semantics differ deliberately from the in-memory reference adapter
— see the adapter-defined section of `Catalog#search`'s Javadoc
(`kernels/catalog`).

## DAG Position

```
field-notes  →  framework
taxonomy     →  framework

<any>-api         →  framework, identifiers, field-notes
<organism>-api    →  framework, identifiers, field-notes, taxonomy
```

## Hard Rules

- `identifiers` contains typed identifiers only — `EntityName` subclasses (slug) and
  `EntityId` subclasses (UUIDv7). No value objects. No behavior. If it is not an
  identifier, it does not belong there.
- `PersistenceId` does not exist in Java. Domain records carry either an `EntityName`
  (via `NamedEntity`) or an `EntityId` (via `Entity`), and nothing else identity-shaped
  (ADR-022, superseding ADR-021).
- Do not call `UUID.randomUUID()` from domain or kernel code. The kernel's UUIDv7
  generator is the only source of `EntityId` values.
- `field-notes` and `taxonomy` contain shared value objects and
  controlled vocabularies only — no entity definitions, no per-domain logic.
- Do not add a new class to any kernel without considering whether it is truly
  cross-cutting. Kingdom-specific concerns belong in the domain module, not here.

## Observability Framework

All domain types implement `Observable`, which requires `Consumer<? extends Constraints> invariants()`. `Constraints` is
a fluent builder with constraint methods in two forms:

**Direct-value form** — pass the component value directly. Use this inside `invariants()` on the record that owns the
field (when `this` is the enclosing record):

- `notNull(value, name)` — general null check
- `notBlank(value, name)` — rejects null, empty, and whitespace-only Strings (`StringUtils.isNotBlank`)
- `entityName(e, name)` — validates `EntityName`
- `enumValue(value, Type.class, name)` — a string naming an enum constant (an enum column, a request
  value): blank passes, anything else must be exactly a constant's `name()`; pair with `notBlank` when required
- `inRange(value, min, max, name)`, `atLeast`, `atMost`, `greaterThan` (exclusive) — a present `Comparable`
  within the bound; null fails. `inRangeOrNull` / `atLeastOrNull` / `atMostOrNull` / `greaterThanOrNull` pass null.
  Never spell a range or sign check as an `isTrue` expression
- `entries(map, name, (c, key) -> ..., (c, value) -> ...)` — a map: null fails, and every key and every value passes its
  own check, counted as `name.key` and `name.value`

**By-function form** — pass the parent object and a method reference. Use this only when evaluating a child property
from outside the parent (e.g. `namedEntity(this, FooAggregate::fooInfo, "fooInfo")` to descend into a child Observable):

- `namedEntity(o, fn, name)` — validates a `NamedEntity` child and descends into its invariants
- `valueObject(o, fn, name)` — validates a `ValueObject` child and descends into its invariants
- `observable(o, fn, name)` — validates any `Observable` child (e.g. a `BehavioralCollection`)
- `readModel(o, fn, name)` — validates a `ReadModel` child and descends into its invariants
- `criteria(o, fn, name)` — validates a `Criteria` child and descends into its invariants
- `request(o, fn, name)`, `domainEvent(o, fn, name)` — the same for a `Request` and a `DomainEvent`
- `notNull(o, fn, name)` — general null check on a child property
- `notBlank(o, fn, name)` — not-blank check on a child String property
- `namedValue(o, fn, name)` — validates a `NamedValue<?>` child property

Do not use the by-function form when the direct-value form suffices — the functional indirection adds no value when
`this` can never be null.

**Predicate constraints** — `isTrue(boolean, name)` / `isFalse(boolean, name)` — carry a complex condition under the
name of the method that computes it (`isTrue(family.belongsToOrder(order), "familyBelongsToOrder")`,
`isFalse(token.isConsumed(), "isConsumed")`), so the metric tag names something a reviewer can open. Use them for
cross-field invariants and for an operation's *decisions* still being made. A decision already made (a refusal, a
carry-on) is recorded with `methodObserver.refused("<name>").observe(Level.WARN)` (or `observer.refused("<method>",
"<name>")`) before throwing the exception the operation already throws; it emits the same series a forced
`isTrue(false, …)` did, and the `RefusedDecision` recipe rewrites that old form (PL-21).

**Part of an observable: `only` and `except`.** A consumer whose process needs some of an observable's rules picks them
from its `invariants()` by method reference: `namedEntity(info, "info", only(CladeInfo::placement))`, or
`except(Sighting::participantsNotEmpty)` for all but those named. `namedEntity`, `valueObject`, `readModel`, `criteria`,
`request`, `domainEvent`, `aggregate`, `observable` and their `...OrNull` forms take the pick (`Rules`, static factories). A rule is found by its name, so a
rule across parts must be named for the method that computes it. Each rule is counted under the name a full check gives
it. A pick that names no rule, or a lambda (which has no name), fails as `UndeclaredRuleConstraint`; when `invariants()`
skipped a `when` or `whenNotNull` block the rule may be in there, so it passes and the script covers it. When to pick:
rule 5 of `docs/observability-standards.md`.

**Arguments vs state.** `arguments(...)` is for values the *caller passed* — the method's boundary contract, always
`throwWhenInvalid()`. `state(...)` takes the same constraint lambda for values the method *acquired or computed during
its own run* — an aggregate fetched from another api, a count, a looked-up mapping, a decision — and the terminal
operation is the consumer's choice. The two are told apart by the `kind` tag (`argument` | `state` | `caught`) on
`naturalist.invariant.check`, so a violation points at the caller or at what the method consumed. A value that is not
one of the method's parameters (or an element of one) never goes through `arguments(...)`. To walk an acquired
object's *own* `invariants()` rather than the facts this method depends on, use `observable(...)` / `namedEntity(...)`; it is
tagged `kind=state` too, since the object is something the method acquired or built.
Security-critical classes (`accounts-core`, console authentication, registration) construct their `Observer` in
`MonitoringMode.ALWAYS` so valid decisions are counted too (as the `INFO` baseline); everything else stays `ON_FAILURE`.

**Observe and filter: `validState` / `validArguments`.** A consumer that leaves out the invalid elements of a
collection and carries on with the rest (a list page, a catalog contribution, a read-side assembler) filters with a
predicate: `stream.filter(methodObserver.validState(Level.WARN, (s, n) -> s.entityName(n, "depictedCompound")))`
(or `observer.validState("<method>", level, check)` when the method observes nothing else). The predicate observes
the constraint on each element, counts each failure once under the caller's scope (`Class.method.label`, the same
series a hand-written `filter(x -> !m.state(...).observe(level).isNotValid())` emits) and answers whether it held.
`validState` is for acquired or computed elements; `validArguments` for the elements of a parameter, tagged
`kind=argument` (`INFO` for a caller-sent list). A null element fails through the kind constraint itself; the null
*collection* stays the caller's own check before the stream, and the whole-collection kind check is skipped,
since it would refuse every element for one bad one. When the method carries on without the collection too, one call does
both: `m.validArguments(nodes, "nodes", Level.WARN, (i, node) -> i.valueObject(node, "node"))` (or `validState`) counts a
null collection under its own label and answers a stream of the valid elements, empty for a null one. `Pages.validRows` is this predicate over a `Page`. The
`ObserveAndFilter` recipe rewrites the hand-written one-constraint form and marks any other. `BehavioralCollection`
does not use it: its constructor drops nulls and keeps invalid elements, so the consumer decides.
A for-each loop that opens with such a check and only a `continue` is the same filter written by hand, and the recipe
marks it too: filter first, then `forEach`, `map` or loop over what is left. A value the check looked up
(`genusByName.get(info.genusName())`) is looked up again after the filter. The recipe leaves a loop alone when filtering
first could change what it does or would repeat work: it builds or computes something before the check, skips or stops
again after it, walks by index, or does more than read what the check reads (a `seen` set it adds to).

**Caught failures: `noticeError`, not a constraint.** A constraint checks a value. In a `catch` block there is nothing left
to check: the failure has already happened, and the catch only needs to count it. Notice it with
`m.noticeError("<name>", e, Handling.X)` (or `observer.noticeError("<method>", "<name>", e, Handling.X)` when the method
observes nothing else). It is one increment of `naturalist.invariant.check` tagged `kind=caught`, `outcome=violated`,
`level=error`, with the exception's simple class name as `exception` (in place of `constraint`) and what the catch does
next as `handling` (plus `sqlstate`, the SQLState of the first `SQLException` in its cause chain, when it holds
one: `23503` a foreign key, `23505` a unique key, `nonstandard` for a value that is not five letters or digits), so existing alerts and dashboards on `outcome="violated"` see it unchanged, and a dashboard can split
the failures the system absorbed (`handling="swallowed"`) from the ones that still reached a caller (`rethrown`,
`wrapped`). Pass the `Handling` that matches the catch's next statement: `SWALLOWED` when it returns a fallback, skips
the step or does nothing; `RETHROWN` when it throws `e` itself (after any cleanup); `WRAPPED` when it throws a new
exception carrying `e` as the cause. It never throws, so the catch keeps its own behaviour and its cause:
`m.noticeError("jsonSerialize", e, Handling.WRAPPED); throw new IllegalStateException("...", e);`,
`m.noticeError("sqlInsert", e, Handling.RETHROWN); throw e;` or
`m.noticeError("httpGet", e, Handling.SWALLOWED); return FALLBACK;`. The name is the call that failed, never a
past-tense result (`docs/observability-standards.md`, rule 15). Never record a caught failure with `refused(...)` at `ERROR` (or the old `state(s -> s.isTrue(false, "<name>"))`): it
reads as a check that can never hold, and `throwWhenInvalid()` there drops the caught exception (it takes no cause).
`refused(...)` is right when the catch turns the failure into a *decision* observed below `ERROR` (a WARN refusal,
an INFO signal such as an undecodable photo in `PhotoScaler.fitJpeg`); `noticeError` is always `ERROR`.

**One `MethodObserver` per method.** A method that observes more than once — its arguments, then a decision, then the
entity it wrote — obtains `MethodObserver m = observer.forMethod("name")` once and routes every observation through it
(`m.arguments(...)`, `m.state(...)`, `m.namedEntity(...)`, `m.observable(...)`); a private
helper may be handed the `MethodObserver`, and then observes under its caller's name; any other observes under its own
(rule 2 of `docs/observability-standards.md`). No helper is handed the method name. Spelling the name as a string at each site (`observer.arguments("x", …)` here,
`observer.forMethod("x")` there, `helper("x", …)`) is an anti-pattern: the sites drift apart on rename and the metric
ends up scoped to a method that no longer exists. Reference: `AccountCommandImpl`.

`Observer` validates entities at insertion points — `TestEntitySource.insert()` calls
`observer.arguments("insert", i -> i.namedEntity(entity, "entity")).throwWhenInvalid()`. Insertion is an
argument-validation site: the producer refuses bad input at its boundary. For method-body observation of *produced*
state, the producer uses `.observe()` (metrics only) and hands the value to the consumer, which chooses the terminal
operation. See ADR-017's *Producer vs. consumer* section. Repository reads are the canonical producer: they check
their arguments and return what they read without observing it, and the consumer observes it (`domains/CLAUDE.md`,
Repository Architecture; decided 2026-11-27). Use `@Nullable` from JSpecify (`org.jspecify`) for nullable
field documentation.

## Testing Observables

Every domain type (`NamedEntity`, `Entity`, `Aggregate`, `ReadModel`, `Criteria`, `Request`,
`DomainEvent`, `ValueObject`, `BehavioralCollection`) implements `Observable` and declares `invariants()`. Unit tests verify invariants via
`Observer` → `MethodObserver` → `InvariantObservation` — never by calling `isValid()` on
individual `Constraint` objects. The `InvariantObservation` gives the full set of failing
invariant names in a single assertion, eliminating the need to debug which constraint broke.

One `Observer` per test class (static field). One `MethodObserver` per test method. See
any `*Test.java` in a `*-api` module for the canonical pattern.

**Valid case:** construct with all required fields populated via `RandomValue` helpers;
nullable components are null; assert `invalidInvariants().isEmpty()`.

**Invalid case:** construct with nulls for every component. Use
`invalidInvariantNamesRemovingPrefix` with `mo.observationPoint()` to strip the
test-infrastructure prefix, then assert the exact set of domain-relative invariant paths
with `containsExactlyInAnyOrder`.

Key rules:

- `mo.forMethod(...)` must match the test method name exactly — it scopes the observation
- `mo.namedEntity(e, label)` for `NamedEntity`/`Aggregate`; `mo.observable(o, label)` for any other `Observable` (`ReadModel`, `Criteria`, `Request`, `DomainEvent`, `BehavioralCollection`)
- Invalid-case assertions use `containsExactlyInAnyOrder` — exact set, no extras, no missing
- `observationPoint()` returns `ClassName.methodName` — the prefix before the label segment

**Asserting a metric** is the exception: only when the count is the behaviour under test. Such a test
asserts the Observer's counts through `ObserverCounts` (`framework-test`): `nte.counts()` where the test
registers `NaturalistTestExtension`, else `@RegisterExtension final ObserverCounts counts = ObserverCounts.create();`
at the top of the class; never by attaching a registry to `Metrics.globalRegistry`, which every test in the JVM
shares (PL-26, `docs/observability-standards.md`). `framework`'s own tests, which cannot reach
`framework-test`, are the one exception the standards doc allows.

## BehavioralCollection

Behavioral collections are `final class`, not records. They extend
`BehavioralCollection<T extends Observable>` from `kernels/framework` and live in the
owning `<domain>-api`. Constructor is package-private;
`public static of(...)` and `public static empty()` are the only external instantiation
paths. The defensive copy is inherited from the base class constructor, which never throws: a null
collection becomes empty and null elements are left out, each counted at `WARN`, so a
domain `of(...)` adds no null check of its own.
Domain-specific filtering methods return new instances via the package-private constructor.
See ADR-011 and ADR-012. Reference implementation: `InsectEntityCollections` in `insects-api`.

## Kernel Testing Convention

**Kernel code is tested through its first consumer**, not via dedicated unit tests in
`kernels/<kernel>/src/test/`. Most kernel primitives (`NamedEntity`, `Constraints`,
`Observer`, `ObservableConstraint`, etc.) are exercised transitively by every domain
test — a subtle bug in the framework turns half the suite red on the next
`mvn verify`. Direct kernel tests would duplicate that coverage.

**Default: no direct kernel test.** The first consumer's existing tests prove the
primitive works in the shape that actually matters.

**Write a direct kernel test when one of these holds:**

- **No immediate consumer.** A new primitive lands ahead of the consumer it's
  designed for. Write a small placeholder test that documents the semantics; fold
  into the consumer's tests once a real consumer arrives.
- **Subtle non-orthogonal semantics.** The primitive has edges the first consumer
  doesn't exercise — e.g. a constraint that behaves differently when both parent
  and value are null, but no consumer constructs that shape. Test the uncombined
  edge directly.
- **Stateful or lifecycle behaviour.** Registries, thread-locals, clock-bound
  helpers. Direct tests pin lifecycle cleanly in a way consumer tests don't.

**Recent example.** `NamedEntityOrNullConstraint` shipped without a kernel test
(commit `150009d`); `InsectFamilyInfo.invariants()` was the
first consumer, and its tests cover both null and non-null paths through the
constraint. Adding a kernel-level test would re-verify edges that
`InsectFamilyInfoTest` already covers.

**Scope of this convention.** Applies to all kernels: `framework`, `framework-test`,
`field-notes`, `taxonomy`, `biogeography`, `catalog`, `catalog-inmem`,
`catalog-rdbms`, `habitat`, `image-store-filesystem`, `image-store-mock`, `measurements`, `observation`, `observation-test`. The `framework-test` kernel additionally carries the
"no test infra for test infra" rule — don't add unit tests for code that exists
only to support other tests; rely on manual smoke + the consuming `*-repository-test`
modules.
