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
  `no-restricted-globals`). From slice 2, API types come only from the file generated from the
  OpenAPI document; none is written by hand.
- **Versions (ADR-030 D7).** Every dependency in `package.json` is an exact version (`.npmrc` has
  `save-exact=true`), and `package-lock.json` is committed. Install with `npm ci --ignore-scripts`.
  The Node line is pinned in `.nvmrc` and, by full version, in the `Dockerfile`; keep the two equal.
- **Nothing from a third-party host.** Fonts, scripts and images are bundled.
- **Motion stops under `prefers-reduced-motion`.** Text contrast at least 4.5:1.

## Commands

In `apps/naturalist-app/`:

```bash
npm ci --ignore-scripts
```

```bash
npm run check && npm run lint && npm test && npm run build
```

`npm run dev` serves the client on Vite's port. Proxying `/api`, `/photos` and the login routes to
the Spring app on 8080 arrives with the first API call (slice 2).
