# Step 1, the look: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Home, the insect species card and the insect orders screen match the mockups this effort started from.

**Architecture:** Client work on the three existing screens, inside the palette and the shared pieces of shell PR 1. One small
Java change moves two rules of the ranks row out of the client. No new route, no new package, no change to the console.

**Tech stack:** SvelteKit 3, Svelte 5 runes, TypeScript strict, Vitest; Java 25, JUnit for task 5.

**Spec:** [2026-12-30-naturalist-app-explore-design.md](2026-12-30-naturalist-app-explore-design.md), step 1. The look's
details are in the [shell plan](2026-12-29-naturalist-app-shell-plan.md), "The look", "Home" and "Species card and insect orders".

**The mockups:** `assets/2026-12-20-naturalist-app/home.jpg`, `insect-card.jpg`, `insect-orders.jpg`. Open the one a task names
before starting it, and again before finishing.

## Global constraints

- Colours are tokens in `src/lib/app.css`; a component writes none. A new pair gets a row in `palette.test.ts`: text 4.5:1,
  shapes and focus rings 3:1.
- The client holds view state only (ADR-030 D3). Runes only. `fetch` only in `src/lib/api/`.
- No new npm package. Fraunces and Source Sans 3 stay.
- An animation never hides text; reduced motion stops it.
- Nothing is drawn for a feature that does not exist yet: no search box, no signed-in name, no insect key card, no "From our
  journal", no "Add an observation".
- The menu keeps its eleven entries; six is step 3. A click on a node still only selects it; re-focusing is step 2.
- Client paths below are under `apps/naturalist-app/`. After every client task, from there:
  `npm run check && npm run lint && npm test && npm run build` passes. Once, first: `npm ci --ignore-scripts`.
- **Commit only when Pat has said so.** Until then a task ends with its diff ready for review, not a commit.

## Choices for Pat to check

1. **Order pictures.** The mockup draws a small insect for each order; the app shows a photo where there is one and an empty
   circle where there is not. Plan: the grid uses drawings, as the mockup does; the large picture uses the photo when there is
   one, else the drawing.
2. **Ages on the level switch.** The mockup has none and the app has a second line ("6 to 11"). Plan: the ages leave the
   screen and stay for screen readers.
3. **The photo in Home's side card** is not in the mockup. Plan: keep it, smaller.
4. **The tree-of-life bar on the species card** is a full panel in the app and a thin row in the mockup. Plan: as accepted in the
   shell plan, it moves below the photo and heading.
5. **Body font.** The mockups use a rounder one. Plan: keep Source Sans 3, as accepted in the shell plan.

## Review focus

- **An order with no drawing** (one added to the catalogue later) gets the general insect, never an empty circle. Task 6.
- **A node with a very long one-word name** keeps its word whole and stays inside the canvas. Task 1.
- **A focus with no neighbours** draws alone in the panel, with no error. Task 1.
- **A species with no nectar plants, marks or broods** leaves no empty column beside the armour panel. Task 4.
- **Phone width:** the level switch and the legend wrap, and nothing scrolls sideways at 375 px. Task 7.

---

### Task 1: Place the web in two shapes, with wrapped labels

**Files:** Modify `src/lib/web.ts`. Create `src/lib/web.test.ts`, `src/lib/api/fixtures/battus-web.ts`, `src/lib/api/fixtures/vanessa-web.ts`.

**Interfaces, produced:**

```ts
export type Shape = 'wide' | 'tall';
export interface Frame { width: number; height: number; cy: number; rx: number; ry: number; node: number; focus: number; label: number }
export const FRAMES: Record<Shape, Frame>;
export function place(view: RelationshipView, shape: Shape): Placed[];   // Placed is unchanged
export function wrapLabel(label: string): string[];
```

| | width | height | cy | rx | ry | node | focus | label |
|---|---|---|---|---|---|---|---|---|
| wide | 640 | 480 | 226 | 235 | 160 | 20 | 32 | 14 |
| tall | 340 | 520 | 246 | 122 | 190 | 15 | 24 | 13 |

`WIDTH` and `HEIGHT` go. Order and starting angle stay as they are. A label starts 4 below its circle, with lines 1.15 × `label`
apart. These numbers were tried on five live webs in both shapes, the fullest with nine neighbours, with no overlap.

- [ ] **Step 1: Record the two fixtures** from `GET /api/v1/graph?focus=insects/battus-philenor` and
  `insects/vanessa-cardui`, typed `satisfies RelationshipView`, headed like `pipevine.ts`. Shorten nothing.
- [ ] **Step 2: Write the failing tests** in `web.test.ts`:

```ts
it.each(['wide', 'tall'] as const)('%s: no label meets another label or a node, or leaves the canvas', (shape) => {
	for (const view of [battusWeb, vanessaWeb]) expect(collisions(view, shape)).toEqual([]);
});
it('wraps at spaces, to 14 characters', () => {
	expect(wrapLabel('Dichelostemma capitatum')).toEqual(['Dichelostemma', 'capitatum']);
	expect(wrapLabel('Radish')).toEqual(['Radish']);
	expect(wrapLabel("California Dutchman's pipe")).toEqual(['California', "Dutchman's", 'pipe']);
});
it('keeps a long word whole', () => expect(wrapLabel('Pseudotsugamenziesii')).toEqual(['Pseudotsugamenziesii']));
it('places a focus alone in the centre', () => {
	const alone = { ...battusWeb, nodes: battusWeb.nodes.slice(0, 1), links: [] };
	expect(place(alone, 'wide')).toEqual([{ node: battusWeb.nodes[0], x: 320, y: 226, focus: true }]);
});
```

  `collisions(view, shape): string[]` is a helper in the test: it boxes each label at 0.5 × `label` a character wide, and names every
  label pair that overlaps, every label over another node's circle, and every label outside the frame. `battusWeb.nodes[0]` is the focus.
- [ ] **Step 3:** `npx vitest run src/lib/web.test.ts` fails: no `wrapLabel`.
- [ ] **Step 4: Implement**, and pass `'wide'` at `place`'s one caller so the build holds.
- [ ] **Step 5:** The same command passes; then the full client check.

### Task 2: The web on the dark panel

**Files:** Modify `src/lib/components/home/RelationshipWeb.svelte`, `Legend.svelte`, `src/lib/app.css`, `src/lib/palette.test.ts`. Test
`RelationshipWeb.test.ts`.

**Interfaces, consumed:** Task 1. `RelationshipWeb` keeps `{ view, selected = $bindable() }`; `Legend` keeps `{ view }`.

- [ ] **Step 1: Failing tests:** a two-word label is drawn as one `tspan` a line, and the node's `aria-label` is still the whole name;
  with `matchMedia` answering `matches: true` for `(max-width: 40rem)` the `viewBox` is `0 0 340 520`, else `0 0 640 480`.
- [ ] **Step 2: Run, see them fail. Step 3: Implement:**
  - shape: `new MediaQuery('max-width: 40rem')` from `svelte/reactivity`; `tall` when it matches (jsdom has no `ResizeObserver`);
  - known nodes fill with `--kind-on-panel`; the selected node has an `--amber` ring outside a `--panel` gap; an uncatalogued node is
    a dashed `--panel-soft` circle, unfilled;
  - links touching the selection are dashed `--amber`, 2 px; others a thin solid `--panel-soft` at `stroke-opacity: 0.45`. The moving
    dash stays;
  - labels are `--panel-text`, the focus's bold, with `paint-order: stroke` and a 4 px `--panel` stroke so a link passes behind;
  - the legend's swatches use `--kind-on-panel`, its text `--panel-text`.
- [ ] **Step 4:** Tests and the full client check pass.

### Task 3: Home as drawn

**Files:** Modify `Home.svelte`, `DepthPills.svelte`, `SideCard.svelte`, `LinkList.svelte` (all in `components/home/`), `shell/PillSwitch.svelte`,
`app.css`. Create `components/home/NextCards.svelte`, `Home.test.ts`. Mockup: `home.jpg`.

**Interfaces, produced:** `PillSwitch` options gain `hiddenHint?: string`, read by screen readers after the label and not drawn. Each `kind-*`
class gains `--kind-soft`: insect `--apricot`, plant `--green`, compound `--lilac`, product `--rose`, garden program `--sky`, other `--pill-bar`.
`NextCards` takes no props.

- [ ] **Step 1: Failing tests** in `Home.test.ts` (stub `matchMedia` as `RelationshipWeb.test.ts` does):

```ts
it('opens with one heading', () => {
	expect(screen.getAllByRole('heading', { level: 1 }).map((h) => h.textContent)).toEqual(['Follow the thread']);
});
it('says the ages to a screen reader only', () => {
	expect(screen.getByRole('radio', { name: /Relationships.*6 to 11/ })).toBeTruthy();
	expect(screen.getByText('6 to 11').classList.contains('hidden')).toBe(true);
});
it('offers three places to go next', () => {
	const next = within(screen.getByRole('region', { name: 'Where to next?' }));
	expect(next.getAllByRole('link').map((a) => a.getAttribute('href'))).toEqual([
		'/app/insects', '/zones', '/app/?focus=chemistry%2Faristolochic-acid-i'
	]);
	expect(next.getByRole('link', { name: /Explore a place/ }).getAttribute('rel')).toBe('external');
});
```

- [ ] **Step 2: Run, see them fail. Step 3: Implement:**
  - `PageHeading` with title "Follow the thread" and lead "The caterpillar to the vine it eats, the vine to the chemistry it makes.
    Tap anything in the web to see how it's connected.", the switch at the right of the same row, bottom aligned; no eyebrow;
  - from 64rem two columns, `minmax(0, 5fr) minmax(16rem, 2fr)`, gap 1rem, stretched to one height; below that one column. Left: a
    `Panel` labelled "Relationships" holding the web, then the legend at its foot with "The same links are listed below." at the right;
  - side card: chip `--ink-soft` on `--kind-soft`, uppercase; `h2` at 1.6rem; photo at most 9rem high; actions at the foot as pills, the first
    `--card` on `--ink`, the rest outlined in `--ink`. The words and links of the actions do not change;
  - "Where to next?" in Fraunces italic, then three cards, one column below 40rem, each one link:

    | Card | Colour | Words | Leads to |
    |---|---|---|---|
    | Meet the insect orders | `--apricot` | The big families of six-legged animals in our catalogue. | `/insects` |
    | Explore a place ↗ | `--green` | See the places naturalists here are watching. | console `/zones` |
    | Meet the chemistry | `--lilac` | Why does the vine taste so bad? Follow aristolochic acid from leaf to wing. | the web on `chemistry/aristolochic-acid-i` |

    The console card has "(opens the console)" for screen readers, as the menu does. Each has a small round icon, drawn in SVG, hidden from
    screen readers;
  - `LinkList` in a `--card` box under the cards.
- [ ] **Step 4:** Tests and the full client check pass. `palette.test.ts` needs no new pair: `--ink-soft` is already held on every pastel.

### Task 4: The species card as drawn

**Files:** Modify `components/species/SpeciesCard.svelte`, `StageArmour.svelte`, `PhotoViewer.svelte`. Test `SpeciesCard.test.ts`. Mockup: `insect-card.jpg`.

- [ ] **Step 1: Failing tests:** the `h1` comes before the "Where it sits in the tree of life" heading
  (`compareDocumentPosition`); with `nectarSources: []`, `fieldMarks: []` and `broods: null` there is no element with class `facts`.
- [ ] **Step 2: Run, see them fail. Step 3: Implement**, in this order down the page:
  1. photo and heading, two equal columns. The heading is a `--card` box: chips in `--ink-soft` on `--apricot`, `--lilac` (each guild), `--green`
     (beneficial) and `--pill-bar` (collection); `h1` Fraunces italic, `clamp(2rem, 5vw, 2.75rem)`; the switch; the description; the
     sighting note in a dashed `--line` box; "See how it connects" as an ink pill;
  2. photo: count at the top right as `--ink` on `--amber`; the caption over the picture at the bottom left, `--card` on `--scrim`, ending with
     "N of M shown" as now; the current thumbnail ringed in `--ink`;
  3. the context bar;
  4. `StageArmour` in a `Panel`, its switch `onPanel`, the note in a `--panel-raised` box with links in `--amber`; beside it (`.facts`, from
     52rem, three fifths to two) the nectar plants on `--green` as `--card` pills, field marks on `--apricot`, broods on `--lilac`. With no
     facts the armour takes the full width.
- [ ] **Step 4:** The card's other tests pass unchanged, then the full client check.

### Task 5: The ranks row stops deciding

**Files:** Modify `domains/insects/insects-api/.../InsectRankStep.java`, `domains/insects/insects-core/.../InsectTreeBuilder.java`,
`apps/naturalist-app/src/lib/components/trees/RankRow.svelte`, the generated `openapi/naturalist-api.json` and `src/lib/api/schema.ts`, and the two
insect fixtures. Test: `InsectViewQueryImplTest` in insects-core, which covers the trees today.

**Interfaces, produced:** `InsectRankStep(String rank, String label, @Nullable String clade, @Nullable String slug, boolean catalogueRoot,
boolean genusOrBelow, List<InsectRankPeer> peers)`. `catalogueRoot` is true for the last ranked clade above the catalogue's own ranks, and for no
other step; `genusOrBelow` for Genus and Species.

- [ ] **Step 1: Failing test:** for *Battus philenor*, the steps with `catalogueRoot` are exactly `[Insecta]` and those with
  `genusOrBelow` exactly `[Battus, Battus philenor]`; for the orders screen's trees, `[Insecta]` and none.
- [ ] **Step 2: Run, see it fail to compile. Step 3: Implement**; the invariant is that a catalogue root has a clade.
- [ ] **Step 4:** Rewrite the schema: `mvn -pl apps/naturalist-rest-api test -Dtest=OpenApiDocumentTest -Dnaturalist.openapi.write=true`.
- [ ] **Step 5:** `RankRow` reads both fields; its `root` and `scientific` go. The fixtures gain the fields, with the values the test pins.
- [ ] **Step 6:** With `-Dmaven.repo.local=<worktree>/temp/m2`: `mvn verify -pl domains/insects/insects-api,domains/insects/insects-core -amd`, then
  `mvn install -DskipTests && mvn rewrite:run`, and review its diff. Then the full client check. The console's page tests pass unchanged.

### Task 6: The orders as drawn, and easier menus

**Files:** Create `components/orders/OrderDrawing.svelte`. Modify `OrderGrid.svelte`, `OrderSpotlight.svelte`, `Orders.svelte`,
`components/trees/ContextBar.svelte`, `CladeRow.svelte`, `RankRow.svelte`. Tests `Orders.test.ts`, `ContextBar.test.ts`. Mockup: `insect-orders.jpg`.

**Interfaces, produced:** `OrderDrawing` takes `{ slug: string }`, draws a 48 × 48 `svg` with `data-order`, hidden from screen readers.

- [ ] **Step 1: Failing tests:** each card holds `svg[data-order="<its slug>"]`; an order `slug: 'thysanoptera'` gets `data-order="insect"`; the
  spotlight has an `img` when the order has a photo, else a drawing; with every page loaded the heading is `All ${orders.length} orders` (eight in the
  fixture), and "The orders" while `hasMore`; Escape in an open ▾ menu closes it and its `summary` has the focus.
- [ ] **Step 2: Run, see them fail. Step 3: Implement:**
  - drawings for `blattodea`, `coleoptera`, `diptera`, `hemiptera`, `hymenoptera`, `lepidoptera`, `mantodea`, `neuroptera`, `odonata`, `orthoptera`,
    and a general `insect`: a dark body and head in `--ink`, wings in the order's own shape as the mockup has them, filled `--wing` and outlined
    `--ink-soft`. `--wing` is `--accent-text` at 45% over the card's colour (`color-mix`);
  - five columns from 64rem, else `repeat(auto-fill, minmax(9rem, 1fr))`; the picked card has a 2 px `--ink` ring standing 3 px off;
  - common names get a capital first letter (`::first-letter`); the text in the page does not change;
  - a dimmed card turns `--pill-bar` and its drawing fades to 35%; its text stays at full strength;
  - ▾ targets are at least 24 × 24 px and no longer cover the › between steps.
- [ ] **Step 4:** Tests and the full client check pass.

### Task 7: Side by side, and Pat's word

**Files:** Modify `shell/SiteHeader.svelte` (the round mark before the name, SVG, hidden from screen readers; menu text 0.9rem),
`apps/naturalist-app/CLAUDE.md`, `docs/plans/README.md`, the design's status line.

- [ ] **Step 1:** Header as above; `SiteHeader.test.ts` passes unchanged.
- [ ] **Step 2:** Docs: `CLAUDE.md` names `FRAMES`, `--kind-soft`, `OrderDrawing` and `hiddenHint`.
- [ ] **Step 3:** `docker build --target app .` succeeds.
- [ ] **Step 4:** Against the running API, look at each screen at 1280, 768 and 375 px, by keyboard alone, with reduced motion and at 200% zoom.
  Nothing scrolls sideways; no label is cut. Put each beside its mockup in `temp/step-1-look/`.
- [ ] **Step 5:** Show Pat. **Step 1 is done when Pat says the three screens match**; what he names is fixed first.
