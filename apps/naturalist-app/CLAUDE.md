# naturalist-app

The naturalists' app (ADR-030): a browser client of the system. It lives in `apps/` because that is
where the things people use are found, but it is **not a Maven module**: `apps/pom.xml` does not list
it, and `mvn` never builds or needs it. The `Dockerfile`'s `ui-build` stage builds it, and
`management-console` serves the output under `/app` (`apps/CLAUDE.md`, "The naturalist app beside
the jar").

Design and slices: [`docs/plans/2026-12-20-naturalist-app-design.md`](../../docs/plans/2026-12-20-naturalist-app-design.md).

## Stack

SvelteKit 3 with `@sveltejs/adapter-static` (SPA, `fallback: 'index.html'`, `paths.base: '/app'`),
Svelte 5, TypeScript strict, Vite, ESLint, Vitest. SvelteKit 3 is configured in `vite.config.ts`;
there is no `svelte.config.js`. Modules under `src/lib/` are imported as `#lib/...` (package
subpath imports); the `$lib` alias is deprecated.

## Rules

- **Runes only.** `$state`, `$derived`, `$effect`, `$props`. No stores as component state, no `$:`,
  no `export let`. `compilerOptions.runes` is on, so the legacy syntax does not compile.
- **View state only (ADR-030 D3).** What is selected, which step is showing, how far an animation
  has run. Anything that decides something about an organism, a sighting, an identification or an
  account is a call to the API. No copy of a domain rule, however small.
- **One door to the API.** `fetch` is called only inside `src/lib/api/` (ESLint
  `no-restricted-globals`). API types come only from `src/lib/api/schema.d.ts`, which `npm run api`
  generates from `openapi/naturalist-api.json`; none is written by hand, and screens read them through
  `#lib/api/index.ts` (ESLint `no-restricted-imports`). The document is written by a Java test,
  `OpenApiDocumentTest` in `apps/naturalist-rest-api`, which fails when it is stale; rewrite it with
  `mvn -pl apps/naturalist-rest-api test -Dtest=OpenApiDocumentTest -Dnaturalist.openapi.write=true`.
  The generated file is not committed: `check`, `lint`, `test`, `build` and `dev` regenerate it first.
- **Fixtures are recorded, not invented.** A test's API answer is a real one recorded once
  (`src/lib/api/fixtures/`), typed with `satisfies`, so a schema change breaks it at `npm run check`.
- **Versions (ADR-030 D7).** Every dependency in `package.json` is an exact version (`.npmrc` has
  `save-exact=true`), and `package-lock.json` is committed. Install with `npm ci --ignore-scripts`.
  A new version is taken only once it has been out a week (`min-release-age` in `.npmrc`, `cooldown` in
  `.github/dependabot.yml`), because malicious releases are usually caught within days. Dependabot's
  security updates do not wait; to take one by hand sooner, pass `--min-release-age=0` for that install.
  `overrides` lets `openapi-typescript` 7.13.0, whose peer range stops at TypeScript 5, use the
  project's TypeScript; drop it when a release widens the range.
  The Node line is pinned in `.nvmrc` and, by full version, in the `Dockerfile`; keep the two equal.
- **Nothing from a third-party host.** Fonts, scripts and images are bundled. The fonts are
  Fraunces (display) and Source Sans 3 (text), from `@fontsource-variable` packages under the OFL,
  imported in the root layout.
- **3Dmol.js comes from the Spring app.** A compound's 3D model (`MoleculeModel.svelte`) is drawn by the copy the
  console already ships, `/js/vendor/3dmol/3Dmol-min.js`: same origin, one version, loaded with the first model.
- **Imports name their file.** `#lib/...` is a package subpath import, so it carries the extension:
  `#lib/api/index.ts`, `#lib/web.ts`, `#lib/components/home/Home.svelte`.
- **Links the API hands over.** A `url` under `/app/` is a page of this client and opens in place
  (`#lib/web.ts` reads its route back, then `resolve`); any other is a console page, a full page load with
  `rel="external"`. Which entries the client has a page for is the API's call (`AppRefLinker`), never the client's.
- **Motion stops under `prefers-reduced-motion`.** Text contrast at least 4.5:1.

## Commands

In `apps/naturalist-app/`:

```bash
npm ci --ignore-scripts
```

```bash
npm run check && npm run lint && npm test && npm run build
```

`npm run dev` serves the client on Vite's port and proxies `/api`, `/photos`, `/chemistry`, `/js`, `/login` and `/logout`
to the Spring app on 8080, so start that first (`spring-boot:run` in `apps/management-console`).
