# Step 2, the graph re-focuses: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** approved by Pat on 2026-12-30, with the five choices below as recommended. Built, and approved by Pat the same day.

**Goal:** Choosing a circle in the app's web moves it to the centre with its own web, and Back retraces each stop.

**Architecture:** Client only. The page keeps the web it shows until the next one has arrived, instead of drawing the screen again.
Choosing a circle fetches its web first and changes the address only when it is there. One `Tween` over the circles' places does the glide. **No
Java change is needed:** `GET /api/v1/graph?focus=` already answers all of this.

**Tech stack:** SvelteKit 3, Svelte 5 runes, TypeScript strict, Vitest.

**Spec:** [2026-12-30-naturalist-app-explore-design.md](2026-12-30-naturalist-app-explore-design.md), step 2. The behaviour to match is the console's
`apps/management-console/src/main/resources/static/js/relationship-graph.js`.

**Checked:** a throwaway prototype of this plan ran against the live API, and every test below passed on it. It was not kept.

## Global constraints

- The client holds view state only (ADR-030 D3). Runes only. `fetch` only in `src/lib/api/`. Colours only from `app.css`.
- No new npm package. The web stays our own SVG.
- An animation never hides text: nothing fades. Reduced motion changes places at once.
- Out of scope: questions, the trail, the six-entry menu, the switch in the header (step 3), and making the names in the link list links.
- Client paths below are under `apps/naturalist-app/`. After every task, from there: `npm run check && npm run lint && npm test && npm run build`
  passes. Once, first: `npm ci --ignore-scripts`.
- **Commit only when Pat has said so.** Until then a task ends with its diff ready for review, not a commit.

## What the live API answers (2026-12-30)

- 28 webs can be reached from the swallowtail. Every focusable node answered 200, in under 30 ms after the first; none is malformed or one-way.
- **All 16 uncatalogued plants are focusable.** Only two nodes are not: the genus *Halictus* and the family Hesperiidae.
- No label meets another in any of the 28, wide or tall, so `FRAMES` stays as it is.
- With no focus the server features the swallowtail. An unknown name is a 404.

## Choices for Pat to check

Pat accepted all five as written.

1. **How circles come and go.** The design says new ones appear and others leave. Plan: new circles grow out of the chosen one as it moves; the
   ones that leave go at once, as in the console.
2. **Dashed circles.** Plan: a plant not catalogued yet moves to the centre too, as in the console. Its card says "Not catalogued yet."
3. **A genus or family** has no web of its own, so choosing it only shows its card. Plan: the card says why, "This one has no web of its own."
4. **When a web cannot be fetched.** Plan: one line under the web, "The web around Raphanus sativus could not be drawn just now. You are still
   at Pipevine Swallowtail." Choosing the circle again tries again.
5. **What a screen reader says.** Today it reads the whole card at every choice. Plan: one sentence, "California Dutchman's pipe is now in the
   centre."; the card is there to read when wanted.

## Review focus

- **A second circle chosen while the first is still being fetched:** only the last one moves, and the first leaves no stop in the history. Task 3.
- **Leaving for another screen while a web is being fetched:** the visitor is not pulled back when it arrives. Task 3.
- **A child double-taps:** one move, not two, though new circles appear under the finger. Task 2.
- **Back, or another choice, during a glide:** the circles turn from where they are, with no jump. Task 2.
- **Back after a refresh, to a web that cannot be fetched:** the current web stays and says so; the address is the one asked for, so a refresh
  tries again. Task 3.

## Traps found in the prototype

- This SvelteKit has no `noScroll` or `keepFocus`; `goto` throws on them in development. `reset: false` keeps scroll and focus, and Back
  between two such stops keeps them too.
- `goto` to the address already shown adds a second stop, and Back then seems stuck. It needs `replace` and `refreshAll`, as SvelteKit's own
  links do.
- Svelte moves the chosen circle in the page to put the centre first, and the browser drops keyboard focus when it does.
- A `Tween` whose `duration` function answers 0 can compute 0/0. Pass `duration: 0` to `set` instead.
- `{@const}` is deprecated here and fails `npm run check`; use `{const x = $derived(...)}`.

---

### Task 1: Remember the webs already seen

**Files:** Create `src/lib/api/webs.ts`, `src/lib/api/webs.test.ts`. Modify `src/lib/api/index.ts` (export `webs` and `Webs`).

**Interfaces, produced:**

```ts
export class Webs {
	constructor(load?: typeof loadGraph);                                     // loadGraph by default
	around(focus?: string, fetchFn?: typeof fetch): Promise<GraphAnswer>;
}
export const webs: Webs;                                                          // one for the tab, until it is reloaded
```

It keeps the promise, not the answer, so a fetch under way is shared. A web is kept under the name asked (none counts as a name) and under its
own `focus`. A refusal is not kept. `loadGraph` and its tests do not change.

- [ ] **Step 1: Failing tests**, with `view = { kind: 'view', view: battusWeb }` and `load = vi.fn(async () => view)`:

```ts
it('fetches a web once, under the name asked and under its focus', async () => {
	await webs.around();
	await webs.around();
	expect(await webs.around('insects/battus-philenor')).toBe(view);
	expect(load).toHaveBeenCalledOnce();
});
it('shares a fetch that is still under way', async () => {
	await Promise.all([webs.around('insects/battus-philenor'), webs.around('insects/battus-philenor')]);
	expect(load).toHaveBeenCalledOnce();
});
it.each([{ kind: 'failed' }, { kind: 'not-found' }] as const)('asks again after $kind', async (refusal) => {
	load.mockResolvedValueOnce(refusal);
	expect(await webs.around('insects/battus-philenor')).toEqual(refusal);
	expect(await webs.around('insects/battus-philenor')).toBe(view);
});
```

- [ ] **Step 2:** `npx vitest run src/lib/api/webs.test.ts` fails: no `./webs`. **Step 3: Implement. Step 4:** It passes; then the full client check.

### Task 2: The web glides

**Files:** Modify `src/lib/web.ts`, `src/lib/components/home/RelationshipWeb.svelte`, `Home.svelte`. Tests `src/lib/web.test.ts`,
`RelationshipWeb.test.ts`, `RelationshipWeb.reducedMotion.test.ts`.

**Interfaces, produced:**

```ts
export interface Spot { x: number; y: number; r: number }                       // a circle's place and radius
export type Spots = ReadonlyMap<string, Spot>;                                  // by node id
export function spotsOf(placed: Placed[], shape: Shape): Spots;
/** Where a node sets out from: its place in `from`; else, new, inside `origin` with r 0; else its place in `to`. */
export function startOf(id: string, from: Spots, to: Spots, origin: string): Spot | undefined;
/** The nodes of `to`, and no others, on their way there. */
export function glide(from: Spots, to: Spots, origin: string): (t: number) => Spots;
```

`RelationshipWeb` takes `{ view, selected, onchoose }: { view: RelationshipView; selected: string; onchoose: (id: string) => void }`; the
`bind:` goes. Until task 3, `Home` passes `onchoose={(id) => (selected = id)}`.

- [ ] **Step 1: Failing tests** in `web.test.ts`, with `VINE = 'plants/aristolochia-californica'`, `from` and `to` the wide spots of `battusWeb` and
  `pipevine`, and `vine = from.get(VINE)`:

```ts
it('starts each node where it was, a new one inside the chosen node, and drops the rest', () => {
	const start = glide(from, to, VINE)(0);
	expect(start.get(VINE)).toEqual(vine);
	expect(start.get('insects/battus-philenor')).toEqual({ x: 320, y: 226, r: 32 });
	expect(start.get('plants/pipevine-larval-monitoring')).toEqual({ x: vine.x, y: vine.y, r: 0 });
	expect([...start.keys()].sort()).toEqual(pipevine.nodes.map((n) => n.id).sort());
});
it('ends exactly where the new web is placed', () => expect(glide(from, to, VINE)(1)).toEqual(to));
it('starts a node in its own place when the new centre was not drawn before', () => {
	const elsewhere = new Map([['insects/apis-mellifera', { x: 1, y: 2, r: 3 }]]);
	expect(glide(elsewhere, to, VINE)(0)).toEqual(to);
});
```

  In `RelationshipWeb.test.ts`, where `x(name)` reads the number in a node's `transform`, and `rerender` goes from `battusWeb` to `pipevine`:

```ts
it('moves the chosen node to the centre by steps, and keeps the keyboard on it', async () => {
	const start = x(VINE_NAME);
	node(VINE_NAME).focus();
	await rerender({ view: pipevine, selected: pipevine.focus });
	expect(x(VINE_NAME)).toBe(start);
	await waitFor(() => { expect(x(VINE_NAME)).toBeLessThan(start); expect(x(VINE_NAME)).toBeGreaterThan(320); });
	expect(document.activeElement).toBe(node(VINE_NAME));
	await waitFor(() => expect(x(VINE_NAME)).toBe(320));
	expect(screen.queryByRole('button', { name: /Raphanus/ })).toBeNull();
});
it('turns back from where it is', async () => {
	const start = x(VINE_NAME);
	await rerender({ view: pipevine, selected: pipevine.focus });
	await waitFor(() => expect(x(VINE_NAME)).toBeLessThan(start - 20));
	const there = x(VINE_NAME);
	await rerender({ view: battusWeb, selected: battusWeb.focus });
	expect(Math.abs(x(VINE_NAME) - there)).toBeLessThan(40);
	await waitFor(() => expect(x(VINE_NAME)).toBe(start));
});
it('leaves the keyboard alone when it is elsewhere', async () => {
	await rerender({ view: pipevine, selected: pipevine.focus });
	expect(document.activeElement).toBe(document.body);
});
it('the second click of a double click is not a choice', async () => {
	await fireEvent.click(node(VINE_NAME), { detail: 2 });
	expect(onchoose).not.toHaveBeenCalled();
});
```

  In the reduced-motion file: after the same `rerender`, the vine's `transform` is `translate(320 226)` at once.
- [ ] **Step 2: Run, see them fail. Step 3: Implement:**
  - mix as `a * (1 - t) + b * t`, which is exact at both ends;
  - `new Tween<Spots>(…, { easing: cubicInOut })`, set in an `$effect.pre` when the placed web changes: 500 ms with `glide` as `interpolate`,
    or `duration: 0` under reduced motion or when only the shape changed (a turned phone). A `Tween` starts from its current value, which is
    what makes a choice or Back mid-glide turn smoothly;
  - which nodes and links are drawn comes from the new `view` at once; only places and radii come from the tween, through `startOf`, so a new
    node has a place before the first frame. Lines, ring, label and `labelShift` all use that place;
  - in the same effect, when the focus changed and the keyboard was inside the web: after `tick()`, focus the centre with `preventScroll: true`;
  - a click counts only when `event.detail < 2`.
- [ ] **Step 4:** Tests and the full client check pass. The other tests of `RelationshipWeb` change only in the props they pass.

### Task 3: Choosing moves, and Back returns

**Files:** Modify `src/routes/+page.ts`, `src/routes/+page.svelte`, `Home.svelte`, `SideCard.svelte`. Create `src/routes/page.test.ts`,
`src/lib/components/home/Refocus.test.ts`. Test `RelationshipWeb.test.ts`, `SideCard.test.ts`.

**Interfaces.** Consumed: tasks 1 and 2. Produced: `load` answers `{ focus: string | undefined, graph: Promise<GraphAnswer> }`, from
`webs.around(focus, fetch)`; `Home` takes `{ view: RelationshipView; missed?: string | undefined }`, `missed` being the focus the address asks for
and the page could not get (`''` when it named none).

- [ ] **Step 1: Failing tests** in `Refocus.test.ts`: mock `$app/navigation` (`goto`, `beforeNavigate`), and `webs.around` with promises the test
  settles. Each starts from `<Home view={battusWeb}>`:

  | Test | Asserts |
  |---|---|
  | rings the node at once, and moves the address when its web is there | after the click: the vine is `aria-pressed`, the card is still the swallowtail's, no `goto`. After the answer: `goto('/app/?focus=plants%2Faristolochia-californica', { reset: false, replace: false, refreshAll: false })`, once |
  | only the last chosen moves | click the vine, Enter on Aristolochic Acid I, answer the vine: no `goto`, the acid is pressed |
  | a navigation begun meanwhile wins | click the vine, run the `beforeNavigate` callback, answer the vine: no `goto` |
  | the address already shown is replaced | with the page at that address: `replace: true, refreshAll: true` |
  | stays, shows the node, and can be asked again | answer `failed`: the card is the vine's, no `goto`, the status is as in choice 4; a second click asks again |
  | a node that cannot be a focus only shows its card | with `focusable: false`: `webs.around` not called, the status is "Showing Raphanus sativus.", the card has "This one has no web of its own." |

  In `page.test.ts`, rendering `+page.svelte` on `battusWeb` and changing `data` with `rerender`:

  | Test | Asserts |
  |---|---|
  | keeps the svg and the reading depth when the web changes | the same `svg.web` element; Science still checked; the card is the vine's; the status is "California Dutchman's pipe is now in the centre." |
  | keeps the current web while the next is fetched | with a promise that never settles, the card is still the swallowtail's |
  | keeps the current web when the next cannot be had | for `plants/raphanus-sativus`, the status of choice 4 and the radish's card |
  | says so for a web it does not hold | for `insects/apis-mellifera`, "That web could not be drawn just now. You are still at Pipevine Swallowtail." |
  | drops an answer that comes too late | an earlier promise settling after a later one changes nothing |

- [ ] **Step 2: Run, see them fail. Step 3: Implement:**
  - **page:** `{#key}` and `{#await}` go. An `$effect` on `data` awaits the promise, and its clean-up makes a late answer count for nothing. A web
    replaces what is shown. A refusal replaces it only when there is no web yet, else it sets `missed`. The three status texts stay as they are;
  - **Home, state:** `selected` and `failed` are `$derived` from `view` and `missed`, and are assigned to by a choice, so the next web resets
    them. `pending` is the circle being fetched; the web gets `pending ?? selected` as `selected`, so the ring answers at once and the card changes once;
  - **Home, choosing:** the pending circle again does nothing. The centre, or a node with `focusable: false`, cancels what is pending and shows its card.
    Any other becomes `pending`, then `webs.around(id)`; if it is still `pending`, a web leads to `goto` and a refusal sets `selected` and
    `failed`. `beforeNavigate` clears `pending`;
  - **Home, status:** one `role="status"` in the panel's foot, seen only when a web failed, else for screen readers only;
  - **SideCard:** `aria-live` goes, now that the status speaks. The line of choice 3 shows when the node is not the focus and `focusable` is false. The
    photo sits in `{#key node.photo}`, so one organism's picture never stands under the next one's name while it loads. "Follow this thread"
    stays an ordinary link; it is now seen only after a failure, as a way to try again.
- [ ] **Step 4: Change the three tests that pinned "a tap only selects"**, all in `RelationshipWeb.test.ts`, and no others: the two on selecting (click,
  Enter) become the first two rows above; "Follow this thread" asserts the same `href` on a `SideCard` rendered with the swallowtail.
- [ ] **Step 5:** Tests and the full client check pass.

### Task 4: Beside the console, and Pat's word

**Files:** Modify `apps/naturalist-app/CLAUDE.md`, `docs/plans/README.md`, the design's status line.

- [ ] **Step 1: Docs.** `CLAUDE.md` gains: webs come through `webs`, never `loadGraph`, from a screen; the page keeps the last web until the next
  arrives; moves inside the web use `goto` with `reset: false`; `glide` is the one place that says how circles move.
- [ ] **Step 2:** `docker build --target app .` succeeds.
- [ ] **Step 3: In a browser, against the running API,** at 1280 and 375 px, beside the console's graph at `/`:
  - swallowtail → pipevine → Aristolochic Acid I by circles alone; Back twice retraces both; Forward too;
  - the Network panel shows one graph request for each web, and none on Back;
  - the same by keyboard alone (Tab, Enter, Alt+Left), and with VoiceOver, which says the new centre once;
  - with reduced motion; with the network off (choice 4), then on again; *Halictus*, from *Cosmos bipinnatus*;
  - on a phone or its simulator, quick double taps: this is not proven by the tests, because a touch browser may count taps differently.
- [ ] **Step 4:** Show Pat. **Step 2 is done when Pat has tried it and says it is right**; what they name is fixed first.
