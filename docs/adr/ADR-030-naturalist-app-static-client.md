# ADR-030: The Naturalist App Is a Static Client of a JSON API; the Console Becomes the Admin Portal

> Design, with the repo survey, mockups, open questions and the slice order:
> [`docs/plans/2026-12-20-naturalist-app-design.md`](../plans/2026-12-20-naturalist-app-design.md)

Status: Accepted (2026-12-20). Slice 1, the skeleton served at `/app`, is built
([plan](../plans/2026-12-20-naturalist-app-slice-1-plan.md)); the rest is not.

Relates to [ADR-004](ADR-004-modular-monolith.md) (the module DAG this must not bend),
[ADR-027](ADR-027-cloudflare-edge-and-abuse-protection.md) and
[ADR-028](ADR-028-secrets-and-model-spend-protection.md) (the edge, the limiters and the spend
ceilings, all of which stay as they are), and [ADR-029](ADR-029-egress-allowlist.md) (the app
container's way out, which this does not widen).

## Context

Every page a naturalist sees today is rendered by the management console: JTE templates and HTMX,
contributed by the per-domain `*-console` libraries and composed in `apps/management-console`. Two
things now pull against that for the naturalist-facing side.

- **Logic drifts into presentation.** A template and its controller sit in the same process as the
  domain, so nothing physical stops a rule from settling there. A client that can reach the domain
  only over HTTP cannot hold one: anything it needs has to exist behind a command or a query first.
- **The audience wants interaction.** The app is for naturalists of every age, and the youngest ones
  ask for something they can play with: a relationship web that responds, a key walked as a game, a
  photo card. That is fine-grained client state and motion, which HTMX is not built for.

The console is still the right tool for curation and operations, where forms and tables are the job.

## Decision

### D1. Two front ends, one deployment

- **The naturalist app** is a browser client. It talks to the system only through a JSON API.
- **The management console** stays JTE and HTMX and becomes the admin portal: curation, review
  queues, `/admin/**`, metrics.
- Both ship in the one `app` image and are served by the one Spring Boot process, on one origin.

### D2. The client is Svelte 5, built to static files

- SvelteKit with the static adapter, in SPA mode. The build output is plain files. **No Node process
  runs in production**, and the runtime image stays JRE only.
- Svelte 5 runes only (`$state`, `$derived`, `$effect`). No Svelte 4 stores-as-state, no legacy
  reactive statements.
- TypeScript, strict.

### D3. The client holds view state only

What is selected, which step of a key is showing, how far an animation has run. Anything that
decides something about an organism, a sighting, an identification or an account is a call to the
API. The client has no copy of a domain rule, however small.

### D4. One door into the domain

JSON controllers and console controllers call the same public commands and queries on the `*-api`
surface. Neither holds logic the other lacks. A JSON controller returns `ReadModel`s; it does not
assemble domain objects into new shapes of its own.

JSON controllers live in a `<domain>-rest-api` module per domain, beside its `*-console` (Pat,
2026-12-20; design, Q1). It holds the Open Host contract between the domain and the client. It is a
contribution library like `*-console`, with no `main`, depends on `*-api` surfaces and kernels as a
`*-console` does, and never on a `*-console`; the DAG gains no edge from one domain's
`<domain>-rest-api` to another's. A domain gains one when the client first needs a route of it.

*Amended (Pat, 2026-12-20, slice 2):* the `<domain>-rest-api` modules are composed by
`apps/naturalist-rest-api`, a library the deployable depends on. It holds the routes no domain owns
(the first is the relationship graph, `GET /api/v1/graph`, in the catalog kernel's package) and the
pieces every route shares (the problem shape, the `/api/**` fallback, the OpenAPI configuration). It
never holds composition logic: a cross-domain answer is composed by a Java query and the controller
returns that query's `ReadModel`. Dependencies point one way, `management-console →
naturalist-rest-api → <domain>-rest-api → <domain>-api`, and no rest-api module depends on a
console. `RestApiBoundaryComplianceTest` (management-console) holds these rules, and every `/api/`
controller carries the `@RestApi` marker (`kernels/framework`).

### D5. The client's types are generated, never written by hand

The API is described by an OpenAPI document produced from the Java side. The client's TypeScript
types are generated from it. A change to a `ReadModel` that breaks the client fails the client's
build in the same PR. *Decided (Pat, 2026-12-20, design Q2):* springdoc-openapi derives the
document from the controllers. A test in `apps/naturalist-rest-api` (`OpenApiDocumentTest`) writes
it to the committed `apps/naturalist-app/openapi/naturalist-api.json` and fails when that file is
stale. The running app serves no document.

*Amended (Pat, 2026-12-29):* no npm package generates the types or makes the calls. The same test
writes them from the document to `apps/naturalist-app/src/lib/api/schema.ts`, which is committed and
fails the build when stale, and `src/lib/api/client.ts` makes the calls with the browser's `fetch`.
`TypeScriptTypes` refuses a schema or a route it does not know instead of guessing, so a new shape is
taught there first. This replaces `openapi-typescript` and `openapi-fetch`, whose author ended all
updates in September 2026. Orval, the strongest maintained generator, was set aside: every npm package
is a supply-chain risk, and three `GET` routes do not earn one.

### D6. Source lives in `apps/naturalist-app/`; Maven does not know about it

- `apps/naturalist-app/` holds the client, with its own `package.json`, lockfile and `CLAUDE.md`.
  It sits in `apps/` because that is where Pat looks for the things people use (2026-12-20; it was
  first built in a top-level `ui/` tree). It is the one `apps/` member that is not a Maven module:
  `apps/pom.xml` does not list it.
- The `Dockerfile` gains a Node build stage. Its output is copied into the `app` image as a
  directory beside the jar and served by a resource handler for the client's prefix alone, leaving
  Spring's default static locations, and so the console's assets, as they are. It is **not** packaged into
  the fat jar, so the jar's resource discipline (`apps/CLAUDE.md`) and `PackagedJarIT` are untouched.
- `mvn verify` neither needs nor runs Node.

### D7. Third-party versions: the rule extends to one more file

The root `pom.xml` remains the only place a Maven version lives. For the client:

- `apps/naturalist-app/package.json` pins every dependency to an exact version (no `^`, no `~`), and
  the lockfile is committed. The image and CI install with `npm ci --ignore-scripts`.
- The Node build image is pinned by full version in the `Dockerfile`, like the Temurin runtime.
- Dependabot gains an `npm` entry for the client, grouped like the others.
- *Added (Pat, 2026-12-29):* a new version waits a week before the client takes it, by Dependabot's
  `cooldown` and by `min-release-age` in `.npmrc`. Security updates do not wait.

### D8. Same origin, same session, same limits

- The client is served from the app's own origin and calls the API there. No CORS configuration is
  added, and `connect-src 'self'` already covers it.
- Sign-in stays the existing session. API reads that are public today stay public; member and admin
  rules are the same matchers. The client's own prefix is public; what a visitor may read is the
  API's decision.
- The security chain never answers an API request with HTML: an unauthenticated or refused API
  call gets `401` or `403` in the API's problem shape, not a redirect to `/login`.
- State-changing API calls carry Spring Security's CSRF token. The mechanism for a script client is
  decided with the first write slice, not before.
- Every limiter and spend ceiling of ADR-027 and ADR-028 applies to an API route exactly as to the
  console route that does the same thing. A new route that spends against the model credential is
  listed with the others before it merges.
- The client loads nothing from a third-party host: fonts and scripts are bundled.

### D9. The client is introduced beside the console, then they trade places

The client first mounts under a path prefix of its own, so no existing URL changes while it grows.
When it covers what a naturalist uses, the client takes `/` and the console pages that remain move
under the admin surface. That swap is its own ADR amendment and its own PR.

## Consequences

- The domain gains a second, physically separate consumer. Rules that only held by discipline in
  templates are now forced through the api surface.
- The build gains a toolchain (Node at build time), a second dependency manifest to keep current,
  and a second test runner.
- A client change and the API it needs ship in one image, so there is no version skew to manage.
- A one-line client change rebuilds the image. At this size that is a minute of CI.
- The console's naturalist-facing pages will be retired over time. Until D9's swap, some screens
  exist twice.

## Rejected alternatives

Recorded so that none of them is reintroduced without a new ADR.

- **Stay with JTE and HTMX for everything.** Rejected for the two reasons in Context. It keeps one
  toolchain, but it is the arrangement that lets logic settle in presentation, and the interaction
  the app now needs would be hand-written script per page (`relationship-graph.js`,
  `zone-network.js` are already that).
- **Svelte components embedded as custom elements inside JTE pages.** A sound way to add one
  interactive widget, and it was the first recommendation. Rejected as the direction because it
  leaves the forcing function out: the page around the widget is still in-process, and the widget
  count would grow until the app was a client anyway, without the boundary.
- **SvelteKit with its Node server (server-side rendering).** Rejected: a second runtime in
  production, a second place for server-side logic to gather, and a second process inside the
  egress boundary of ADR-029.
- **React, as a Vite SPA.** The strongest alternative. Its ecosystem is the largest and coding
  agents write it most reliably. Rejected because motion, transitions and fine-grained state cost
  more code there, the bundle is larger on a phone in the garden, and neither advantage is decisive
  for one maintainer. The agent-fluency risk of Svelte 5 is real and is carried by D2's runes-only
  rule in the client's `CLAUDE.md`.
- **Astro.** Built for content pages with isolated islands. The app needs state shared across a
  screen and through navigation, the islands would be written in Svelte anyway, and its server
  rendering brings back a server tier.
- **Vue, Solid, Angular, Lit, Qwik.** Vue beats Svelte on nothing that matters here. Solid has the
  better reactivity model and a thin ecosystem. Angular is weight meant for large teams. Lit leaves
  motion and state ergonomics to build by hand. Qwik optimizes content-site loading.
- **A separate image, or a separate static host, for the client.** Buys independent client deploys,
  which are not needed, at the price of version skew between client and API, CORS, and a second
  artifact to release.
- **Packaging the client into the fat jar through Maven (a frontend plugin).** Rejected: it makes
  every `mvn` run depend on Node and puts generated files under the jar's resource rules. D6 keeps
  the two builds apart and joins them only in the image.
- **A native mobile app.** Not needed: a browser client can open the camera for field capture.
