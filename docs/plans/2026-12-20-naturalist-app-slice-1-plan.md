# The naturalist app, slice 1: the skeleton

Status: built (2026-12-20), approved by Pat. Design:
[`2026-12-20-naturalist-app-design.md`](2026-12-20-naturalist-app-design.md); decisions:
[ADR-030](../adr/ADR-030-naturalist-app-static-client.md) (Accepted).

As built, where it differs from the plan below:

- **The client lives in `apps/naturalist-app/`,** not `ui/naturalist-app/` (moved by Pat's ruling after
  the slice merged). Read `ui/` below as `apps/`; `ui/CLAUDE.md` is now `apps/naturalist-app/CLAUDE.md`.

- **Node 26, not 24.** Node 26 has been the active LTS line since October 2026; 24 is in maintenance.
  `.nvmrc` and the `Dockerfile` pin 26.15.1, and the `ui` CI job fails when the two differ.
- **SvelteKit 3.** Configured in `vite.config.ts` (no `svelte.config.js`), and `src/lib/` is imported as
  `#lib/...` through package subpath imports, since the `$lib` alias is deprecated. TypeScript 6.0, the
  newest release both Kit and typescript-eslint accept.
- **The serving code is its own class,** `com.naturalist.console.client.ClientConfiguration`, not part of
  `WebConfiguration`. `/app/` itself is a forward to `/app/index.html`: a resource handler refuses an empty
  path before any resolver runs. The resource chain runs without its cache, which has no bound.

## Goal

The image serves one static Svelte screen at `/app/`, to anyone, from files built in the image.
Nothing else changes: no API, no domain code, no `<domain>-rest-api` module, no existing URL.

Done when:

- `docker build --target app .` produces an image in which `/opt/naturalist/client/index.html` exists;
- the packaged jar, given that directory, answers `/app/` and a deep link under it with the client's
  `index.html`, and a missing asset with a 404;
- a visitor who is not signed in reaches `/app/` without being sent to `/login`;
- every existing test passes, the console's `/css`, `/js` and `/images` still serve, and the
  enforcement gate is clean;
- the new `ui` CI job runs green.

## Assumed, for Pat to confirm before code

- **Q3, the prefixes:** `/app` for the client. `/api/v1` is not used until slice 2, but the
  fallback below already refuses to answer for it.
- **Node 24** (built on 26: see above), the active LTS line, pinned by full version in the `Dockerfile` and in `.nvmrc`. Every
  npm package pinned exact, at the newest release on the day the task runs.
- **The image check (task 5) proves the files landed; `PackagedJarIT` (task 3) proves they are served.**
  The design asked for an HTTP check against the built image. Running the image needs Postgres and
  the `db-init` image, which `image.yml` does not start today; the jar test already has the standing
  database. If Pat wants the HTTP check in `image.yml` itself, it becomes a compose run in that
  workflow, and this plan grows by one task.

## Tasks

One PR. Each task leaves the build green.

### 1. The `ui/` tree

New files only.

- `ui/CLAUDE.md`: runes only (`$state`, `$derived`, `$effect`; no stores as state, no `$:`); the
  client holds view state only (ADR-030 D3); `fetch` only inside `src/lib/api/`; types only from the
  generated file (from slice 2); exact versions, committed lockfile, `npm ci --ignore-scripts`;
  fonts and scripts bundled, nothing from a third-party host; motion stops under reduced motion;
  text contrast 4.5:1.
- `ui/naturalist-app/`: SvelteKit with `@sveltejs/adapter-static`, `fallback: 'index.html'`,
  `paths.base: '/app'`, `ssr = false` and `prerender = false` in the root layout. TypeScript strict.
  `svelte-check`, ESLint (with the `fetch` rule from the design's enforcement section, rule 2,
  already in place: `no-restricted-globals` for `fetch`, lifted for `src/lib/api/**`), Vitest with one
  component test.
- `.npmrc` with `save-exact=true` and `engine-strict=true`; `engines.node` and `.nvmrc` name the
  pinned Node line.
- One screen at `/app/`: the app's name, one line on what is coming, and a link back to the console's
  `/`. System fonts; the first bundled font arrives with the first designed screen (slice 2).
- `.gitignore` entries for `node_modules/`, `build/` and `.svelte-kit/`.

Check: `npm ci --ignore-scripts && npm run check && npm run lint && npm test && npm run build`, and
`build/index.html` plus hashed files under `build/_app/immutable/` exist.

### 2. Serving the client from the app

`apps/management-console` only.

- A property, `naturalist.client.root`, unset by default. Unset, nothing is registered under `/app`
  and the app starts as today (development, every existing test). The image sets it through
  `NATURALIST_CLIENT_ROOT`, as it sets the images root.
- In `WebConfiguration.addResourceHandlers`, two handlers on `file:` locations under that root,
  leaving Spring's default static locations alone (design, "Serving and routing"):
  - `/app/_app/immutable/**`: `Cache-Control: public, max-age=31536000, immutable`; no fallback, so a
    missing hashed file is a 404.
  - `/app/**`: `Cache-Control: no-cache`; a resolver that serves the file when it exists, and
    otherwise answers `index.html` only when the last path segment has no extension. Resource
    handlers answer `GET` and `HEAD` only, so a `POST` under `/app/` never gets the page.
  - `/app` without the slash redirects to `/app/`.
- The fallback is scoped by its handler's pattern, so it cannot answer `/api/**` or a console path;
  the test below proves it.
- `SecurityConfiguration`: `GET` on `/app` and `/app/**` is `permitAll`, with a comment saying why
  (design, "Serving and routing").
- Observer checks where the house rules want them: the root path is checked at construction, and the
  fallback decision (file served, index served, refused) is observed as a decision
  (`docs/observability-standards.md`). The observability reviewer is on hold, so it is not
  dispatched; the checks are written anyway.

Test, `ClientServingTest` (`@SpringBootTest` in the `mock-data` profile, with
`naturalist.client.root` pointing at a directory the test writes under `target/`):

- `/app/` answers `index.html`, `no-cache`, to an anonymous caller;
- `/app/insects/papilio-troilus` answers `index.html`;
- `/app/_app/immutable/x.js` answers the file with the immutable header, and a missing one is a 404;
- `/app/missing.png` is a 404, not the page;
- `POST /app/anything` does not answer the page;
- `/api/v1/anything` does not answer the page;
- `/css/naturalist.css` still serves.

And one test with the property unset: `/app/` is not the page, and the context starts.

### 3. `PackagedJarIT`

Start the jar with `--naturalist.client.root=<temp dir>` holding an `index.html` and one hashed
asset, and add two tests: `/app/` and a deep link answer the index, and the asset carries the
immutable header. This is the one test of serving from the artifact.

### 4. The `Dockerfile`

- A pinned `# syntax=docker/dockerfile:<version>` line, for `COPY --exclude`.
- A `ui-build` stage on `node:<24.x.y>-bookworm-slim`, pinned by full version with a comment like the
  Temurin one: copy `package.json` and `package-lock.json`, `npm ci --ignore-scripts`, copy the rest
  of `ui/naturalist-app/`, `npm run build`.
- The Maven `build` stage copies with `COPY --exclude=ui . .`, so a client change no longer
  invalidates the jar's layer (design, "Build and CI").
- The `app` stage copies the `ui-build` output to `/opt/naturalist/client` and sets
  `ENV NATURALIST_CLIENT_ROOT=/opt/naturalist/client`. `db-init` is unchanged.
- `.dockerignore`: `ui/naturalist-app/node_modules`, `ui/naturalist-app/build`,
  `ui/naturalist-app/.svelte-kit`.

Check: `docker build --target app .` and `--target db-init .` succeed; a second `docker build`
after editing only a `.svelte` file rebuilds `ui-build` and not `build`.

### 5. CI

- `ci.yml`: a `ui` job, no Maven, no Postgres: `actions/setup-node` pinned by commit SHA with the
  tag in a comment, `node-version-file: ui/naturalist-app/.nvmrc`, then install, check, lint, test,
  build, with `working-directory: ui/naturalist-app`.
- `image.yml`: `ui/**` in both `paths` lists, and a step after the app build:
  `docker run --rm --entrypoint test naturalist-app:ci -f /opt/naturalist/client/index.html`.

### 6. Dependabot

- An `npm` entry for `/ui/naturalist-app`, weekly on Monday, one `ui` group for minor and patch.
- Under the `docker` entry, ignore `node` majors: the Node line moves by hand, as the Temurin major
  does. The node image joins the `base-images` group.
- `actions/setup-node` is covered by the existing `github-actions` entry.

### 7. Documentation, as the slice lands (design, end of "Slices")

- Root `CLAUDE.md`: a `ui/` entry in the module layout pointing to `ui/CLAUDE.md`; the version
  non-negotiable amended to name `ui/naturalist-app/package.json` and its exact-version rule.
- `apps/CLAUDE.md`: the client directory beside the jar, `naturalist.client.root`, and that the jar
  carries no client files.
- ADR-030 to Accepted; this plan's and the design's rows in `docs/plans/README.md` updated.

## Verification before the PR

- The `ui` commands of task 1.
- `mvn verify -pl apps/management-console -am`, `PackagedJarIT` included (it needs the standing test
  database).
- `mvn install -DskipTests && mvn rewrite:run`, without `-q`; review the diff, and fix by hand every
  marker it leaves.
- The credential grep from the root `CLAUDE.md`, and the version grep (it must still find nothing
  outside the root pom; `package.json` is the one other manifest, by ADR-030 D7).
- Both `docker build` targets, and the cache check of task 4.

## Not in this slice

- Any `/api/v1` route, any `<domain>-rest-api` module, the problem shape and the API's `401`/`403`
  answers (slice 2).
- OpenAPI and generated types (slice 2, after Q2).
- Where `/graph` moves to for slice 2. It is a cross-domain route in the app's `graph` package today,
  and no single `<domain>-rest-api` owns it; decide with slice 2.
- A stricter CSP for the client (design, "Content Security Policy").
