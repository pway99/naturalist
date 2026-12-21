# The naturalist app, slice 2: Home, from the route that exists

Status: approved (2026-12-20), with decision 1 revised by Pat the same day (the API is composed in
`apps/naturalist-rest-api`); every decision below is made. Built (2026-12-20), not yet committed;
see "As built" at the end for where the build departs from this text. Design:
[`2026-12-20-naturalist-app-design.md`](2026-12-20-naturalist-app-design.md); decisions:
[ADR-030](../adr/ADR-030-naturalist-app-static-client.md) (Accepted); the slice before:
[slice 1](2026-12-20-naturalist-app-slice-1-plan.md) (built).

The client lives at `apps/naturalist-app/` (Pat, 2026-12-20), moved from `ui/naturalist-app/`; it is still not
a Maven module, and its conventions are in `apps/naturalist-app/CLAUDE.md`. The `ui-build` stage and the `ui`
CI job keep their names. This plan is written against the new path.

## What the design's one line leaves out

The design says slice 2 "needs no new Java beyond describing `/graph`". Reading the code says otherwise:

- **`GET /graph` is the console's route, not an API route.** It is
  `apps/management-console/.../console/graph/GraphController`, outside `/api/v1`, and its payload is shared
  with the console's home page (`home.jte`, `relationship-graph.js`). Describing it as it stands would put a
  console route into the client's contract.
- **Its payload holds presentation rules the client may not copy (D3) and that D4 wants behind a query.**
  `GraphView` is built in the app, not by a query, and decides things: `kindName` (kind to words),
  `naturalKind` (an uncatalogued entry's colour, and whether it can be the focus), `readable(slug)` (an
  uncatalogued entry's label), `inheritedLabel` (whose genus or family a link comes from), and `url`, a
  console page.
- **The graph model lives in a kernel.** `RelationshipGraph`, `Neighbourhood` (a `ReadModel`), `GraphNode`,
  `NodeSummary`, `Relation` and `EntityRefLinker` are in `kernels/catalog`. No domain owns the graph, so no
  `<domain>-rest-api` is its obvious home (decision 1).
- **The zone overlay reaches into two domains.** `ZoneScopedGraphQuery` reads `JournalQuery` (ecology) and
  `ZoneQuery` (zone) and the request's signed-in naturalist. A kernel cannot depend on either, so the overlay
  cannot follow the graph down into the kernel.
- **The depth pills need Q5** (decision 3), and **types need Q2** (decision 2).
- **This is the first `/api/v1` route,** so the problem shape and the API-scoped `401`/`403` land here
  (design, "The API").

## Goal

`/app/` shows the relationship web of `home.jpg`, drawn from a new `GET /api/v1/graph`, with types
generated from an OpenAPI document the Java side proves current. The console's `/graph` and home page answer
exactly as today, from the same query.

Done when:

- `/app/` draws the featured focus's web; selecting a node swaps the side card; a focusable node can become
  the focus, and `/app/?focus=<domain>/<slug>` survives a refresh and the back button;
- the four depth pills re-word the side card; the same links are listed as plain text; nothing moves under
  reduced motion;
- `GET /api/v1/graph` answers anonymous callers; a malformed or unknown focus is a `404` in the problem shape;
- an anonymous call to a protected `/api/v1/**` path is a `401` problem, a refused one a `403` problem,
  never a redirect to `/login` or an HTML page, and the console's redirect to `/login` is unchanged;
- the committed OpenAPI document is current (a Java test fails when it is not), and the client's types come
  from it alone;
- `GET /graph` and `/` answer byte-for-byte the JSON and page they answer today (their existing tests,
  assertions unchanged);
- every existing test passes, the enforcement gate is clean, and the new ArchUnit rule holds.

## Scope

### In

- **The web.** A radial SVG layout: the focus in the centre, its neighbours on a ring, ordered by kind then
  label so the drawing is stable. No layout library: the neighbourhood is one hop, and a ring is what the
  mockup draws. Nodes coloured by kind; not-catalogued nodes dashed and still selectable (the payload's
  `known`). Links dashed; the selected node's links animate.
- **Selecting and refocusing.** Clicking or pressing Enter on a node selects it (view state). The side card
  then shows that node, and the relationship to the focus in words: the link's `label`, its `why` at the
  current depth, and "inherited from <genus>" when the payload says so. A focusable node shows a "Follow this
  thread" button that makes it the focus: a new fetch and a client URL change (`?focus=`), so a refresh and
  back work. Every node is a focusable SVG element with a name; arrow keys are not in this slice.
- **The side card.** Kind chip, label, scientific name, the description at the current depth, and "Open the
  full page" to the payload's page link (a console page until the client has one; decision 4). An unknown
  node shows "Not catalogued yet" in the card instead of a description.
- **The depth pills.** Four pills, one per `Description` level, labelled by decision 3. The default is the
  second level, as the console's home page has it. Kept in view state only; remembering it across visits is
  not in this slice.
- **The legend**, from the kinds present in the payload (with the payload's kind words, not a client table).
- **The plain list.** "The same links, as a list" (a `<details>` under the web): each link as text, the
  focus's links first. It is the screen-reader path, so the web's SVG says where the list is.
- **Reduced motion.** Svelte's `prefersReducedMotion` (from `svelte/motion`) switches off the link animation
  and the refocus tween; the layout jumps instead.
- **The first bundled fonts.** A display serif and a text sans as npm font packages (exact versions, open
  font licences), imported in the root layout; nothing from a font host (D8). The two faces are the
  implementer's pick at the newest releases, named in the PR.
- **A minimal header:** the app's name and a link back to the console's `/`.

### Deferred, and where it goes

| Mockup part | Why not now | Goes with |
|---|---|---|
| Search in the header | A second API (catalog search) | its own slice |
| The nav bar (Identify, Garden, ...) | Those screens are the console's until the client has them | each screen's slice |
| "From our journal" in the card | A journal read, member-only, ecology | the first journal slice |
| "Add an observation" | A write (CSRF for a script client, D8) | slice 6 |
| "Where to next?" cards | Content and destinations the client does not have | after slices 3–5 |
| The user chip ("Patrick") | Sign-in in the client (Q6) | Q6 |
| The zone overlay (`?zone=`) | Reaches ecology and zone; needs the signed-in viewer | the first zone slice |
| Arrow-key navigation of the web | Not needed for the list fallback to be complete | later polish |

## Where the route lives (decision 1, revised)

**`apps/naturalist-rest-api`** (Pat, 2026-12-20): the API's composition layer, and in this slice its first
routes. It is to the client what the `*-console` modules together are to the console: a backend for this one
frontend, contributing beans to the one deployable.

- **A Maven module, a library.** Listed in `apps/pom.xml`, with no `main`. `apps/management-console` depends on
  it and stays the composition root: `main`, the security chain, the session, the image. Its
  `scanBasePackages = "com.naturalist"` already picks the new packages up.
- **One deployable** (ADR-030 D1, D8): the client, the API and the console share one origin and one session,
  so the console's `/login` signs the client in, no CORS is configured, and the client and the API it was
  generated from always ship together. The module boundary keeps a later split possible without needing one.
- **Dependencies point one way:** `management-console → naturalist-rest-api → <domain>-rest-api → <domain>-api`.
  `naturalist-rest-api` depends on every `<domain>-rest-api` (none exists yet) and on the apis and kernels its
  own cross-domain routes read. No `<domain>-rest-api` depends on `naturalist-rest-api`; what they all share
  sits below them (the `@RestApi` marker in `kernels/framework`).
- **What it holds:**
  - the cross-domain routes no domain owns; in this slice the graph, in package `com.naturalist.catalog`, the
    kernel's own (decision 8), so it can use the kernel's package-private members;
  - the API-wide pieces every rest-api route shares, in package `com.naturalist.restapi`: the problem advice,
    the problem writer the security chain uses, the `/api/**` fallback, the OpenAPI customizer, and the
    golden-file test of the OpenAPI document;
  - the springdoc dependency (decision 2).
- **What it does not hold:** composition logic. A cross-domain answer is composed by a Java query (here the
  kernel's `GraphQuery`) and the controller returns that query's read model (D4). The ArchUnit rules below
  guard it, since a module that can see every domain invites logic to settle in its controllers.
- **What stays in the app:** the security chain (`SecurityConfiguration`, `ObservedAccessDeniedHandler`), which
  uses the problem writer from `com.naturalist.restapi` for the API's `401` and `403`.

Its classpath has no JTE and no `*-console`, so "the API never renders a template" and "the OpenAPI document
describes no console route" are facts of the module, not only rules.

Dependencies in this slice: `catalog`, `framework`, `field-notes`, `spring-web`,
`spring-webmvc`, `spring-context`, `jakarta.servlet-api` (provided), `springdoc-openapi-starter-webmvc-api`;
`spring-boot-starter-test` in tests.

Two things this bends: `apps/CLAUDE.md`'s placement rule says an `apps/` member has a `main` and is run by
somebody, which `naturalist-rest-api` is not yet (decision 6, decided); and ADR-030 D4 says every JSON
controller lives in a `<domain>-rest-api`, which the graph's controller does not.

## The path (decision 4)

`GET /api/v1/graph?focus=<domain>/<slug>`.

- `focus` absent: the featured focus (today `insects/battus-philenor`, `GraphFocus.DEFAULT`). Which entry
  the home page opens on is the server's call, not the client's (D3).
- `focus` malformed (the `GraphFocus` shape or length) or naming nothing: `404` problem.
- No `zone` parameter in this slice.
- `GET` only; `permitAll` in the security chain, like `/graph`.

A query parameter rather than `/api/v1/graph/{domain}/{slug}` keeps the one focus spelling the console,
`GraphFocus` and the client's own URL (`/app/?focus=`) already share.

## The read model, and one query behind both routes (D4)

Move the decisions out of the app's `GraphView` into the catalog kernel, behind a query, so the API answers
a kernel `ReadModel` and the console wraps the same one.

In `kernels/catalog` (new):

- **`RelationshipView`**, a `ReadModel`: `focus` (`domain/slug`), `nodes`, `links`. Its nested `Node`
  and `Link` are `ValueObject`s with exactly the fields and names `GraphView.Node` and `GraphView.Link` carry
  today, minus the zone counts, plus `kindLabel` on a node (today's `kindName`, so the client and the legend
  never map kinds to words). Invariants: the focus is the first node; every link's ends are nodes.
- **`GraphQuery`**, a public query (no `@DomainService`; wired in `CatalogConfiguration` as
  `RelationshipGraph` is): `Optional<RelationshipView> around(String focus)` and `RelationshipView
  featured()`. It holds what is today in `GraphFocus.resolve`, `GraphView.of`, `nodeOf`, `naturalKind`,
  `readable` and `inheritedLabel`, and the same observations, at the same levels. It takes the composite
  `EntityRefLinker` for `url` (decision 4).
- **`GraphFocus`** moves from the app into the kernel with it (its shape check and the default are the
  query's to own); the app's users import it from there.

Rather than adding these fields to `GraphNode`/`NodeSummary`: those records are the providers' contract with
the kernel (`InsectsRelations`, `PlantsRelations`, `ChemistryRelations`, `ZoneNetworkController`), and a
record arity change ripples through all of them.

`naturalKind` (which domains' uncatalogued entries are focusable, and their kind) becomes data each provider
gives: `EntityRelations` gains a default method `@Nullable String naturalKind()` returning `null`,
overridden by the three organism and compound providers. The kernel no longer names `"plants"`,
`"insects"` or `"chemistry"`.

In `apps/management-console`:

- `GraphView` keeps its JSON shape and becomes the overlay wrapper: `GraphView.of(RelationshipView)` copies
  the nodes and links (`kindLabel` dropped with `@JsonIgnore` or not copied, so the console JSON is
  unchanged), and `ZoneScopedGraphQuery` lays the zone counts over it as today.
- `GraphController` and `HomeController` call `GraphQuery` instead of `RelationshipGraph` plus `GraphView.of`.
  `home.jte` keeps reading `GraphView.kindName`, which delegates to the kernel's one table.

In `apps/naturalist-rest-api`, package `com.naturalist.catalog` (the kernel's package, decision 8):

- **`GraphRestController`**, `GET /api/v1/graph`: reads `focus`, observes the refusal of a malformed one at
  INFO as `GraphController` does, calls `GraphQuery`, and returns the `RelationshipView` itself. No new
  shape is assembled in the controller (D4). A refusal throws a `ResponseStatusException(NOT_FOUND)` that
  `ApiProblems` turns into the problem shape.

## The problem shape, and the scoped 401 and 403

One shape for every `/api/v1` answer that is not a success: Spring's `ProblemDetail` (RFC 9457), as
`application/problem+json`, with `type`, `title`, `status`, `detail` and `instance`. No extension members
in this slice. `detail` never carries a stack trace, an exception message or the caller's input.

In `apps/naturalist-rest-api`, package `com.naturalist.restapi`:

- **`ApiProblems`**, a `@RestControllerAdvice(annotations = RestApi.class)`. `@RestApi` is a plain marker
  annotation, with no Spring in it, in `kernels/framework` beside `@DomainService`
  (`com.naturalist.infrastructure.RestApi`), which every rest-api controller carries; the console's
  `@RestController`s (`/graph` is one) do not, so the advice cannot reach them. A `basePackages` list cannot
  say "every `*.rest` package", which is why a marker. It maps `ResponseStatusException` to its status, a type
  conversion or missing parameter to `400`, and anything else to `500` after `noticeError` (observability
  standards: every exception noticed). It never applies to a console controller, so the console's HTML error
  page is untouched.
- **`ApiFallbackController`**, `@RequestMapping("/api/**")`: a signed-in caller's unknown API path is a
  `404` problem, not Boot's `/error` JSON or a static-resource 404. Specific mappings win over it by pattern
  specificity.
- **`ProblemResponses`**: writes a `ProblemDetail` to a servlet response, for answers given outside MVC (the
  security chain's).

In `apps/management-console`:

- **Security** (`SecurityConfiguration`), with an `apiPaths` matcher for `/api/**`:
  - `exceptionHandling.defaultAuthenticationEntryPointFor(problemEntryPoint, apiPaths)`: `401` problem
    through `ProblemResponses`,
    observed as a refusal (`authenticated`, INFO: an anonymous caller is an expected refusal, not a defect).
  - `exceptionHandling.defaultAccessDeniedHandlerFor(problemDeniedHandler, apiPaths)`. The counting in
    `ObservedAccessDeniedHandler` is reused, not copied: it gains a constructor taking the delegate that
    writes the answer (Spring's default for the console, `ProblemResponses` for the API), so a refusal is
    counted under its rule either way.
  - `GET /api/v1/graph` `permitAll`, beside `/graph`.
  - The registration order is proved by test, not assumed: form login registers its own entry point, and the
    API's must win for `/api/**` whatever the `Accept` header says.

## OpenAPI and the client's types (decision 2)

Recommendation, Q2 option (a), with **springdoc-openapi 3.3.0**:

- Checked on Maven Central today: `springdoc-openapi` 3.3.0 is the newest release, and its parent is
  `spring-boot-starter-parent` **4.2.0**, the reactor's Boot version. The 3.x line is springdoc's Boot 4 line
  (2.8.x, which the earlier search found, is the Boot 3 line and does not run on Framework 7).
- The dependency is `springdoc-openapi-starter-webmvc-api` (no Swagger UI), on `apps/naturalist-rest-api`
  only (the app has it through that module), its version a `springdoc-openapi.version` property in the root
  pom. No `<domain>-rest-api`, no `*-api` and no kernel depends on it, and no springdoc or Swagger annotation
  goes on a `ReadModel` or a controller in this slice: what a controller cannot say for itself (the problem
  responses, the `401`/`403`) an `OpenApiCustomizer` bean in `com.naturalist.restapi` adds to every
  `/api/v1` operation.
- `springdoc.paths-to-match=/api/v1/**`, so no console route is described. `springdoc.api-docs.enabled=false`
  in the app's configuration, so production serves no `/v3/api-docs`; the test below switches it on for
  itself.
- **`OpenApiDocumentTest`**, in `apps/naturalist-rest-api` (`@SpringBootTest` on a test configuration that
  composes the module's own beans and a `GraphQuery` over test providers, api-docs on), fetches the document,
  writes it with sorted keys and two-space indent, and compares it to the committed
  `apps/naturalist-app/openapi/naturalist-api.json`. It fails when they differ and names the command that
  rewrites the file (`-Dnaturalist.openapi.write=true`, a golden-master switch the test reads; CI never sets
  it). The file sits under `apps/naturalist-app/` because the `ui-build` stage copies only that directory, and
  the `ui` CI job then needs no Maven.
- **First task of the slice, before anything else is built on it:** a spike that adds the dependency and
  prints the document for `GraphRestController`, to check three things this plan cannot from the outside:
  that springdoc's Jackson line agrees with the app's (the app serializes with Jackson 3, `tools.jackson`,
  while the reactor also manages the Jackson 2 BOM at 2.21.8); that JSpecify `@Nullable` components come
  out as optional and the rest as `required` (if not, a `PropertyCustomizer` in `com.naturalist.restapi`
  reads `@Nullable`);
  and that `Description` and the nested records get stable schema names. If any of the three fails in a way
  a customizer cannot fix, stop and bring it back to Pat.

Alternatives considered:

- **(b) served at runtime and fetched by the client build:** couples the Node stage to a running JVM and a
  database (the design already rejects it).
- **(c) a hand-kept document:** drifts.
- **swagger-core's `ModelConverters` alone, paths written by hand:** no Spring Boot coupling, but the paths
  half is (c) again.
- **`springdoc-openapi-maven-plugin`:** starts the app during `integration-test` to fetch the document, which
  needs the database in every build that wants the file.

Client side:

- `openapi-typescript` **7.13.0** (devDependency) generates `src/lib/api/schema.d.ts` from the committed
  document. The generated file is **not** committed (`.gitignore`); `npm run api` writes it, and `check`,
  `test` and `build` run it first, so it cannot drift from the document.
- `openapi-fetch` **0.17.0** (dependency) is the thin wrapper: `src/lib/api/client.ts` creates the one client
  with base URL `/api/v1`; `src/lib/api/graph.ts` exports `loadGraph(focus?)`, which returns the view or a
  typed problem. Nothing else calls `fetch` (the lint rule from slice 1).
- `src/lib/api/index.ts` re-exports the schema types the screens use under short names (`RelationshipView`,
  `GraphNode`, `Problem`). An ESLint `no-restricted-imports` rule forbids importing `schema.d.ts` from
  outside `src/lib/api/`, and `apps/naturalist-app/CLAUDE.md`'s rule "no API type written by hand" stands as written.

## The dev server

`vite.config.ts` gains `server.proxy` for `/api`, `/photos`, `/login` and `/logout` to
`http://localhost:8080`, without `changeOrigin`, so the session cookie and CSRF checks see one origin.
`apps/naturalist-app/CLAUDE.md`'s Commands section says to start the Spring app first.

## Tests

Java:

- **`kernels/catalog`: `GraphQueryTest`.** The cases `GraphViewTest` covers for the derivations move here
  (an uncatalogued entry's readable label and natural kind, focusable or not, the inherited label from a
  node and from a slug, a broken node or link left out and counted, focus resolution and refusal, the
  featured focus), against hand-built `EntityRelations` providers as `RelationshipGraphTest` uses.
- **`apps/management-console`: `GraphViewTest`, `GraphControllerWebMvcTest`** and the home page's tests stay,
  their JSON assertions unchanged: they are the proof that the console's `/graph` and `/` did not move.
- **`apps/naturalist-rest-api`: `GraphRestControllerWebMvcTest`** (`@WebMvcTest` slice, a real `GraphQuery`
  over test providers): the featured focus, a named focus, the payload's field names, `404` for a malformed
  and an unknown focus.
- **`apps/management-console`: `ApiSecurityTest`** (`@SpringBootTest`, `mock-data`):
  - anonymous `GET /api/v1/graph` is `200` JSON;
  - anonymous `GET /api/v1/anything` is `401`, `application/problem+json`, no `Location`, with
    `Accept: text/html` and with `Accept: application/json`;
  - signed-in `GET /api/v1/anything` is `404` problem;
  - signed-in `POST /api/v1/graph` without a CSRF token is `403` problem, and `csrfTokenValid` is counted;
  - anonymous `GET /journal` still redirects to `/login`; a non-admin `GET /admin/...` still gets the
    console's 403;
  - an exception thrown from a rest-api controller is a `500` problem with no exception text in it, and is
    noticed.
- **`apps/naturalist-rest-api`: `OpenApiDocumentTest`** (above), and an `ApiProblemsWebMvcTest` for the
  `400`, `404` and `500` mappings and the fallback.
- **`RestApiBoundaryComplianceTest`** (enforcement, below).
- `ClientServingTest` and `PackagedJarIT` unchanged and passing.

Client (Vitest, jsdom, recorded fixtures):

- A fixture, `src/lib/api/fixtures/pipevine.ts`, copied once from a real `/api/v1/graph` answer in the
  `mock-data` profile and written as `export const pipevine = {...} satisfies RelationshipView`, so a
  schema change that breaks it fails `npm run check`.
- `RelationshipWeb.test.ts`: every node is drawn, unknown nodes dashed; selecting a node swaps the card;
  "Follow this thread" asks for the new focus.
- `SideCard.test.ts`: each pill shows that level's text; an unknown node shows "Not catalogued yet"; an
  inherited link names its owner.
- `LinkList.test.ts`: every link once, the focus's first.
- `graph.test.ts`: `loadGraph` turns a `404` problem into the not-found state the page shows (a stubbed
  `fetch` inside `src/lib/api/`).
- Reduced motion: with `matchMedia` reporting reduce, no animation class is applied.

No end-to-end test against the real stack in this slice (design, "Development").

## Enforcement rule 1

Recommendation: **an ArchUnit test, `RestApiBoundaryComplianceTest`,** in
`apps/management-console/src/test/java/com/naturalist/console/architecture/`, beside the five compliance
tests there. The app's test classpath holds every module, so one test sees every rest-api and console class.
Rest-api code shares its domain's or kernel's package (decision 8), so the rules cannot find it by package.
A rest-api class is one whose class file comes from a `*-rest-api` module, read from ArchUnit's
`JavaClass.getSource()` location (one `DescribedPredicate`, `fromRestApiModule()`, in the test); the
API-wide pieces are also in `com.naturalist.restapi..`. Console code is `com.naturalist.<x>.console..`.

1. no rest-api class depends on a domain console class, or on `gg.jte..`;
2. no domain console class depends on a rest-api class;
3. no class in a `*-api`, `*-core`, repository or kernel package depends on a rest-api class;
4. no `<domain>-rest-api` class depends on `com.naturalist.restapi..` or on a class of another rest-api module
   (the dependency points one way), and no `naturalist-rest-api` class depends on `com.naturalist.console..`,
   so it stays bootable on its own;
5. no rest-api class depends on a repository, a `@DomainService` class or an rdbms `*Dbo`: a controller calls
   public queries and commands only (D4), which is the guard against logic gathering in
   `naturalist-rest-api`;
6. only `com.naturalist.restapi..` depends on `org.springdoc..` or `io.swagger..`;
7. every `@RestController` whose mappings start with `/api/` carries `@RestApi` and comes from a rest-api module,
   and every `@RestApi` class is one.

The app's own package (`com.naturalist.console..`) is the composition root and is exempt from 1–3, as rule 4
of the root `CLAUDE.md` says. `ApiFallbackController` carries `@RestApi` too, so its `404` comes out in the problem shape and rule 7
has no exception.

Why not an `Enforce*` recipe: these are dependencies between modules, which ArchUnit already checks in this
repo, and the recipes are for source shapes within a file. Why not the enforcer plugin's
`bannedDependencies`: a pom edge nobody uses at class level does no harm, and one that is used ArchUnit
catches; the pom-level fact can follow if Pat wants it.

The root `CLAUDE.md` gains, in this slice: `naturalist-rest-api` in the module layout under `apps/`; in the DAG
block `naturalist-rest-api → catalog, framework, field-notes, spring-web, spring-webmvc, spring-context,
springdoc (and, as they arrive, every <domain>-rest-api and the apis its cross-domain routes read)` and
`management-console → naturalist-rest-api`; and the rest-api rules in the Rules list, with a pointer to the
ArchUnit test.

## Tasks

One PR (ADR-019), in this order; each leaves the build green.

1. **springdoc spike** (above), in a bare `apps/naturalist-rest-api` with only the graph route: dependency,
   property, the three checks. Stop and report if one fails.
2. **Kernel read model and query.** `RelationshipView`, `GraphQuery`, `GraphFocus` moved,
   `EntityRelations.naturalKind()` and its three overrides; `GraphQueryTest`.
3. **Console on the query.** `GraphController`, `HomeController`, `GraphView`, `ZoneScopedGraphQuery` and
   `CatalogConfiguration` moved onto `GraphQuery`; the console's tests green with assertions unchanged.
4. **`apps/naturalist-rest-api`.** `@RestApi` in `kernels/framework`; the module in `apps/pom.xml`, the app's
   dependency on it; `GraphRestController`, `ApiProblems`, `ApiFallbackController`, `ProblemResponses`; their
   slice tests.
5. **The app's security.** The scoped entry point and denied handler through `ProblemResponses`,
   `ObservedAccessDeniedHandler`'s delegate, the `permitAll`; `ApiSecurityTest`.
6. **The document.** `OpenApiCustomizer`, `OpenApiDocumentTest`, the committed
   `apps/naturalist-app/openapi/naturalist-api.json`.
7. **Enforcement.** `RestApiBoundaryComplianceTest`; root `CLAUDE.md` lines.
8. **The client.** `openapi-typescript`, `openapi-fetch`, the font packages (exact versions, newest on the
   day); `npm run api`; `src/lib/api/` client, `graph.ts`, `index.ts`, the import rule; the proxy; the home
   route (`RelationshipWeb`, `SideCard`, `DepthPills`, `Legend`, `LinkList`); the fixture and tests;
   `apps/naturalist-app/CLAUDE.md` (generated types now real, the proxy, `npm run api`); the `src/lib/api/README.md`.
9. **Docs as the slice lands.** This plan's status and as-built notes; the design's slice 2 line and its Q1
   paragraph (the composition layer); ADR-030's D4 amendment (decision 7) and D5 naming springdoc;
   `apps/CLAUDE.md`'s placement rule (decision 6); `docs/plans/README.md` rows.

## Verification before the PR

- `cd apps/naturalist-app && npm ci --ignore-scripts && npm run check && npm run lint && npm test && npm run build`.
- The kernel changed, so the full reactor: `mvn verify` from the root, in this worktree with
  `-Dmaven.repo.local=<worktree>/temp/m2` on every install.
- `mvn install -DskipTests && mvn rewrite:run`, without `-q`; review the diff; fix every marker by hand.
- The credential grep and the version grep from the root `CLAUDE.md` (springdoc's version only in the root
  pom; npm versions exact).
- `docker build --target app .`; then by hand against the running image or `spring-boot:run` plus
  `npm run dev`: the web draws, a refocus survives a refresh, reduced motion stops the animation, `/graph`
  and `/` look as before, and `curl -i /api/v1/anything` answers `401` problem.
- The observability reviewer is on hold: not dispatched. The Observer checks are written anyway.

## Decisions (Pat, 2026-12-20)

Decisions 2–5 were accepted as recommended; read each "Recommendation" as the decision. Q2 and Q5 are
recorded as decided in the design. Decision 1 was revised by Pat, and decisions 6–8 decided.

1. **Where the graph's API route lives.** *Revised (Pat, 2026-12-20):* in `apps/naturalist-rest-api`, the
   API's composition layer, which the app depends on (section "Where the route lives"). First proposed as
   `kernels/catalog-rest-api`, withdrawn: no kernel carries Spring web, and an HTTP route is an inbound
   adapter, not a kernel.
2. **Q2, the OpenAPI document.** Recommendation: option (a) with springdoc-openapi 3.3.0 (built on Boot
   4.2.0), webmvc API starter only, in `apps/naturalist-rest-api` only, document committed under
   `apps/naturalist-app/openapi/`, a golden-file test in `naturalist-rest-api`, api-docs off in production, types generated (not committed) by
   openapi-typescript 7.13.0, calls through openapi-fetch 0.17.0. Subject to the spike in task 1.
3. **Q5, the depth vocabulary.** Recommendation: **Wonder / Relationships / How it works / Science** in the
   client everywhere, with the age range as each pill's hint text ("under 6", "6 to 11", "12 to 18", "18
   and up"). They name what each level gives the reader, as `Description`'s own conventions do, and a child
   will pick "Wonder" sooner than "Preschool". The JSON keeps `Description`'s field names
   (`preschool` ... `university`); the console keeps its labels until its pages retire.
4. **`/api/v1`, and what the payload links to.** Confirm `/api/v1` as the API prefix (Q3 left it a
   proposal) and `GET /api/v1/graph?focus=`. Recommendation: confirm both. And: the payload's `url` is the
   console page until the client has a page for that entry. Recommendation: keep it (one field, the same
   linker the console uses, replaced entry by entry as client pages land), rather than have the client build
   console URLs itself, which would be a copy of the linkers' rules.
5. **The zone overlay.** Recommendation: out of this slice (it reaches ecology and zone, and needs the
   signed-in viewer). With decision 1 it has a home when it comes: `naturalist-rest-api` may depend on
   `ecology-api` and `zone-api`, though the overlay's composition then moves out of the app's
   `ZoneScopedGraphQuery` into a query on the Java side first (D4).
6. **`apps/CLAUDE.md`'s placement rule.** *Decided (Pat, 2026-12-20):* `naturalist-rest-api` stays in
   `apps/`, where it is intuitive to find, and because it is a deployment in waiting: adding a Spring Boot
   application class makes it a bootable jar of its own. `apps/CLAUDE.md` records it beside `naturalist-app`
   as an exception to the placement rule, with that reason. To keep the door open, nothing in it may assume
   the console: it never depends on `management-console` (ArchUnit), and what a standalone API would need
   and does not have yet (its own security chain and session handling) is listed there, not built.
7. **ADR-030 D4.** *Decided (Pat, 2026-12-20): accepted as recommended.* It says every JSON controller
   lives in a `<domain>-rest-api`. Amend
   it to add `naturalist-rest-api`, which composes the `<domain>-rest-api` modules, holds the routes no domain
   owns and the API-wide pieces, and never holds composition logic; Q1's paragraph in the design gains the
   same sentence.
8. **The graph's package.** *Decided (Pat, 2026-12-20):* `com.naturalist.catalog`, the catalog kernel's
   own package, so the REST classes can rely on its package-private members. The package is split across two
   jars, as `com.naturalist.insects` already is between `insects-api` and `insects-core`; the reactor has no
   `module-info.java`, so the classpath allows it. Two consequences, both in the plan: the ArchUnit rules find
   rest-api classes by the module they come from, not by package; and a `<domain>-rest-api` will follow the
   same pattern, sharing its domain's package. Package-private reach is not a way around D4: a controller
   still answers a read model from a public query, and rule 5 of the ArchUnit test still holds.

## Not in this slice

- The zone overlay, search, the journal panel, any write, sign-in in the client (Q6), and the other deferred
  parts in the table above.
- A stricter CSP for the client.
- Retiring the console's `/graph` or its home page: they stay until the swap (D9, Q3).

## As built (2026-12-20)

Where the build departs from the plan above, or settles something it left open:

- **The read model is three top-level records**, `RelationshipView`, `RelationshipNode` and
  `RelationshipLink`, not records nested in one. springdoc names a nested record by its simple name
  (`Node`, `View`), so nested names would collide as more routes arrive.
- **A domain names its natural kind on `DomainId`** (`naturalKind()`, default null; insects, plants and
  chemistry override it). `EntityRelations` was the first idea. `DomainId` needs no change to any
  provider's signature, and the kernel still names no domain.
- **`RecordNullability`**, a swagger `ModelConverter` in `com.naturalist.restapi`, marks every record
  component `required` and makes one whose type carries JSpecify `@Nullable` nullable (`["string",
  "null"]`, or `oneOf` a `$ref` and `null`). springdoc on its own wrote no `required` list.
- **The document is a springdoc group**, `naturalist`, limited to `/api/v1/**` in Java
  (`OpenApiConfiguration`), not through a `springdoc.paths-to-match` property, so the module carries its
  own scope. The test reads `/v3/api-docs/naturalist`. The problem schema is Spring's `ProblemDetail`,
  which springdoc already describes from `ApiProblems`; every operation also gets a `default` problem
  response.
- **A problem from a route that `produces` JSON** sets `application/problem+json` itself
  (`Problems.answer`), since Spring would otherwise label it plain JSON.
- **The 401 entry point is spelled out** (`SecurityConfiguration.entryPoint`): `/api/**` gets the problem,
  everything else the login redirect form login gave. With `defaultAuthenticationEntryPointFor` Spring
  makes the first registered entry point the default, which would answer a console request that does
  not ask for HTML with the API's 401.
- **`POST /api/v1/graph` (signed in, with CSRF) is a `404` problem**, not a `405`: the `/api/**` fallback
  answers every method. It is still a problem, never an HTML page.
- **The route tests are `@SpringBootTest`** on a test application in `naturalist-rest-api`
  (`ApiTestApplication`, a small swallowtail-and-pipevine graph), not `@WebMvcTest` slices. The module has
  no Boot application class, and the slice would not pick up the problem advice and the fallback without
  one. `ApiProblemsTest` covers the 400 and 500 mappings with a hidden probe route.
- **`RestApiBoundaryComplianceTest`** finds rest-api classes by the module their class file comes from, as
  planned. Its rule for `<domain>-rest-api` modules allows an empty match until the first one exists.
- **The client:**
  - `Follow this thread` is a link to `?focus=`, not a button, so the page's `load` runs again and a
    refresh and the back button keep the focus.
  - `openapi-typescript` 7.13.0 lists TypeScript 5 as its peer, and no release lists 6. `package.json`
    `overrides` points it at the project's TypeScript 6, and the generated types pass `svelte-check`.
  - The fonts are Fraunces and Source Sans 3 (`@fontsource-variable`, 5.3.2, OFL).
  - The fixture is a recorded `/api/v1/graph?focus=plants/aristolochia-californica`. It has no
    uncatalogued node and no inherited link, so `fixtures/variants.ts` adds one of each, typed with
    `satisfies` like the recording.
  - Svelte reads `prefersReducedMotion` once, when `svelte/motion` loads. The reduced-motion test is
    therefore a file of its own that answers `matchMedia` before any import.
