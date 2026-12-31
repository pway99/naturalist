# The amateur Naturalist

Modular-monolith domain application in `com.naturalist`. ADRs: [`docs/adr/`](docs/adr/README.md).

Area-specific conventions (load when working in that area):

- [`kernels/CLAUDE.md`](kernels/CLAUDE.md) — framework, observability, BehavioralCollection
- [`domains/CLAUDE.md`](domains/CLAUDE.md) — identity model, record conventions, field
  annotations, TestEntitySource, repository architecture, **api surface namespace
  patterns**, query rules, new-module scaffolding, PR size
- [`domains/<domain>/CLAUDE.md`](domains/) — per-domain vocabulary and invariants
- [`docs/measurement-standards.md`](docs/measurement-standards.md) — units
- [`docs/observability-standards.md`](docs/observability-standards.md) — observability rules
  (every exception noticed, decisions observed, consumer decides); wins over older guidance

Cross-effort status (load when the user asks "where are we", "what's next",
or starts work that touches multiple plans):

- `~/dev/naturalist-notes/work-tracker.md` — single index of every open effort,
  with the decided ordering. Each row points to its source-of-truth plan; the
  tracker itself owns no scope. Live forks and open
  questions are GitHub Issues on `pway99/naturalist` (`gh issue list`), with the old `PL-N` number in the title
  where there was one.

**Planning status lives outside this repo.** `~/dev/naturalist-notes` is a private,
local git repo holding the work tracker. Update it there and commit there freely.
A fork or open question found mid-work becomes a GitHub Issue (labels `design-question`, `enhancement`,
`bug`, `before-launch`), and the PR that settles it says `Fixes #N`. Issues are public: anything that would
help someone attack the app goes in a private GitHub security advisory instead, never an issue, and no issue
carries a credential or personal detail. Never commit a tracker or status-only change to this
repo, and never make a commit or merge here only to update planning docs. Plans,
designs and ADRs stay in `docs/` and are committed together with the work they
describe. In the tracker, delete a row when its work ships (`git log` here records
what shipped) and write no "last updated" or "today" narrative.

Cold storage — **do not load, search, or grep by default.** Read only when
explicitly investigating historical context (a resolved fork, a completed
slice's mechanics, an ADR's deep argument). Surfacing these in routine
work pollutes context with content that no longer drives decisions:

- `docs/plans/archive/` — completed and superseded plans.
- `~/dev/naturalist-notes/parking-lot-resolved.md` — resolved forks.
- `docs/adr/rationale/` — deep-argument companions to the canonical ADRs.
  Prefer `docs/adr/ADR-N-*.md` (short form) first; consult the rationale
  file only when the short form does not carry enough context.

When excluding directories from a broad search, pass these paths to
`grep --exclude-dir` / `find -prune` explicitly.

## Identity

Every domain class implements exactly one of `NamedEntity`, `Entity`, `Aggregate`,
`ReadModel`, `Criteria`, `Request`, `DomainEvent`, `ValueObject`, `BehavioralCollection` (all from
`kernels/framework`; all extend `Observable` and declare `invariants()`). Signatures and rules in
[`domains/CLAUDE.md`](domains/CLAUDE.md).

Two identity branches share a common `Named<KEY>` data-layer port (ADR-022):

- **`NamedEntity<NAME extends EntityName>`** — natural-key slug identity.
  `EntityName` is never null, kebab-case, and the stable cross-domain reference
  (ADR-001). `EntityName` subclasses live in `domains/identifiers/`.
- **`Entity<ID extends EntityId>`** — surrogate UUIDv7 identity. `EntityId` is
  generated at record construction, validated `version() == 7` at the boundary,
  and never crosses a domain boundary as a raw `UUID`. An `EntityId` is a typed value in
  `domains/identifiers/`, and any domain may hold it, as it may hold an `EntityName`
  (ADR-022 amendment, 2026-12-14; first case `ZoneId`). Use a kernel-provided generator;
  `UUID.randomUUID()` is forbidden.

No domain record carries a `PersistenceId` component — it does not exist in
Java (ADR-022, superseding ADR-021).

## Module layout

```
kernels/
  framework/          — NamedEntity, Entity, EntityName, EntityId, Aggregate,
                        ReadModel, Criteria, Request, DomainEvent, ValueObject, Observable,
                        Observer, BehavioralCollection, Resilience facade
  framework-test/     — TestEntitySource, TestEntitySourceTest, EntityRepositoryTest,
                        NaturalistDatabase, NaturalistTestExtension, TestDataHelper, and EmailSenderMock and
                        ChallengeVerifierMock (the one stand-in each for outbound email and human verification)
  field-notes/        — Description (four-level Durrell description, and the placeholder a rank holds until it is written)
  taxonomy/           — TaxonomicClassification (organism domains only)
  catalog/            — cross-domain reference resolution (DomainId, Catalog)
  catalog-inmem/      — in-memory reference adapter for catalog (test-scoped by consumers, never in the app)
  catalog-rdbms/      — the app's catalog: search over the live tables through the domains' token views
  image-store-filesystem/ — ImageStore over a directory root (seed photos are copied in by the seeder)
  image-store-mock/   — ImageStoreMock, the one ImageStore every test shares: a real filesystem store that records
                        its calls and fails on request (test-scoped by consumers)
  observation-test/   — ImageFixtures: synthetic JPEG/PNG/WebP bytes with and without metadata (test-scoped by consumers)
domains/
  identifiers/        — typed names (EntityName subclasses), typed ids (EntityId subclasses)
                        and the named values several domains share (EolPageId, ScientificName)
  <domain>/<domain>-api, <domain>-core, <domain>-repository-test
                      — and, for a domain the naturalist app reads, <domain>-rest-api (insects-rest-api first:
                        the species card at /api/v1/insects/species/{slug}, and the AppRefLinker that sends the
                        app's graph to /app/insects/<slug>; clues-rest-api, the clues of an entry at /api/v1/clues)
  ecology/            — a naturalist's private journal: sightings, stakeouts and stories, and the admin's
                        review queue through which a shared journal photo reaches an organism page
                        (ecology-api, -core, -repository-test, -repository-rdbms, -test-context, -console)
  clades/             — the clades domain: curated clades bookmarked on EOL's tree, or placed
                        between its rungs; clades-core also implements library's
                        TreeOfLifeQuery port over EOL's tree (Pat's ruling C, 2026-12-08),
                        and clades-test-context serves it to other domains' tests
  clues/              — questions an organism's interaction records can answer, drawn from EOL's TraitBank and the
                        organism domains' catalogues (clues-api, -core, -test-context, -rest-api; nothing stored, no console)
  photos/             — the one photo store: every stored photo once (Photo, PhotoId), referenced by id from
                        the journal, zones and organism pages, served at /photos/{id} and its tile to
                        whoever may see it (photos-api, -core, -repository-test, -repository-rdbms,
                        -test-context, -console)
  identification/     — identifying any photo and routing its name to the organism domain that keeps it
                        (identification-api: IdentificationCommand, IdentificationReceiver, IdentificationRefused
                        (the port-level refusal), RankDescriptionWriter (a rank's Durrell descriptions and
                        features, shared by the receivers), RankPhotoCommand, RankPhotoQuery and RankPhotoKeeper
                        (moving a catalogue photo to another rank), and MovableRankPhotos (a final class: the photos
                        a rank page's viewer may move, shared by the organism consoles); identification-core
                        implements the commands, the query and the writer, and each organism core the receiver and
                        the keeper;
                        identification-test-context serves them to other domains' tests;
                        identification-console: the shared /identify page, which records into the journal)
  vertebrates/        — birds and reptiles, in one domain with a sub-domain for each group (fish, mammals and
                        amphibians later): ranks that ask nothing group-specific, and facts of their own
                        attached to any rank (vertebrates-api, -core, -repository-test, -repository-rdbms,
                        -test-context, -console: /birds, /reptiles, /vertebrates)
external-authorities/
  eol/                — EOL: eol-api (the Dynamic Hierarchy model and EolHierarchyQuery; EolPageId lives in identifiers),
                        eol-core, eol-repository-test, eol-repository-rdbms, eol-client,
                        eol-client-mock, eol-test-context, eol-console (the /eol pages);
                        see external-authorities/eol/CLAUDE.md
external-services/
  language-model/     — vision and text generation, named for the capability: language-model-api (VisionService,
                        TextGenerationService), language-model-anthropic (one client module per provider),
                        language-model-mock (the one stand-in every test shares), language-model-test-context.
                        An external authority is one named source; an external service is a capability several
                        providers can serve behind one API (Pat, 2026-12-19)
adapters/
  resilience-resilience4j/ — bridges kernel Resilience facade to Resilience4j
apps/
  management-console/ — composition-root deployment artifact (Spring Boot); also the SharedPhotoReceiver
                        adapters that hand an approved journal photo to its organism domain
  eol-importer/       — plain main(): loads an EOL Dynamic Hierarchy release into Postgres
  naturalist-rest-api/ — the naturalist app's JSON API (ADR-030 D4): a library management-console depends on,
                        composing the <domain>-rest-api modules; holds the routes no domain owns (the graph,
                        in package com.naturalist.catalog) and the API-wide pieces (com.naturalist.restapi:
                        problems, the /api/** fallback, OpenAPI). A deployment in waiting; see apps/CLAUDE.md
  naturalist-app/     — the naturalists' app (ADR-030): a SvelteKit static client, built by the Dockerfile's
                        ui-build stage and served by management-console under /app. The one apps/ member
                        that is not a Maven module; conventions in apps/naturalist-app/CLAUDE.md
```

## DAG (no cycles)

```
bootstrap                   →  application
<domain>-repository-test    →  <domain>-api
<domain>-repository-rdms    →  <domain>-api
<domain>-core               →  <domain>-api
<domain>-api                →  framework, identifiers, field-notes, and any kernel on
                               the rule-1 allow-list below
<organism>-api              →  the same, plus taxonomy
<organism>-core             →  <organism>-api, identification-api; a core that receives identifications
                               (insects, arachnids, plants, vertebrates) also authority and library-api; any <domain>-core may
                               depend on eol-api (Pat, 2026-12-16), and those four declare it
identifiers                 →  framework
field-notes                 →  framework
taxonomy                    →  framework
habitat                     →  framework
measurements                →  framework
authority                   →  framework
ecology-api                 →  framework, identifiers, catalog, observation, measurements, taxonomy (a zone
                               summary orders references by rank)
ecology-repository-test     →  ecology-api, insects-api, plants-api, arachnids-api, vertebrates-api (its
                               fixtures' and codec mock's participant names), framework-test, identifiers-test
ecology-core                →  ecology-api, zone-api, sensors-api, soil-api, catalog, taxonomy,
                               identification-api (a sighting's identify row; the identification worker answers its
                               refusals), photos-api (PhotoCommand: a
                               sighting photo is stored once in the photo store)
ecology-console             →  ecology-api, ecology-core, catalog, zone-api, observation, taxonomy,
                               identification-api (IdentificationCommand.catalogue and the
                               IdentificationRefused it throws: a correction to an EOL page), photos-api
                               (PhotoQuery: the review queue's admin image route), spring-web, spring-webmvc (the
                               submitted notice's flash attribute), spring-context
clades-api                  →  framework, identifiers, field-notes, authority, eol-api
clades-core                 →  clades-api, library-api, eol-api
clues-api                   →  framework, identifiers, field-notes, catalog
clues-core                  →  clues-api, eol-api, catalog (OrganismPages, RelationshipGraph), taxonomy (RankName: which
                               answers are species), identifiers, field-notes, framework; insects-, plants-, arachnids-,
                               vertebrates- and eol-test-context in its tests only
clues-test-context          →  clues-api, clues-core, insects-, plants-, arachnids-, vertebrates- and eol-test-context,
                               framework-test
clues-rest-api              →  clues-api, catalog (AppLinks), field-notes, framework, spring-web, spring-webmvc,
                               spring-context; clues-test-context in its tests only; never naturalist-rest-api, clues-core or a console
arachnids-test-context      →  arachnids-api, arachnids-core, arachnids-repository-test, and the test contexts
                               arachnids-core's own tests use
eol-core                    →  eol-api
eol-repository-test         →  eol-api
eol-repository-rdbms        →  eol-api
eol-console                 →  eol-api, library-api (TreeOfLifeQuery: a taxon page's clade and rank rows),
                               spring-web
eol-importer                →  eol-api, eol-repository-rdbms (for the schema file), persistence
naturalist-rest-api         →  catalog, framework, field-notes, spring-web, spring-webmvc, spring-context, springdoc,
                               clues-rest-api, insects-rest-api (and, as they arrive, every other <domain>-rest-api and the apis its
                               cross-domain routes read); insects-test-context in its tests only; never
                               management-console or any *-console
insects-rest-api            →  insects-api, catalog (AppRefLinker), framework, identifiers, spring-web, spring-webmvc,
                               spring-context; insects-test-context in its tests only; never naturalist-rest-api,
                               insects-core or a console
management-console          →  naturalist-rest-api, besides every domain, kernel and adapter it composes
biogeography                →  framework, field-notes
catalog                     →  framework, identifiers, field-notes
observation                 →  framework, identifiers, taxonomy
identification-api          →  framework, identifiers, field-notes, observation, taxonomy (RankName: MovableRankPhotos),
                               catalog, eol-api
identification-core         →  identification-api, language-model-api, usage-api, eol-api, library-api (LibraryCommand: every
                               identification's citations, a correction's links included), photos-api (PhotoQuery: who
                               owns a rank photo; only a catalogue photo moves), observation, catalog, framework;
                               eol-test-context, library-test-context, usage-test-context, photos-test-context,
                               photos-repository-test and image-store-mock in its tests only
identification-test-context →  identification-api, identification-core, language-model-test-context, eol-test-context,
                               library-test-context, photos-test-context, framework-test; image-store-mock in its
                               tests only
identification-console      →  ecology-api (JournalCommand: /identify records into the journal; ParticipantQuery and
                               ParticipantRefCodec: the organism search and choice of the move-photo page),
                               identification-api (RankPhotoCommand, RankPhotoQuery: that page), catalog (EntityRef,
                               EntityRefLinker), observation, identifiers, framework, spring-web, spring-webmvc,
                               spring-context; ecology-test-context, identification-test-context, catalog-inmem and
                               image-store-mock in its tests only
naturalists-test-context    →  naturalists-api, naturalists-core, naturalists-repository-test (zone-console's tests take
                               NaturalistQuery from it)
photos-api                  →  framework, identifiers, observation
photos-core                 →  photos-api, observation (ImageStore, through photos-api)
photos-console              →  photos-api, observation (ImageStore, ImageVariant, through photos-api), framework,
                               spring-web, spring-webmvc, spring-context
zone-core                   →  zone-api, photos-api (PhotoCommand: a zone gallery photo is stored once in the
                               photo store)
language-model-api          →  framework
language-model-anthropic    →  language-model-api, framework, the vendor SDK (the only module that may use it, ADR-028)
language-model-mock         →  language-model-api, identifiers (EolPageId), framework-test
language-model-test-context →  language-model-api, language-model-mock, framework-test; eol-test-context in its
                               tests only
image-store-filesystem      →  framework, observation
image-store-mock            →  framework, observation, image-store-filesystem, framework-test; observation-test in
                               its tests only
insects-console, plants-console, arachnids-console
                            →  ecology-api (JournalQuery: a rank page's "Your journal" section), identification-api
                               (RankPhotoQuery, through MovableRankPhotos: which photos get "Wrong organism?"), besides
                               their own api, core and the kernels and apis they read; ecology-test-context,
                               ecology-repository-test and identification-test-context in their tests only
vertebrates-console         →  vertebrates-api, observation, catalog, library-api (TreeOfLifeQuery, CitationQuery),
                               ecology-api (JournalQuery: a rank page's "Your journal" section), identification-api
                               (MovableRankPhotos), spring-web, spring-webmvc, spring-context; vertebrates-, clades-,
                               library-, identification- and ecology-test-context
                               and ecology-repository-test in its tests only
vertebrates-test-context    →  vertebrates-api, vertebrates-core, vertebrates-repository-test
library-console, soil-console, chemistry-console
                            →  in their tests only: catalog-inmem, for the real catalog; library-console also
                               clades-test-context, clades-repository-test and insects-test-context; soil-console also
                               chemistry-test-context and chemistry-repository-test
framework                   →  Jackson, Commons, Micrometer, JSpecify only
framework-test              →  framework
```

Rules:

1. api modules depend only on `framework`, `identifiers` and `field-notes`, plus — as
   the domain needs them — `taxonomy`, `observation`, `habitat`,
   `biogeography`, `measurements`, `catalog`, `authority` and `eol-api`.
   Nothing else: never `language-model-api` (only a core calls the model, and no api exposes it), and never
   another domain's api, core, repository-test or repository-rdms. Who uses what today:
   `taxonomy` in arachnids, ecology, identification, insects, library, microbes, plants, vertebrates and worms; `observation` in
   arachnids, ecology, identification, insects, photos, plants, vertebrates and zone; `habitat` in insects; `biogeography` in
   plants; `measurements` in chemistry, ecology, microbes, sensors, soil, weather and zone; `catalog` in arachnids,
   chemistry, clues, ecology, identification, insects, library, plants and vertebrates; `authority` in clades, insects, library and `eol-api`; `eol-api` in
   clades, identification and library. The organism apis (insects, plants, arachnids, vertebrates) never depend on `eol-api`: what
   they need of EOL is a shared named value in `identifiers` (`EolPageId`), used directly (Pat, 2026-12-17).
2. core may import another domain's **api** only — never its core, repository-test, or
   repository-rdms.
3. repository modules depend only on their own api (+ framework).
4. bootstrap depends on everything; nothing depends on bootstrap.
5. Repository interfaces are package-private in api; cross-domain interaction goes
   through public query/service classes.
6. Repository behavior contracts live in repository-test; both in-memory and rdms
   adapters implement them.
7. Rest-api modules (`naturalist-rest-api`, every `<domain>-rest-api`) are the naturalist app's JSON API
   (ADR-030 D4). Their controllers carry `@RestApi` and answer a `ReadModel` from a public query or command:
   never a repository, a `@DomainService` class or a Dbo, never a console class or JTE. Nothing but the app
   depends on them, and no `<domain>-rest-api` depends on `naturalist-rest-api`. Only `com.naturalist.restapi`
   uses springdoc. `RestApiBoundaryComplianceTest` (management-console) enforces all of it; rule 1 does not
   cover a `<domain>-rest-api`.

Package-private visibility is the primary enforcement; ArchUnit tests may verify at build time.

## Sub-contexts

Within a module, `package-private` = internal to sub-context, `public` = crosses
boundary. Per-domain `CLAUDE.md` files show each domain's sub-context layout.

## Non-negotiables

- **Typed identifiers.** Never raw `String`, `Long`, or `UUID` as an entity reference
  across any boundary. `NamedEntity` records carry a concrete `EntityName` subclass;
  `Entity` records carry a concrete `EntityId` subclass. Cross-`NamedEntity` references
  are by `EntityName`; `Entity` records are referenced cross-domain by their typed
  `EntityId` (any domain may hold one, ADR-022 amended 2026-12-14: `ZoneId`), never by a raw `UUID`.
- **UUIDv7 only.** `EntityId.isValid()` enforces version 7. Do not call
  `UUID.randomUUID()` in domain or adapter code — use the kernel's generator.
- **Records for NamedEntity/Entity/Aggregate/ReadModel/Criteria/Request/DomainEvent/ValueObject.**
  `BehavioralCollection` is a `final class` (see [ADR-011](docs/adr/ADR-011-behavioral-collections.md)). Record
  rules in [`domains/CLAUDE.md`](domains/CLAUDE.md).
- **Observations and Events are immutable** — records or final fields, no setters,
  equality by value. This is a domain invariant for `Entity` records and is documented
  in each event/observation domain's own `CLAUDE.md`; it is no longer encoded in a
  separate kernel subtype.
- **Every third-party version lives in the root `pom.xml` `<properties>` — and nowhere else.**
  Sub-aggregators (`kernels/`, `adapters/`, `tooling/`) declare no `<properties>` block of
  their own, and leaf poms reference `${...}` only. A version literal outside the root pom is
  a defect: it drifts, and it makes "what are we on?" unanswerable without a repo-wide grep.
  Check with:

  ```bash
  grep -rn "<version>" --include=pom.xml . | grep -v 1.0.0-SNAPSHOT | grep -v '\${'
  ```

  This must return nothing outside the root pom. Two corollaries. First, when a library is
  managed by `spring-boot-dependencies:${spring-boot.version}`, pin the property to *that*
  version rather than the newest release on Maven Central — only some modules import the Boot
  BOM, and matching it keeps both halves of the reactor on one version instead of letting
  nearest-wins resolution pick per-module. Mark those properties `<!-- Boot-managed -->`.
  Second, prefer importing a library's own BOM in root `dependencyManagement` when its
  artifacts version independently (Jackson does: since 2.20 `jackson-annotations` releases on
  its own track, so no single flat property can name the whole set). The one other manifest is
  the client's `apps/naturalist-app/package.json` (ADR-030 D7): every version exact (no `^` or
  `~`), the lockfile committed, installed with `npm ci --ignore-scripts`, and its Node line in
  `.nvmrc` equal to the `Dockerfile`'s `ui-build` image (CI checks it).
- **Never name a credential.** No code, test, config or doc names an API key or other
  credential by vendor or role, and none quotes a vendor key prefix. Secrets are resolved
  through the kernel `com.naturalist.secrets.SecretProvider` under a `SecretName` that does
  not say what it unlocks (the model credential is `model-credential`, read from
  `MODEL_CREDENTIAL` or `<dir>/model-credential`); test values are `not-a-real-secret`. Only
  `com.naturalist.secrets` reads the process environment (ADR-028). The
  `NoNamedCredentials` and `NoSystemGetenv` recipes enforce this for Java; for everything
  else this must return nothing:

  ```bash
  git ls-files -co --exclude-standard -z | xargs -0 grep -nIiE '[a-z0-9]+[-_]api[-_]?key|sk-ant[-]'
  ```

- **No `var`, no star imports.** Every Java variable spells its type out, main and test alike, and
  every import is explicit: the declarations and the import block say what a class uses.
  `EnforceArchitecture` carries both. `NoVar` rewrites a `var` to its inferred type and marks one
  it cannot name (an anonymous class); declare that as the supertype it is used as. OpenRewrite's
  `RemoveUnusedImports` expands a `.*` into the names used, under the project style
  `com.naturalist.Style` (in `naturalist.yml`, active in the root pom), whose fold counts are out
  of reach so nothing folds imports back. JTE templates are not parsed by OpenRewrite and are not
  covered.
- **One format: IntelliJ's.** `EnforceArchitecture` ends with OpenRewrite's `AutoFormat`, under the
  styles the root pom activates: `org.openrewrite.java.IntelliJ` (packaged with rewrite-java), then
  `com.naturalist.Style`, which overrides only the import fold counts. Format with `mvn rewrite:run`;
  the dry run fails on anything else. A recipe test of the composite parses under the same styles
  through `ProjectStyles.parser(...)` (stubs on the classpath, not formatted).
- **Never weaken a test, gate, or enforcement to make code pass — fix the code.** The
  build-time invariants exist to be *satisfied*, not silenced: the N+1 no-fan-out gate
  (`kernels/framework-test` → `com.naturalist.test.query.nofanout`, surfaced as
  `RepeatedSelectException`), ArchUnit rules, and the `com.naturalist.Enforce*` OpenRewrite
  recipes. When one fails it is reporting a real defect in *your* code — fix that. Do NOT
  disable or relax the check, remove a test's `@RegisterExtension`, stop a
  `TestEntitySource` read from recording, delete/soften the failing assertion, or blanket-
  suppress to clear a red build. Suppression (e.g. `@SuppressRepeatedSelect`) is a last resort
  for a *single, genuinely un-satisfiable* case — applied per-site, with a written
  justification, never as a way to make a failing suite green.

## Completeness verification

Before declaring any development task complete, run the architectural-enforcement
gate in addition to `mvn verify`:

```bash
mvn install -DskipTests && mvn rewrite:run
```

Run it without `-q` (quiet mode hides why a run failed), and do not end the command with a
trailing check such as `ls` or `tail`, whose exit code would become the command's status. Then
review `git diff`: keep the fixes it applied, and fix by hand every marker it left (a `/*~~>*/`
or `/*~~(...)~~>*/` comment in the source) — a marker is a finding, never something to commit.
Run `rewrite:run` a second time only when you edited by hand to resolve markers; it is clean
when that run changes nothing.

Never call the Kaname engine (`envelope_build`, `reindex`, any engine read, the
observability reviewer) while a `mvn` run is in progress in that checkout: Maven rewrites
`target/` underneath the index, so the answer is stale or the call fails and gets retried.
Finish every build, then do the engine work.

This runs the `com.naturalist.EnforceArchitecture` OpenRewrite recipes
(`tooling/naturalist-rewrite`) across the whole reactor's source and applies every
pending fix or marks what it cannot fix — the invariants ArchUnit cannot reach repo-wide (e.g. acquire
`TestEntitySource` via `NaturalistDatabase#getNamed`, obtain the test database from a
`@RegisterExtension NaturalistTestExtension` field, never cache a `TestEntitySource`
in a field). It also includes `com.naturalist.EnforceQueryHygiene` (`NoSelectInIteration`,
armed 2026-08-23), which marks a repository/query select invoked inside a loop or a
per-element stream op — the static N+1 backstop to the runtime select-count gate. It also runs `NoSystemGetenv` and `NoNamedCredentials` (ADR-028): only
`com.naturalist.secrets` may read the process environment, and no Java source may name a
credential. Run the credential grep from the non-negotiables alongside it.
`mvn rewrite:dryRun -Drewrite.failOnDryRunResults=true` is the same check as a report that
changes nothing. Design:
[`docs/plans/2026-08-23-naturalist-rewrite-enforcement-design.md`](docs/plans/2026-08-23-naturalist-rewrite-enforcement-design.md).

Then the observability review. Before declaring complete any task that changed `src/main/java`, dispatch the
`observability-reviewer` agent with `checkout: <this checkout's absolute path>` and `base: <ref>`, after your builds have
finished and with no edit in progress: it runs `tooling/observability-review/review.py` on the working tree, uncommitted
work included. Fix every finding under *This change*, and re-dispatch until it reports `No findings` or only findings you
cannot settle (marked *uncertain*, or needing Pat's decision). When Pat rules on a finding, write the ruling into
`docs/observability-standards.md` **before** re-dispatching: the agent knows only that file, so a ruling left in the
conversation comes back as the same finding. Tell Pat only the findings you could not settle, and the *Existing code*
counts. Never fix existing code in the same task: Pat reviews it separately, in chunks, and a small change must stay a
small diff. Pat runs the same review on any PR, branch, or path of existing code with
`/observability-review [PR# | branch | path]`.
