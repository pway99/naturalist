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
  `no-restricted-globals`), by `get` in `client.ts`. API types come only from `src/lib/api/schema.ts`; none is
  written by hand, and screens read them through `#lib/api/index.ts` (ESLint `no-restricted-imports`). That file
  and `openapi/naturalist-api.json` are committed, and written by a Java test, `OpenApiDocumentTest` in
  `apps/naturalist-rest-api`, which fails when either is stale; rewrite both with
  `mvn -pl apps/naturalist-rest-api test -Dtest=OpenApiDocumentTest -Dnaturalist.openapi.write=true`.
  A schema or a route of a new shape is refused until `TypeScriptTypes`, beside that test, is taught it.
- **Fixtures are recorded, not invented.** A test's API answer is a real one recorded once
  (`src/lib/api/fixtures/`), typed with `satisfies`, so a schema change breaks it at `npm run check`.
- **Versions (ADR-030 D7).** Every dependency in `package.json` is an exact version (`.npmrc` has
  `save-exact=true`), and `package-lock.json` is committed. Install with `npm ci --ignore-scripts`.
  A new version is taken only once it has been out a week (`min-release-age` in `.npmrc`, `cooldown` in
  `.github/dependabot.yml`), because malicious releases are usually caught within days. Dependabot's
  security updates do not wait; to take one by hand sooner, pass `--min-release-age=0` for that install.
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
- **One palette.** Colours are tokens in `src/lib/app.css`; a component writes none of its own. `palette.test.ts` checks
  that, and holds each text pair to 4.5:1 and each shape and focus ring to 3:1. A new pair of colours gets a row there.
  Each `kind-*` class carries its kind's colours: `--kind-colour`, `--kind-on-panel` for the dark panel, and `--kind-soft`,
  the pastel behind a chip or a card. The focus ring is drawn once, in `app.css`, from `--focus`; `Panel` turns it amber.
- **Shared pieces** are in `src/lib/components/shell/`: `SiteHeader`, `PageHeading`, `Panel` (the dark panel),
  `PillSwitch`, `LevelPicker` and `ConsoleMark` (the ↗ beside a link to a console page). A choice of one from a few is a
  `PillSwitch`: native radios, so the keyboard works by itself. An option's `hint` is a second line. The reading level is the
  one exception, a native `<select>`, because it has to fit the header's bar on a phone.
- **One reading level.** `reading` (`src/lib/reading.svelte.ts`) holds it for every screen and remembers it on the device; a
  screen passes `reading.depth` down as `depth`. Only `LevelPicker`, in the header, sets it.
- **The bar covers the top.** The header is sticky; `--bar-height` (`app.css`) is its height, and `scroll-padding-top` keeps what
  is scrolled or focused clear of it. Something else sticky allows for it too.
- **The web has two shapes.** `FRAMES` in `src/lib/web.ts` holds the canvas, ring and label sizes of `wide` and `tall` (a
  phone). `web.test.ts` checks that no label of the recorded webs meets another label or a node in either; change the
  numbers there and nowhere else.
- **The web re-focuses in place.** A screen gets a web from `webs.around` (`#lib/api/index.ts`), never `loadGraph`: it
  fetches each web once in a tab, and asks again after a refusal or a web that is not `complete`. `routes/+page.svelte` keeps the last web until the next
  one has arrived, so nothing on the screen is drawn anew. Choosing a circle fetches first and moves the address after,
  with `goto(…, { reset: false })`, which keeps scroll and keyboard focus; `move` in `Home.svelte` is the one way. `glide` in `src/lib/web.ts` is the one place
  that says how circles move.
- **Questions are the server's.** `Questions` (`components/explore/`) draws `view.questions` as they come: which, their order and
  their words are decided there, and so is `sightingUrl`, without which "Have you seen one?" is absent. The client's own four-level
  words are in `src/lib/invitations.ts`, approved by Pat. Explore and the species card share these pieces.
- **An absence is a fact only in a complete web.** `isPartial(view)`, from `view.complete`, says when a domain could not answer the server in time. Then nothing is
  called unexplored or uncatalogued in words; `Questions` says that something is missing.
- **The trail is in the browser's history.** Each move passes `state: { trail }` with `persistState: true` (`src/lib/trail.ts`,
  `App.PageState`), so Back, Forward and a refresh keep it right; nothing else stores it.
- **Where a move leaves the reader.** A question or a stop: at the next card's heading (`arrive` in `SideCard`), from another page too
  (`src/lib/arrival.ts`). A circle: in the web, which `Home.svelte` holds still on the screen while the card above it changes height.
- **A link with a move of its own** is a real link with `plainClick` (`src/lib/clicks.ts`): a modifier key still opens a tab, and a double
  click moves once.
- **Order drawings.** `OrderDrawing` (`components/orders/`) draws an insect order by its slug, and a general insect for
  one it has no drawing of. A new order's drawing is an entry in its table.
- **The menu is `src/lib/nav.ts`:** `ENTRIES`, the six in the header, and `MORE`, the rest, each with a line, on the More page.
  When the app gains a screen, its entry goes from `console` to `route` there; a screen under More is also named in More's
  `covers`. A console entry loads as a whole page and is marked ↗. `src/lib/site.ts` holds the site's name and `pageTitle`.
- **An animation never decides whether content can be read.** It may move or emphasise what is already visible; no
  keyframe hides text (`motion.test.ts`). Motion stops under `prefers-reduced-motion`.

## Commands

In `apps/naturalist-app/`:

```bash
npm ci --ignore-scripts
```

```bash
npm run check && npm run lint && npm test && npm run build
```

`npm run dev` serves the client on Vite's port and proxies the API, photos, login and the console pages of the menu
(`vite.config.ts`) to the Spring app on 8080, so start that first (`spring-boot:run` in `apps/management-console`).
