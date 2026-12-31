# The naturalist app: the shell

Status: all eleven decisions accepted by Pat on 2026-12-29. PR 1 is built; PRs 2 to 5 are not.
**PRs 3 and 4 are paused** (Pat, 2026-12-29): the app shows a great deal and gives a reader no path through it, so a
redesign around the relationships between organisms and their environment comes first, and decides what home, the species
card and the orders page are for. PRs 2 and 5 do not depend on it. Design:
[`2026-12-20-naturalist-app-design.md`](2026-12-20-naturalist-app-design.md); decisions:
[ADR-030](../adr/ADR-030-naturalist-app-static-client.md). Pat chose on 2026-12-29 to do this before slice 5 (the key),
because the app has no navigation and no slice in the design covers it. It is called "the shell", not a number, so
slices 5 to 7 keep theirs.

## Goal

The app looks like the mockups and can be walked: a header with a menu on every screen, the reader's name with sign-in
and sign-out, and one visual language over the three screens that exist.

Done when:

- every screen has the header: the name, the menu with the current entry marked, and who is signed in; at phone width
  the menu opens from a button;
- all eleven menu entries of the mockups lead somewhere that works, in the app where it has the screen and in the
  console where it does not, and a reader can tell which is which before clicking;
- signing in from a screen of the app comes back to that screen, and so does signing out;
- home has its heading, the dark panel and "Where to next?", and no label in its web overlaps another, on desktop or phone;
- nothing on a screen needs an animation to run before it can be read;
- text is at least 4.5:1 and focus rings and drawn shapes at least 3:1, checked by a test over the palette;
- every existing console URL, `/login` included, answers as today.

## A goal of the whole effort: logic leaves the presentation

Pat, 2026-12-29: one goal of the naturalist app is to **find application logic in the presentation layer and move it to
the domain port it belongs to.** Each screen the app gains is the occasion: the client may not hold the rule (ADR-030 D3),
so building the screen shows where the rule sits today. From this slice on:

1. **Every slice plan has a "Logic to move" section**: the rules its screens need that sit in a console, in
   `management-console` or in the client, and the port each goes to.
2. **The move is its own PR, before the screen's.** The port gets the rule and its tests, the console calls the port and
   loses its copy, and its pages stay the same. Then the app's route calls the same port. The rule is never written twice.
3. **The test for "logic":** would a second front end have to repeat it to give the same answer? Choosing, ranking,
   capping, matching, deciding who may see or do something, and working out a fact are logic. Layout, wording, URLs,
   folding a long row and reading a form are not.

What was found is in "Logic found in the presentation layer" below.

## What is there now

Checked in the running app (Docker, 2026-12-29) at 1280 and 375 px on all three screens, and in the code.

| Seen | Detail |
|---|---|
| Header | The name and a "Naturalist console" link. No way to `/app/insects` but its address or the species card. |
| Name | The app says "The amateur Naturalist". The console's header, page titles and login page say "The Backyard Naturalist"; its home page credits Durrell's *The Amateur Naturalist* as the inspiration. |
| Web labels | "Dichelostemma capitatum" and "Centaurea solstitialis" overlap, and links run through most names. **At 375 px the labels are about 6 px high**, because the whole drawing is scaled down. |
| Home headings | No `h1` on the page. |
| Lineage row | `step-in` starts at `opacity: 0` with `animation-fill-mode: both`, so a paused or throttled animation leaves the row unreadable. In a visible pane it ends as it should. |
| Phone, context bar | The three-way switch wraps inside a fully round pill and becomes a blob. On the species card the bar fills the screen before the animal appears. |
| Italics | The headings and scientific names use a slanted regular face: only the upright files of Fraunces and Source Sans 3 are imported. The italic files are in the same packages. |
| Contrast | The amber focus ring is 2.9:1 on the page. Dimmed order cards (`opacity: 0.35`) have names at about 2:1. On a dark panel today's plant green (3.6:1) passes for a shape, the compound purple (2.8:1) and the link green (1.9:1) do not. |
| Keyboard | The depth pills, the tree switch and the growth filter are buttons given `role="radio"`, so arrow keys do nothing. The ▾ menus are 11 px wide targets. |
| Shared styles | None: 25 colours are written as literals across the components, and four components each draw their own pill switch. |

Without signing in, the console opens Home, Identify, Plants, Insects, Arachnids and the library pages. Garden, Soil,
Chemistry, Zones, My journal **and search** go to `/login`.

## Design

### The look

One file of tokens, `src/lib/app.css`, sampled from the mockups. Components use the tokens and hold no colour literals
of their own.

| Token | Value | Used for |
|---|---|---|
| `--page`, `--header`, `--card` | `#f4eddd`, `#f0e2c7`, `#fffdf1` | backgrounds |
| `--ink`, `--ink-soft` | `#2a2118`, `#5a4f40` | text (at least 11:1 and 5.6:1 on every light background) |
| `--accent-text` | `#8a4b12` | eyebrows, and the focus ring on light backgrounds (at least 4.7:1 on every light background) |
| `--pill-bar`, `--rule` | `#e5d8b6`, `#e6dfcc` | switches, borders |
| `--panel`, `--panel-raised` | `#1e2b24`, `#2b3b31` | the dark panel and boxes on it |
| `--panel-text`, `--panel-soft`, `--amber` | `#f4efe2`, `#d9d3c2`, `#fec983` | text, captions, and the chosen pill and focus ring on dark |
| `--apricot`, `--green`, `--lilac`, `--sky`, `--rose` | `#fbe1c4`, `#ddeccd`, `#e9ddf3`, `#d6e6f2`, `#f6d9d6` | the pastel cards |

Each `kind-*` class gains `--kind-on-panel`: insect `#ec9353`, plant `#7abc58`, compound `#ae8ee4`, product `#e0808f`,
garden program `#9fb3c4`, other `#b5b5b5`. The existing `--kind-colour-dark` stays for chips.

- **Type.** Fraunces and Source Sans 3 stay. The two `wght-italic.css` files are imported beside the upright ones
  (about 73 KB more in Latin, cached for a year). Page headings are Fraunces italic, as in the mockups.
- **Shared pieces** in `src/lib/components/shell/`: `Panel` (the dark panel), `PageHeading` (eyebrow, `h1`, lead),
  and `PillSwitch`, which replaces the four switches with native radio buttons in a `fieldset`: arrow keys and one tab
  stop come from the browser. Its corners are 18 px, so it still looks right when its options wrap.
- **Spacing.** 1rem page margins on a phone, 2rem above 52rem; the content column stays at 80rem.

### The header and menu

`SiteHeader.svelte` in the root layout: the name (a link home), the menu, the account. A "Skip to content" link comes
first, and `main` is its target.

The entries are a fixed list in `src/lib/nav.ts`, in the mockups' order. An entry has a label, a dot colour, and either
a `route` of the app or a `console` address:

| Entry | Leads to | |
|---|---|---|
| Home | `/app/` | app |
| Insects | `/app/insects` | app |
| Identify | `/identify` | console |
| Garden, Soil, Chemistry | `/garden`, `/soil`, `/chemistry` | console, needs sign-in |
| Plants, Arachnids | `/plants`, `/arachnids` | console |
| Zones, My journal | `/zones`, `/journal` | console, needs sign-in |
| Library | `/clades` (Tree of Life; the console has no library front page) | console |

- **Console entries work and say so:** a small ↗ after the label, "(opens the console)" for screen readers, and a full
  page load. When the app gains a screen, its PR changes one line here.
- **All eleven are always shown.** Which pages need sign-in is the server's rule, so the client does not copy it: an
  anonymous click on "Zones" goes to `/login`, and Spring returns the reader to Zones afterwards, as it does today.
- **Fixed addresses.** Slice 4 (decision 9) ruled that the client builds no console URL for an *entry*. These are the
  console's front doors, with no slug in them, as the "Naturalist console" link already is.
- **The current entry** has `aria-current="page"`: Home on `/` only, Insects on `/insects` and below.
- **Phone (below 52rem):** one row with the name, the account and a "Menu" button (`aria-expanded`). The panel under it
  lists the entries as rows at least 44 px high. It closes on a choice and on Escape, which returns the focus to the
  button. It is a list of links in a `nav`, not a `role="menu"`.
- **No search box** until there is a page to answer it (decision 6).

### Who is signed in

**The read.** `GET /api/v1/session` answers `SessionView(signedIn, displayName, signOut)`:

- `displayName`, null when signed out: the given name, or "Administrator" for the config admin, as the console shows;
- `signOut`, null when signed out: `SignOutForm(parameter, token)`, the CSRF field the sign-out form must carry;
- it is `permitAll`, answers 200 to everyone, and is sent `private, no-store`.

No domain owns the browser session, so the route is in `apps/naturalist-rest-api` (`com.naturalist.restapi`):
`SessionRestController`, the two records, and a public port, `SessionQuery { SessionView current(); }`. The app
implements the port in `com.naturalist.console.auth` over `CurrentNaturalistView`. The API module still knows nothing
of Spring Security or the console, as with the `Catalog` bean today.

**Signing in.** A login started directly at `/login` ends on the console's `/`, because Spring returns a reader only to
a page that refused them. So the app's link goes to a small new page of the console, `GET /sign-in?to=/app/insects`:

1. it needs a signed-in reader, by the chain's existing last rule, so an anonymous one is sent to `/login` and Spring
   remembers the address;
2. after the login it answers a redirect to `to`.

`/login`, its Turnstile check and its limiters are not touched. `to` must be a path of the app: at most 512 characters,
no scheme or host, no backslash, no encoded dot or slash, unchanged by normalizing, and `/app` or under `/app/`.
Anything else is counted at `INFO` and goes to `/app/`, so the address cannot be used to send a reader to another site.

**Signing out** is a plain form `POST /logout` with the CSRF field and `to`. The logout configuration gains one
handler for a valid `to` (`defaultLogoutSuccessHandlerFor`); without one it ends at `/login?logout` as today. A click
reads the session again first, since the token of a page left open may be stale; if the reader is already signed out,
the header just says so.

**The header shows** the initial and name with "Sign out", or "Sign in", or nothing while the read is running. If the
read fails it shows "Sign in", which is safe: a reader who is signed in comes straight back.

**One guard for later.** Spring also remembers a refused *API* call as the page to return to, unless the call asks for
JSON, and the client's `get` sends `*/*`. No route the client calls today refuses, but a member route will. `get`
sends `Accept: application/json` from now on.

### Home

- **Heading:** "Follow the thread" and the mockup's lead line. The mockup's eyebrow "This week in the backyard" is left
  out: nothing about the page is weekly. The depth switch sits beside the heading, as drawn, and keeps its age hints (Q5).
- **The web in the dark panel**, with the legend inside it and links in amber.
- **Labels.** `place(view, shape)` in `web.ts` gains two shapes, chosen by the panel's own width:

  | Shape | Canvas | Centre y | Ring (x, y) | Radius (node, focus) | Label |
  |---|---|---|---|---|---|
  | `wide`, from 560 px | 640 × 480 | 226 | 235, 160 | 20, 32 | 14 px |
  | `tall`, below | 340 × 520 | 246 | 122, 190 | 15, 24 | 13 px |

  Labels wrap at spaces to at most 14 characters a line, and have an outline in the panel colour so a link passing behind
  does not cut the letters. On a phone a label is then 12 to 13 px high instead of 6. I tried this layout on the numbers: the
  featured web and the *Vanessa cardui* web, the two fullest today with nine neighbours, have no overlap in either shape. At nine, overlaps
  can begin when every name is long. A bigger web needs a second ring, which is deferred; the list under the web
  stays complete either way.
- **"Where to next?"** Up to three cards. The first is always "Meet the insect orders". The others come from the answer
  answer on screen: the first focusable neighbour of each kind, at most two, with its label and its link in words,
  leading to its own web. They change as the reader follows the thread, and need no invented text. **The server
  chooses them:** `RelationshipView` gains `next`, a list of node ids filled by `RelationshipView.of` in the catalog
  kernel. Which thread to offer is a rule, and an earlier draft of this plan had it in the client.

### Species card and insect orders

- **Species:** the photo and heading first, then the context bar (decision 9). "Armour at every stage" goes in the dark
  panel, and nectar plants, field marks and broods on green, apricot and lilac cards.
- **Orders:** already close to its mockup. It takes the tokens. Dimmed cards lose their colour and fade their picture, and
  keep their text at full strength. Common names get a capital first letter in CSS ("cockroaches" in the catalogue).
- **The ▾ menus** become targets of at least 24 × 24 px and close on Escape.

- **The ranks row** stops working out two facts for itself. `RankRow` finds the catalogue's own clade as "the last step
  with a clade", and picks italics by comparing the rank with the words "Genus" and "Species". `InsectRankStep` gains
  `catalogueRoot` and `genusOrBelow`, both set by `InsectTreeBuilder`.

### Motion

The rule, added to `apps/naturalist-app/CLAUDE.md`: **an animation never decides whether content can be read.** It may
move or emphasise what is already visible; no keyframe or waiting state hides text. `step-in` keeps its small slide and
loses its fade, so a paused animation leaves a row 8 px to the left and readable. Reduced motion still removes it.

## Search: its own slice, next

The console's `/search` asks `Catalog.search`, which in `RdbmsCatalog` is one SQL substring match over
`catalog_search_token`. `SearchController` then groups the hits by domain and links them. The app cannot reuse that as
it stands, for four reasons:

- the grouping and linking are in a console controller, and D4 wants them in a query both front ends call;
- a hit carries only a slug, so the console lists "battus-philenor". Names and photos are in the domains'
  `NodeSummary`, and reading them for a page of hits needs a batched read to pass the N+1 gate;
- results are not paged or limited;
- search needs sign-in today. Opening it to anonymous readers is a decision, probably with a per-client limiter
  (ADR-027 D3).

So it is a kernel query and read model, a route, a results screen and a security decision: a slice as large as this one.
It should come before slice 5 or straight after it.

## Logic found in the presentation layer

Read on 2026-12-29: the client's components, the largest console controllers and the graph, search, account and
sharing classes of `management-console`. It starts from the
[2026-11-01 review](../notes/2026-11-01-adapter-hexagonal-review.md), part of which has been fixed since. It is not a
line-by-line audit: the chemistry, soil, garden, library, usage, photos, identification and EOL consoles were only searched
for scans and sorts, and each slice re-reads its own area.

| | Rule | Where it is now | Where it belongs | Moves with |
|---|---|---|---|---|
| A | Which threads to offer next | nowhere yet; this plan had put it in the client | `RelationshipView`, catalog kernel | PR 3 |
| B | Which rank step is the catalogue's own, and which names are italic | `RankRow.svelte` | `InsectTreeBuilder`, insects-core | PR 4 |
| C | How an insect page's three tree rows are built (parking lot PL-38) | twice: `InsectsController` with `InsectCladeAnchors`, and `InsectTreeBuilder` | `InsectTreeBuilder`; the console adds only its URLs | PR 5 |
| D | Search: grouping hits by domain, naming the domains, dropping hits with no page while still counting them | `SearchController` | a query and read model in the catalog kernel | the search slice |
| E | The home web over one zone: which partners are added, what counts as seen here, who may ask | `ZoneScopedGraphQuery`, `ZoneOverlay` (`management-console`) | a query in ecology-api and ecology-core | the first zone or journal slice |
| F | A zone's plant and visitor network: the sides, the caps of 20, 3 and 12, and which unseen neighbours to suggest | `ZoneNetwork`, `ZoneNetworkController` (ecology-console) | the same ecology query family | same |
| G | "This zone, if the viewer may see it" | written three times: `ZoneScopedGraphQuery`, `ZoneNetworkController`, `ZonesController` | one method on `ZoneQuery.InfoQuery` | same, first |
| H | A sighting saved with its photos: record, then add the usable ones and count the skipped; no other photos while identifying; the photo limit | `JournalController.recordSighting` | `JournalCommand` | slice 6 |
| I | Which organisms a photo may be shared for, and when | `JournalController.photoTile` | the sighting photo, ecology-api | slice 6 |
| J | Orders, families, genera and species placed at a clade: whole tables read, then filtered | `InsectsController`, `PlantsController`, `ArachnidsController` | `placedAt(CladeName)` on the rank queries | the first clade screen |
| K | The clade all catalogued plant orders share | `PlantsController.catalogCladeRoot` | plants-core | the plants slice |
| L | A genus hunts as its family does | twice: `ArachnidsController.genusDetail` and `ArachnidQueryImpl` | `ArachnidQueryImpl` alone | the arachnids slice |
| M | Registration and password reset: the password's length limits, checked in four classes, and a new member's role and stage | `RegistrationTransaction`, `PasswordResetCommand` and their controllers (`management-console`) | accounts-api for the password rule, naturalists-core for registration | the sign-in swap (Q6) |
| N | An organism's ancestors, one rank at a time | three `*SharedPhotoReceiver` classes (`management-console`) | each organism's query | slice 6 |
| O | Which entries can be recorded as a sighting (found 2026-12-30) | moved: `ParticipantQuery.canBeSighted` (ecology); the address is `JournalSightingLinker` (ecology-console) | there | done, Explore step 3, task 4 |
| P | Which EOL page a rank gets, and what happens when two ranks want one (found 2026-12-30) | `EolPageBackfill`, with the four `*RankPages` classes (`management-console`) | a command; its module is to be settled, since it writes to four domains | a slice of its own |

**Looked at and left where it is:**

- `web.ts` (`place`, `listed`), the lineage fold and the card colours: layout.
- `structureUrl` builds an address and decides nothing: the server answers whether a compound has a model.
- The growth filter counts the orders loaded so far. That is right while all 8 orders fit on one page of 25. Past 25 the
  counts must come with the answer.
- The menu list and the `to` check of `/sign-in`: navigation and web security, both the edge's work.
- The signed-in naturalist's name is a request attribute whose key is copied into eleven other classes. It is plumbing,
  not a domain rule, but one shared reader would be better: a cleanup of its own.

## Work, as five PRs

Each is shippable alone and leaves the console's pages as they are, except the one link in PR 2. PR 1 comes first; 2, 3
and 4 are independent after it. PR 5 touches no client code and follows PR 4, since both change `InsectTreeBuilder`.

### PR 1. The frame (client only)

- Create `shell/SiteHeader.svelte`, `shell/PageHeading.svelte`, `shell/Panel.svelte`, `shell/PillSwitch.svelte`,
  `src/lib/nav.ts`, `src/lib/site.ts` (`SITE_NAME`, used by every page title).
- Change `app.css` (tokens, focus ring, italics imported in `+layout.svelte`), the root layout, and `DepthPills`,
  `ContextBar`, `OrderGrid` and `StageArmour` to `PillSwitch`; the `step-in` fix.
- `vite.config.ts`: the dev proxy gains the menu's console addresses, `/sign-in`, `/css` and `/images`.
- Tests:
  - `nav.test.ts`: eleven entries in order; the current entry for `/`, `/insects`, `/insects/battus-philenor`; every
    `console` address starts with `/` and never `/app`;
  - `SiteHeader.test.ts`: a console entry has `rel="external"` and its hidden words; the button opens and closes the
    panel; Escape closes it and returns the focus;
  - `PillSwitch.test.ts`: one named group of radios, and a choice reported once;
  - `palette.test.ts`: reads `app.css` and checks each text pair at 4.5:1 and each ring and shape pair at 3:1
    (files are read with Vite's `?raw`, so no Node types are needed);
  - `motion.test.ts`: no `@keyframes` in `src/` sets `opacity: 0`.

### PR 2. Who is signed in (Java and client)

- `naturalist-rest-api`: `SessionView`, `SignOutForm`, `SessionQuery`, `SessionRestController`; a fake `SessionQuery` in
  `ApiTestApplication`; the OpenAPI document and `schema.ts` rewritten by `OpenApiDocumentTest`.
- `management-console`: the `SessionQuery` implementation; `AppPath` (what a valid `to` is) and `AppSignInController` in
  `com.naturalist.console.client`; `/api/v1/session` added to the `permitAll` line; the logout handler; "Naturalist app"
  in the menu of `layout/page.jte` (decision 7), a plain link, since that template may use only spring-web types.
- Client: `loadSession` in `src/lib/api/`, `shell/Account.svelte`, the `Accept` header in `get`.
- Observability (current rules): `SessionView` and `SignOutForm` declare invariants, across parts too (signed in means a
  name and a form; signed out means neither). `AppSignInController` checks `to` with `arguments(...)` at `INFO` and
  branches on the result.
- Tests:
  - `SessionRestControllerTest`: both answers and the cache header;
  - `ApiSecurityTest`: anonymous 200 with nulls; a naturalist's given name; the admin's label;
  - `AppPathTest`: accepts `/app`, `/app/`, `/app/insects?order=lepidoptera`; refuses null, blank, `/apple`,
    `//evil.example`, `https://evil.example/app/`, `/app/../admin`, `/app/%2e%2e/admin`, `/app\evil`, 513 characters;
  - `AppSignInTest`: anonymous `/sign-in?to=/app/insects`, then the login, ends at `/app/insects`; a failed login first
    does not lose the way back; a refused `to` ends at `/app/`; a login started at `/login` still ends at `/`;
  - logout with a valid `to`, a refused one and none (`/login?logout`), and without CSRF (403);
  - `HeaderWebMvcTest`: the new link; Vitest: `Account` in its four states, and a stale page's sign-out.

### PR 3. Home (Java and client)

- Catalog kernel: `RelationshipView.next`, its invariants (each id is a focusable node, never the focus, at most two) and
  every constructor call; `schema.ts` rewritten by `OpenApiDocumentTest`. The console's `GraphView` JSON stays as it is.
- `web.ts` (`place`, `Shape`, `wrapLabel`), `RelationshipWeb`, `Home`, `Legend`, `SideCard`, and a new
  `NextCards.svelte`.
- Tests: with 0.5 em a character, no label box meets another label or node, or leaves the canvas, for the *Battus* and
  *Vanessa cardui* webs (nine neighbours each, recorded as fixtures) in both shapes; one neighbour and none;
  `wrapLabel` keeps a single long word whole; one `h1`.
  `RelationshipViewTest`: `next` takes one of each kind in the answer's order, never the focus, never one that cannot be
  focused, and is empty for an entry alone.

### PR 4. Species card and orders (Java and client)

- insects-api and insects-core: `InsectRankStep.catalogueRoot` and `genusOrBelow`; `RankRow` reads them.
- `SpeciesCard`, `StageArmour`, `PhotoViewer`, `Orders`, `OrderGrid`, `OrderSpotlight`, the tree rows.
- Tests: the heading comes before the context bar; a dimmed card keeps its text; Escape closes a ▾ menu and returns the
  focus. The existing tests of both screens stay as they are, apart from how a switch is found.

### PR 5. One builder for the insect tree rows (Java only)

- `InsectTreeBuilder` gains the family, genus and order pages; the console reads the rows through `InsectViewQuery` and adds
  its URLs. `InsectCladeAnchors` and the console's `cladeTrail`, `trailOf`, `rankSegments` and `peersOf` go. This closes
  PL-38.
- Tests: the anchor cases move to `InsectTreeBuilder`'s test before the console's copy is deleted. The console's page tests
  stay unchanged and pass: that is the proof that nothing a reader sees has moved.

### Checks for each PR

- Client: `npm ci --ignore-scripts && npm run check && npm run lint && npm test && npm run build`.
- PRs 2 to 5: `mvn verify` with the worktree's own `temp/m2`: `-pl apps/naturalist-rest-api -amd` for PR 2 (this includes
  `management-console`), the whole reactor for PR 3 (a kernel changes), and `-pl` the changed insects modules with `-amd` for
  PRs 4 and 5. Then `mvn install -DskipTests && mvn rewrite:run`, the diff reviewed, and the credential and
  version greps.
- `docker build --target app .`, then by hand at 1280, 768 and 375 px: each screen with the keyboard only, with reduced
  motion, and at 200% zoom; sign in and out from `/app/insects?order=lepidoptera`; each menu entry signed out.
- Docs with the PR that makes them true: the client's `CLAUDE.md` (tokens, `PillSwitch`, the motion rule, `nav.ts`), the
  design's slice list and Q6, `apps/CLAUDE.md` (the session route, and the rule that logic
  moves to a port before its screen is built), `docs/plans/README.md`.

## Not in this slice

| Left out | Goes with |
|---|---|
| Search | its own slice, above |
| App screens for the nine console entries | each screen's slice; the menu line changes with it |
| A sign-in, registration or password screen in the app | the swap (Q6). "Join" is on the login page; a new account made that way still ends in the console |
| "From our journal", "Add an observation", "Add photo" | the first journal slice, and slice 6 |
| The CSRF mechanism for API writes | slice 6 (D8), which may reuse the session answer |
| "Play the insect key" on home | slice 5 |
| A second ring for webs of ten or more neighbours, and arrow keys in the web | when a web gets that full |
| `HEAD /app/` answers a redirect to `/login`, since only `GET` is open; link checkers may use it | a small fix of its own |
| A sticky header, a dark theme, a remembered reading depth | not asked for |
| A stricter content policy for the client | as before (design, "Content Security Policy") |

## Decisions for Pat

**Pat accepted 1 to 10 as recommended on 2026-12-29.** His goal of moving logic out of the presentation then changed two of
them in detail: in 8 the server picks the neighbours, and 10 became five PRs. He then accepted 11 as
recommended: with each screen.

1. **The name.** Recommendation: **"The Backyard Naturalist"** in the app, as in the mockups and everywhere in the
   console. "The amateur Naturalist" stays the repo's title.
2. **Menu entries the app has no screen for.** Recommendation: **show all eleven, and send the nine to the console,
   marked ↗**, from a fixed list in the client. The alternatives are showing only Home and Insects, which hides most
   of the system, or having the API answer the menu, which is a route and a read model for a list that changes only when
   the client does.
3. **Sign-in (Q6).** Recommendation: **reuse the console's `/login`**, through the new `/sign-in?to=` page that brings the
   reader back. Linking straight to `/login` needs no Java, but always ends on the console's home.
4. **Sign-out's CSRF token.** Recommendation: **the session answer carries it**, for this one form. Another site cannot
   read it, because the API allows no cross-origin reads. ADR-030 D8 leaves the mechanism for writes to slice 6, and
   this does not settle it. The alternative is a console "Sign out?" page the app links to: no token in JSON, one
   more click.
5. **Where the session route lives.** Recommendation: **`naturalist-rest-api`, behind a `SessionQuery` port the app
   implements.** The alternative, `/api/v1/naturalists/me` in a new `naturalists-rest-api`, would have no answer for the
   admin, who is not a naturalist, and a domain module would carry a security token.
6. **Search.** Recommendation: **its own slice, and no search box until then.** The alternative is a box that opens
   the console's results: it works now, but asks an anonymous reader to sign in and lists slugs instead of names.
7. **The way back from the console.** The menu will send readers to console pages, and those have no link to the app.
   Recommendation: **add one "Naturalist app" entry to the console's menu.** No console URL changes. Without it the
   only way back is the browser's button.
8. **"Where to next?"** Recommendation: **the insect orders, plus neighbours from the web on screen.** The mockup's three
   cards lead to the key, a zone and a compound page, none of which the app has. The alternative is to leave the
   section out until it does.
9. **The species card's order.** Recommendation: **photo and name first, the context bar under them.** On a phone the bar
   now fills the first screen. The mockup has a one-line breadcrumb there, which slice 4 replaced with the bar.
10. **Four PRs, in the order above.** Recommendation: **yes, all before slice 5.** PR 1 alone gives the app its menu and
    colours. If you want the key sooner, PRs 3 and 4 can follow it.
11. **When the other logic moves.** Recommendation: **each rule moves just before the app screen that needs it**, as its own
    PR (rows D to N). The screen then proves the port is the right shape, and no port is built for one caller. The
    alternative is to clear the consoles first, as an effort of its own: the logic is out sooner, but the app waits, and
    ports are designed without their second reader.
