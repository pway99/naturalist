# Apps

Composition-root deployment artifacts. An `apps/` member is the executable
the system actually deploys — a Spring Boot fat jar today, possibly a
plain `main()`-based daemon tomorrow. The tree exists so the codebase has
an unambiguous home for executables, separate from the kernels that
support them and the per-domain `*-console` libraries that contribute UI
fragments to a deployment.

## Placement rule

A module belongs in `apps/` when **all** of the following are true:

1. It declares a `main` (or a Spring Boot equivalent that the build
   packages as an executable jar / native image / container image).
2. It composes the system. It is the only module shape allowed to know
   about every domain it deploys, and the only module shape allowed to
   import an `adapters/` member.
3. It is a deployment artifact in its own right — somebody runs it. A
   library that happens to contribute templates, beans, or static assets
   is not an app.

**One exception: `naturalist-app/` is not a Maven module.** It is the
naturalists' browser client (ADR-030), and it lives here because this is
where the things people use are found (Pat, 2026-12-20). It meets none of
the three rules above: it has no `main`, it reaches the system only
through the JSON API, and it ships inside `management-console`'s image. It
has its own toolchain (Node, npm), is not listed in `apps/pom.xml`, and
neither `mvn` nor the reactor's rules (DAG, root `pom.xml` versions,
`EnforceArchitecture`) reach it: its conventions are in
`naturalist-app/CLAUDE.md`, and the `Dockerfile`'s `ui-build` stage and the
`ui` CI job build it.

**A second exception: `naturalist-rest-api/` has no `main` yet.** It is the
naturalist app's JSON API (ADR-030 D4, amended), a library that
`management-console` depends on (Pat, 2026-12-20). It stays here because
this is where it is intuitive to find, and because it is a deployment in
waiting: a Spring Boot application class makes it a bootable jar of its
own. To keep that door open, nothing in it assumes the console: it never
depends on `management-console` or a `*-console` (`RestApiBoundaryComplianceTest`).
A standalone API would still need what the app gives it today, and is not
built: its own security chain (the `/api/**` 401 and 403, `permitAll` for
public reads), session handling and the `Catalog` and `GraphQuery` beans.

## What does NOT belong here

- **Per-domain `*-console` libraries.** `domains/<d>/<d>-console/` is a
  contribution library — it ships JTE templates, a per-domain
  `EntityRefLinker`, and any UI helper the management console
  composites. It has no `main`. It stays under `domains/`.
- **Adapters.** A module wrapping a vendor library to satisfy a kernel
  or `*-api` port belongs in `adapters/` (ADR-024). Adapters never have
  a `main`.
- **Kernels.** Cross-cutting infrastructure with light dependencies stays
  in `kernels/`. An app that wants kernel infrastructure depends on the
  kernel; the kernel never depends on the app.
- **Domain modules.** A domain's `*-api`, `*-core`, `*-repository-test`,
  and `*-repository-rdms` modules stay under `domains/`. They are
  consumed by an app, not located inside it.

## Members

- `naturalist-app/` — **not a Maven module** (see the exception above). The
  naturalists' SvelteKit static client, served by `management-console` under
  `/app`; see "The naturalist app beside the jar" below.
- `naturalist-rest-api/` — library, **no `main` yet** (see the second
  exception above). The JSON API under `/api/v1`: the graph route
  (`com.naturalist.catalog.GraphRestController`, whose `AppGraphQuery` links an entry, by the catalog
  kernel's `AppLinks`, to the app's page for it when a domain rest-api's `AppRefLinker` names one, and to the
  console page otherwise; where a sighting of the entry is recorded comes from the journal's `SightingLinker`, for the
  console's graph too), every `<domain>-rest-api` it composes (`insects-rest-api` and `clues-rest-api` so far), the problem shape
  (`com.naturalist.restapi`), and the OpenAPI document and the client's TypeScript types, which
  `OpenApiDocumentTest` writes to `naturalist-app/openapi/naturalist-api.json` and
  `naturalist-app/src/lib/api/schema.ts` (`-Dnaturalist.openapi.write=true`) and fails on when either is stale. The
  running app serves no document (`springdoc.api-docs.enabled: false`).
- `management-console/` — Spring Boot fat jar. Domain catalog UI for
  insects, plants, chemistry. Composes every active domain plus the
  catalog kernel, the spring-runtime adapter, and the
  resilience-resilience4j adapter.
- `eol-importer/` — plain `main()` jar (`jar-with-dependencies`), run by hand. Streams an EOL
  Dynamic Hierarchy archive (a local `.zip` or extracted directory; it downloads nothing) into
  `<schema>_next`, checks its structure, writes `temp/eol-import/<version>-report.md`, then
  `promote` / `rollback` / `drop-previous` swap the schemas by rename. Connection settings as
  `DeploymentDbInitializer` takes them (`naturalist.db.url`, `naturalist.db.username`, the
  `database-credential` file in `naturalist.secrets.directory`). Its IT runs on the standing test
  database in scratch schemas `eol_it_<random>` that it always drops. After `promote` or `rollback`, press
  Refresh tree of life on `/admin/catalog` (or restart the app) so the running app rebuilds its tree. Design:
  `docs/plans/2026-12-08-eol-dynamic-hierarchy-design.md`.
  The `traits` family (`traits load|promote|rollback|drop-previous`, package `traits`, default schema
  `eol_traits`) does the same for EOL TraitBank: `load` reads the CSV set the Neo4j export writes
  (`src/main/neo4j/README.md`; columns by header name), checks the archive's md5 and `source.txt` against
  `--md5`, streams every file through `COPY` into `UNLOGGED` staging, resolves ids by join, stores each
  text once (by `md5(text)`, then the text), counts every rejected row by reason through the Observer, and
  writes `temp/eol-import/traits-<snapshot>-report.md`. Unknown terms are added label-less and unknown
  resources get a placeholder, both counted. Its IT (`EolTraitsImporterIT`) loads `traits-fixture/`
  (built by `src/test/python/build_trait_fixture.py` from the test sample) into scratch schemas
  `eol_traits_it_<random>` and compares it column by column with the seeded `eol_traits`. Runbook:
  `docs/runbooks/local-stack.md`, "Loading a TraitBank release". Design:
  `docs/plans/2026-12-09-eol-traits-design.md`.

Future members anticipated by the runtime architecture refactor plan
(`docs/plans/runtime-architecture-refactor.md`):
a sync daemon, an importer, a scheduled-task runner, a field-guide API.
Each future app is a new module under `apps/` with its own composition.

## Dependency rules

- An app depends on every domain it composes (`*-api` and `*-core`
  modules), the kernels it uses (`framework`, `framework-test`,
  `field-notes`, `taxonomy`, `catalog`, `catalog-rdbms`), and the
  adapters it wires (`adapters/spring-runtime/`,
  `adapters/resilience-resilience4j/`, future infrastructure adapters).
- Apps do **not** depend on apps. Each app is a standalone deployment.
  The one edge is `management-console → naturalist-rest-api`, a library
  until it gains a `main` (the second exception above); nothing depends on
  `management-console`.
  Code shared between two apps lives in a kernel or an adapter, not in
  another app.
- Adapters do not depend on apps. The dependency direction is one-way:
  apps → adapters → kernels.
- An app's composition root (`@Configuration` classes, the `main`
  class, runtime-strategy registrations) is the only place that wires
  named resilience strategies and registers `DomainServiceScan`.
  Domain modules contribute the parts;
  the app composes them.

## Composition pattern

Apps follow the same shape as `apps/management-console/`:

1. **`@Import(DomainServiceScan.class)`** on a configuration class
   activates the marker-based bean discovery (ADR-025). Every
   `@DomainService`-annotated class on the classpath is registered.
2. **A single `Catalog` bean**: `catalog-rdbms`'s `RdbmsCatalog`, found by
   the scan and constructed from the injected mapper,
   `List<DomainId>`, `List<CatalogContribution>`,
   `List<EntityReferences<?>>`, and `Resilience` (ADR-023).
3. **`ResilienceConfiguration`** registers each named
   `ResilienceConfig` and exposes the assembled `Resilience` bean
   sourced from `Resilience4jResilience` (ADR-026).
4. **App-specific configuration** (controllers, security, view
   templates, scheduled jobs) lives in the app's own packages.

A new app reusing this composition copies the pattern, not the
configuration class. Each app owns its own composition root.

## Client identity behind a proxy

Per-client controls (the `auth.login.client` / `auth.register.client` limiters, any later
per-address limiter) key on `ClientKey.of(request)`, which is `getRemoteAddr()` and nothing
else. The app never reads `CF-Connecting-IP`, `X-Forwarded-For` or `Forwarded` itself: a header
any client can send is not an identity, and only the container knows which peer sent it.
Decisions in [ADR-027](../docs/adr/ADR-027-cloudflare-edge-and-abuse-protection.md) D3/D4.

- **The container rewrites the address, for trusted peers only.** `management-console`'s
  `application.yml` sets `server.request.header.forwarded.strategy: web-server` and
  `server.tomcat.remoteip.remote-ip-header: CF-Connecting-IP` (plus `protocol-header:
  X-Forwarded-Proto`). Tomcat's `RemoteIpValve` then rewrites `getRemoteAddr()` and the scheme,
  but only when the TCP peer matches `internal-proxies`. That is left at Boot's default
  (loopback, RFC 1918, CGNAT, link-local), because the Cloudflare Tunnel connector is local
  and is the only peer the origin has.
- **Never `framework`.** `ForwardedHeaderFilter` has no trusted-proxy list, so every client
  could choose its own rate-limit key.
- **Fronted without a tunnel?** Then `internal-proxies` must become Cloudflare's published
  ranges. Without that, every request keys to the proxy's address and a per-client ceiling
  becomes a global lockout. This is also why the client-address config ships before, or with,
  any `ClientKey`-keyed limiter.
- **IPv6 keys on the /64.** One subscriber holds a whole /64 and can rotate inside it for free,
  so `ClientKey` maps an IPv6 address to its /64 prefix. IPv4 is used as is.
- **The address is PII.** Observed decisions never carry it as a metric tag (unbounded
  cardinality, ADR-017), and no limiter logs it: a per-client rejection is recorded by the
  observer's `withinClientRate` count and nowhere else.
- **Tests.** `ForwardedClientAddressTest` and `UntrustedPeerForwardedHeadersTest` boot the app
  on a real port, since MockMvc never passes through the valve. The test `application.yml`
  replaces the main one wholesale, so it repeats the `server` block. Keep the two in step.

## Templates in the packaged jar

`management-console` gathers every console module's `src/main/jte` into one directory at build
time, compiles it with `jte-maven-plugin`, and packages the classes. The packaged jar renders only
those classes: a fat jar has no plain classpath for runtime compilation, and no source tree.
Development mode (`spring-boot:run` and the app's tests) compiles from source instead.

- **A new console module** needs a line in the POM's `gather-templates` execution.
  `PackagedJarIT` fails if a template is missing from the jar, or if two modules share a template
  path, since the copy overwrites silently. Its source-side count covers this checkout only: a directory
  below the root holding its own `.git` (a worktree under `.claude/worktrees/`, a clone in `temp/`) is skipped.
- **`PackagedJarIT` is the only test of the artifact itself.** It runs `java -jar` from outside the
  source tree and needs the standing test database. Everything else here runs on a plain classpath
  and cannot see a jar that starts cleanly and then fails to render.

## The naturalist app beside the jar

The naturalists' app (`naturalist-app/`, ADR-030) is static files, served by `management-console`
under `/app` from the directory `naturalist.client.root` names (`com.naturalist.console.client`). The
`Dockerfile` builds them in its `ui-build` stage and copies them to `/opt/naturalist/client`, with
`NATURALIST_CLIENT_ROOT` pointing there. They are never packaged into the fat jar.

- **Unset, there is no client.** Development and the app's tests run without one; `/app` is a 404.
- **Two handlers, nothing else.** `/app/_app/immutable/**` is SvelteKit's hashed files, cached for a year;
  everything else under `/app` is `no-cache`, and a path whose last segment has no extension answers
  `index.html`, so a deep link survives a refresh. Spring's default static locations are untouched: never
  set `spring.web.resources.static-locations`, which would drop the console's `/css`, `/js` and `/images`.
- **Public.** `GET /app/**` is `permitAll`; what a visitor may read is the API's decision.
- **Tests.** `ClientServingTest` on a real port; `PackagedJarIT` serves a client directory from the jar.

## Resource discipline

The deployment artifact ships only the app's own resources under
`BOOT-INF/classes/` (Spring Boot) — `application.yml`, static assets,
the app's own JTE templates. Library jars carry their own resources
under `BOOT-INF/lib/`. After packaging, `unzip -l` on the fat jar
should show the app's `application*.yml` only once and at the app
level. A `application*.yml` shipping from a library module is a defect.

The runtime architecture refactor plan's M4 captures the discipline:
*"the fat jar's `BOOT-INF/classes/` contains only the app's own
resources; library jars sit independently in `BOOT-INF/lib/` with
unique filenames."*
