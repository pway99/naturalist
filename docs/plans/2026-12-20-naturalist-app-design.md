# The naturalist app: a Svelte client beside the console

Status: design, approved (2026-12-20). Decisions in
[ADR-030](../adr/ADR-030-naturalist-app-static-client.md) (Accepted). Slice 1 is built
([plan](2026-12-20-naturalist-app-slice-1-plan.md)); nothing else here is.

Written in a chat session from a walk through the running console and a read of this repo at
`803a599`. It is a brief for a fresh code session: read ADR-030, then this, then propose a plan for
slice 1 before writing code. Where this document says "open", do not pick an answer; ask Pat.

## Why

Pat's two reasons, in his words:

1. A more polished UI "forces the console and presentation apps from embedding logic".
2. "My kids are asking for something more interactive."

And the shape he settled on: the polished, interactive UI is **the naturalists app**; the management
console becomes **the admin portal**. Both live in this repo and deploy in the same image.

## How it works today

- `apps/management-console` is the one web deployment. It composes per-domain `*-console`
  libraries, each contributing controllers and JTE templates; the app gathers the templates at build
  time and compiles them into the jar (`apps/CLAUDE.md`, "Templates in the packaged jar").
- Static assets are the app's own: `htmx.min.js`, `pico.min.css`, `naturalist.css` and a handful of
  page scripts (`relationship-graph.js`, `zone-network.js`, `photo-view.js`, and others).
- One JSON route already feeds a script: `GET /graph?focus=<domain>/<slug>`, drawn by
  `relationship-graph.js` on the home page.
- Photos are served at `/photos/{id}` and `/photos/{id}/tile` to whoever may see them.
- Security is Spring Security with the app's own accounts and a form login. `/`, `/graph`, the
  organism pages, `/identify` (GET) and `/photos/**` (GET) are public; member writes, `/identify`
  (POST) and the admin surface have their own matchers (`SecurityConfiguration`).
- The response policy is `connect-src 'self'; form-action 'self'; frame-ancestors 'none'`. There is
  deliberately no `default-src` or `script-src` yet.
- Production sits behind a Cloudflare Tunnel (ADR-027). The app container has no route out except
  the allowlist proxy (ADR-029).
- The image is built by the root `Dockerfile` (`build` stage on Maven, then `db-init` and `app` on
  the pinned Temurin JRE). `image.yml` builds both targets and probes the egress allowlist; `ci.yml`
  runs Maven only.

## Goals

1. A naturalist-facing client that reaches the domain only through a JSON API.
2. The interaction the mockups show: a relationship web that responds, a photo card, the orders
   page, a key walked step by step.
3. One repo, one image, one origin, no new production runtime.
4. The console keeps working unchanged while the client grows.

Not goals: redesigning the domain, replacing the admin surface, a public API for third parties,
offline use, a native app.

## The mockups

Four screens were drawn on a design canvas and checked in a browser. Stills are in
[`assets/2026-12-20-naturalist-app/`](assets/2026-12-20-naturalist-app/). **They are visual targets,
not source.** The canvas files are written in the canvas's own component format; do not port their
markup. Build the screens in Svelte from the stills and the behaviour below.

| Still | Screen | Behaviour a still cannot show |
|---|---|---|
| `home.jpg` | Home, "Follow the thread" | Clicking a node selects it: its links animate, and the side card swaps to that organism or compound with the relationship in words. Four depth pills re-word the focus entry. Not-catalogued nodes are dashed and still selectable. The same links are available as a plain list. |
| `insect-card.jpg` | A species card (Pipevine Swallowtail) | Thumbnails switch the large photo, which sits on a blurred copy of itself so a portrait photo is never cropped. Depth pills switch the description. Life-stage pills (egg, larva, pupa, adult) switch the defence note. |
| `insect-orders.jpg` | Insect orders | A three-way switch shows the lineage as evolutionary lineage, field-guide clades or Linnaean ranks, stepping in box by box. Picking an order fills the spotlight card. A filter dims orders by metamorphosis. |
| `identify.jpg` | Identify, phone width | A dichotomous key as one question per screen with back and restart, ending on a result with "Add to my journal". |

Caveats on the mockups, so nothing in them is mistaken for a decision:

- The copy for the order "clues", the life-stage notes and three common names (Mantodea, Odonata,
  Orthoptera have none in the catalog) was written for the mockup. Real text comes from the API.
- The depth pills are labelled Wonder / Relationships / How it works / Science on the home mockup
  and Preschool / Elementary / Secondary / University on the card, as the console labels them in
  those two places today. One vocabulary should win; that is a product question for Pat (Q5).
- The order silhouettes are placeholder shapes.
- The mockups load two web fonts from a font host. The app must bundle its fonts (ADR-030 D8).
- All motion stops under the reduced-motion setting. Keep that.
- Text and control contrast was checked on the mockups; keep to 4.5:1 for text.

## Design

### Layout

```
apps/
  naturalist-app/
    CLAUDE.md               — conventions (runes only, view state only, generated types)
    package.json            — exact versions, no ranges
    package-lock.json
    vite.config.ts          — SvelteKit 3's config: static adapter, SPA fallback, base path
    src/
      lib/api/              — generated types and a thin fetch wrapper; nothing else calls fetch
      lib/components/
      routes/
```

The client lives in `apps/` because that is where Pat looks for the things people use (2026-12-20).
It was first built in a top-level `ui/` tree, since it has no `main` and is not deployed on its own.
It is the one `apps/` member that is not a Maven module: `apps/pom.xml` does not list it.

### Serving and routing

Phase one, beside the console (ADR-030 D9):

| Path | Served by | Notes |
|---|---|---|
| `/app/**` | the client's static files | Unknown paths under `/app/` answer with the client's `index.html`, so a deep link survives a refresh. |
| `/api/v1/**` | JSON controllers | New. |
| everything else | the console, as today | No existing URL changes. |

The prefix names (`/app`, `/api/v1`) are proposals (Q3).

- The client's build output is copied into the image at a fixed directory and served by a resource
  handler registered for the client's prefix only (`addResourceHandlers` in the app's
  `WebConfiguration`), from a `file:` location. Do not set `spring.web.resources.static-locations`:
  it replaces Spring's defaults, drops `classpath:/static/`, and with it the console's `/css`, `/js`
  and `/images`.
- The security chain opens the prefix: `GET` on the client's prefix is `permitAll`. Without that
  matcher the prefix falls through to `anyRequest().authenticated()` and an anonymous visitor is sent
  to `/login` before the client loads. The client's own screens decide what a visitor sees; the API
  decides what a visitor may read.
- Cache headers: hashed asset files are immutable and cached for a year; `index.html` is never
  cached. Cloudflare then serves the assets from its edge.
- The deep-link fallback must be narrow: only `GET`, only under the client's prefix, only for
  requests that are not asset files. It must never answer for `/api/**` or a console path, or a
  missing API route would return HTML with a 200.

### The API

- Read routes first. Each returns a `ReadModel` (or a `BehavioralCollection` of them) that a public
  query on a `*-api` already provides, or a new one added there. If a card needs data from three
  domains, the composition is a query or read model on the Java side, not three fetches stitched in
  the browser.
- Errors use one JSON problem shape for every route. The console's HTML error page must not answer
  an API request.
- That includes the security chain's own answers. Under form login an anonymous request to a
  protected route is redirected to `/login`, and a refused one gets the default 403 page; both are
  HTML. Under the API prefix the chain answers instead with `401` or `403` in the problem shape: an
  authentication entry point and an access-denied handler scoped to the API prefix
  (`defaultAuthenticationEntryPointFor` with a path matcher, and the same for the denied handler),
  so the console's redirect to `/login` is unchanged everywhere else. A refusal there is still
  counted under its rule, as `ObservedAccessDeniedHandler` counts the console's. Lands with the
  first API route (slice 2), and is tested there.
- Identifiers cross as the typed names and ids' string forms. No database key appears in a payload.
- Observability rules apply to the new controllers as to any other (`docs/observability-standards.md`).

### Types

The Java side produces an OpenAPI document; the client generates its types from it (ADR-030 D5).
The proposal in Q2 keeps the two builds independent: the document is a committed file that a Java
test proves current, and the client's build reads the file.

### Build and CI

- `Dockerfile`: a `ui-build` stage on a pinned Node image runs `npm ci --ignore-scripts` and the
  static build. The `app` stage copies its output. `db-init` is unaffected.
- The `ui-build` stage copies only `apps/naturalist-app/`, manifest and lockfile first, so the npm
  install layer is cached across source changes.
- The Maven `build` stage copies the context without the client (`COPY --exclude=apps/naturalist-app`),
  so a client change does not rebuild the jar.
- `.dockerignore` already excludes `docs`; add the client's `node_modules` and build output.
- `ci.yml`: a `ui` job (install, type-check, lint, unit tests, build). It does not need Maven.
- `image.yml`: add `apps/naturalist-app/**` to its paths. Add a check that the built image answers the client's
  index at its prefix and falls back on a deep link, in the spirit of `PackagedJarIT`.
- `dependabot.yml`: an `npm` entry for `apps/naturalist-app`, grouped.
- The build host needs the npm registry. The app container does not: ADR-029's allowlist is
  unchanged, and no proxy entry is added.

### Content Security Policy

The response policy has no `script-src` today, so the client runs under it unchanged. A SvelteKit
SPA build writes one inline bootstrap script into `index.html`. When the client gets a stricter
policy of its own (`script-src 'self'` and no `'unsafe-inline'`), that script needs its hash in the
policy, or SvelteKit's `csp` option to emit one. The stricter policy is not part of slice 1; it is
recorded so nobody adds `'unsafe-inline'` to make it work.

### Development

- Run the Spring app on 8080 as today. Run the client's dev server with a proxy for `/api`,
  `/photos` and the login routes to 8080. Hot reload without rebuilding a jar.
- The client's unit tests run against recorded API fixtures. End-to-end tests against the real
  stack are a later decision.

### Enforcement

Two rules to add as build-time checks when the first JSON controller lands, in the house style
(ArchUnit or an `Enforce*` recipe, never a comment):

1. A `<domain>-rest-api` module depends on `*-api` surfaces and kernels by the same DAG rules as a
   `*-console` module, and never on a `*-console` module. A console module never depends on a
   `<domain>-rest-api` module, and no `<domain>-api` or `*-core` does either.
2. On the client side, `fetch` is called only inside `src/lib/api/`, and API types are imported
   only from the generated file. A lint rule in the client's own toolchain carries this.

## Open questions for Pat

- **Q1. Where do JSON controllers live?** *Decided (Pat, 2026-12-20):* each domain gains a
  `<domain>-rest-api` module beside its `*-console`, holding the Open Host contract between the
  domain and the client: its JSON routes, and the payloads and problem shape the client is generated
  from. It is a contribution library composed by the app, as a `*-console` is, with no `main`, and
  it keeps JTE off the API's classpath, which makes rule 1 above a module-level fact. A domain gains
  one only when the client first needs a route of it; each one adds a line to the DAG block in the
  root `CLAUDE.md`. The name ends in `-api` like the domain's `<domain>-api`, which is a different
  thing (the in-process surface): the DAG rules name `<domain>-rest-api` in full wherever they mean
  it, and rule 1 of the root `CLAUDE.md` ("api modules depend only on ...") does not cover it.
  *Added (Pat, 2026-12-20, slice 2):* `apps/naturalist-rest-api` composes the `<domain>-rest-api`
  modules. It holds the routes no domain owns and the API-wide pieces, never composition logic
  (ADR-030 D4, amended).
- **Q2. How is the OpenAPI document produced?** Options: (a) a library that derives it from the
  controllers, written to a committed file by a test in the app, with the test failing when the
  file is stale; (b) the same library serving it at runtime only, fetched by the client build from
  a running app; (c) a hand-kept document. Recommendation: (a). (b) couples the Node stage to a
  running JVM and a database. (c) drifts. Whichever library is chosen is an adapter-side
  dependency and its version goes in the root pom. It is never a dependency of a `*-api` or
  `*-core`: the app, or the JSON controller modules of Q1, carry it, and no annotation of its goes
  on a `ReadModel`.
  *Decided (Pat, 2026-12-20):* (a), with springdoc-openapi 3.x (3.3.0 is built on Boot 4.2.0), the
  webmvc API starter only, in the app only. The document is committed in the client's tree and a test
  in the app fails when it is stale; production serves no `/v3/api-docs`. The client generates its
  types with openapi-typescript (not committed) and calls through openapi-fetch. Details in the
  [slice 2 plan](2026-12-20-naturalist-app-slice-2-plan.md).
- **Q3. Path prefixes.** `/app` and `/api/v1`, or other names. Neither collides with a console route
  today. *Decided (Pat, 2026-12-20):* the console keeps every route it has until the swap (D9). Its
  naturalist-facing pages (the journal, zones, `/identify`, the organism pages, sign-in) are in use
  and are retired as the client replaces them, not moved ahead of time. At the swap, what remains,
  curation and operations, moves under `/admin`, which already holds the admin surface and its
  `hasRole("ADMIN")` matcher. Not `/management`: in this app that word is the actuator's
  (`management.server.port`), a private port that is not the admin portal.
  *Decided (Pat, 2026-12-20):* `/app` for the client and `/api/v1` for the API.
- **Q7. How the admin portal is closed off, at the swap.** Options: (a) `/admin/**` behind Cloudflare
  Access on the edge that exists (ADR-027), with the app's own `ROLE_ADMIN` check kept behind it;
  (b) the admin portal on a private port the tunnel does not reach, like the actuator's. (b) keeps the
  surface off the internet entirely, but a Spring Boot child context on its own port exists only for
  the actuator, so it means a second connector and a filter that refuses routes by port, or a second
  deployment; a browser sends the session cookie to every port of a host, so the port separates no
  sessions; and an admin needs a private way in. Decided in the swap's ADR amendment, not before.
- **Q4. Does the app keep one Spring Boot deployment name?** `management-console` will be serving
  the naturalist app. Renaming the module is churn; not renaming leaves a misleading name. Not
  needed for slice 1.
- **Q5. One vocabulary for the four reading depths** in the client. *Decided (Pat, 2026-12-20):*
  Wonder / Relationships / How it works / Science everywhere in the client, each pill hinting its age
  range (under 6, 6 to 11, 12 to 18, 18 and up). The JSON keeps `Description`'s field names
  (`preschool` ... `university`), and the console keeps its labels until its pages retire.
- **Q6. Sign-in inside the client.** Reuse the console's `/login` page and return to the client, or
  build a sign-in screen in the client. The first is nearly free and keeps Turnstile and the login
  limiters exactly as they are. Recommendation: reuse it until the swap.

## Slices

One concern per PR (ADR-019). Each slice is shippable and leaves the console untouched.

1. **Skeleton.** The client's tree with one static screen; the `ui-build` stage; the static location, the
   narrow fallback and cache headers; the `ui` CI job; the image check; Dependabot. No API yet.
   Done when the built image serves the screen at the client's prefix and every existing test passes.
2. **Home, from the route that exists.** The relationship web on `GET /graph`, as in `home.jpg`.
   This needs no new Java beyond describing `/graph` in the OpenAPI document, so it proves type
   generation end to end. Decide Q2 first.
3. **First new read: the species card.** The card's read model and its route in `insects-rest-api` (Q1), then
   the screen in `insect-card.jpg`: photos from `/photos/{id}`, depths, life stages.
   Planned and built in [the slice 3 plan](2026-12-20-naturalist-app-slice-3-plan.md).
4. **Insect orders.** The lineage in three views and the orders list, as in `insect-orders.jpg`.
   Planned and built in [the slice 4 plan](2026-12-20-naturalist-app-slice-4-plan.md).
5. **The key as a game.** Depends on the couplet model being available through an api.
6. **First write.** Adding a sighting or a photo from the client. Decides the CSRF mechanism (D8)
   and proves a limiter on an API route.
7. **The swap** (D9), when Pat says the client covers enough. Its own ADR amendment: the client
   takes `/`, the console's remaining pages move under `/admin` (Q3), and Q7 is decided.

When slice 1 lands, add to the root `CLAUDE.md` module layout an entry for the client and a pointer to
its `CLAUDE.md`, amend its non-negotiable "Every third-party version lives in the root `pom.xml`"
to name the second manifest and its exact-version rule (ADR-030 D7), and move ADR-030 to Accepted.
Not before: those files describe what exists.

## Things said in the chat that this repo contradicts

Recorded because the chat advice was given before the repo was read.

- The chat assumed a Caddy reverse proxy and a hosted identity provider. The repo has neither:
  the edge is a Cloudflare Tunnel and accounts are the app's own. Nothing in this design uses Caddy
  or an external identity provider.
- The chat suggested packaging the client into Spring Boot's static resources. D6 serves it from a
  directory beside the jar instead, to keep the jar's resource rules and `PackagedJarIT` intact.
- The chat proposed the client at `/` from the start. D9 introduces it under a prefix first,
  because the console owns `/` and many paths beneath it today.
