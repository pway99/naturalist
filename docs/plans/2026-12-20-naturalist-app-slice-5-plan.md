# The naturalist app, slice 5: the key as a game

Status: proposed (2026-12-20), waiting on Pat's decisions below. Nothing is built. Design:
[`2026-12-20-naturalist-app-design.md`](2026-12-20-naturalist-app-design.md), slice 5 ("Depends on the couplet model
being available through an api"); decisions: [ADR-030](../adr/ADR-030-naturalist-app-static-client.md) (D3: "which
step of a key is showing" is view state; D4 as amended in slice 2); the slice before:
[slice 4](2026-12-20-naturalist-app-slice-4-plan.md) (on main as `73dedf787`).

## Goal

A child can walk a dichotomous key in the app, one question per screen, and end on what they found. The screen is
`identify.jpg`: "Who's on the leaf?", a progress trail, a big picture, one question ("Count the legs. How many?"), a
line of help, and two big answers to tap, with back and restart. It ends on a result card.

Pat asked for two things here: keep the logic out of presentation, and make it more interactive for his kids. So the
key is the domain's data, served whole by the API, and the client does no more than show the step the child is on. The
game is in how it feels: big targets, pictures, clues collected along the way, a found-it moment at the end, and no way
to lose.

Done when:

- `/app/key` lists the keys there are (one today) and `/app/key/<key>` walks one: one couplet per screen, each answer a
  big button with its words and, where the key has one, a photo; back, restart, and the progress trail;
- the four reading depths (Q5: Wonder / Relationships / How it works / Science) switch the words of the question, the
  help and the answers, Wonder first;
- the answers chosen so far are kept in the URL, so a refresh, the browser's back button and a shared link all keep
  the walk;
- the walk ends on one of three results, each said in words a child reads: a catalogued group ("You found a beetle!",
  its names, its description at the chosen depth, and a way to its page), a group the catalogue does not hold yet
  ("not catalogued yet", with its EOL page: an invitation, never a dead end), or "the key stops here" (with a way to
  identify by photo);
- the insect orders screen's "Is my bug one of these?" (deferred by slice 4) opens the key;
- the OpenAPI document and the client's types include the new routes, and every existing test passes.

## Findings: what the domain holds today

Read from the code (2026-12-20). **There is no couplet model.** Nothing in `src/main` declares a couplet, a lead or a
key, and no console page walks one:

| What | Where | What it means for this slice |
|---|---|---|
| The couplet model as a plan | [`identification.md`](identification.md), Phase 2: an `InsectIdentification` aggregate with "couplet / choice / step / scope value objects", a JSON-fed key "seeded with ~30 couplets covering the common North American orders"; FU-3 in `docs/pressure-test/battus-philenor/99-followups.md` | A sketch from 2026-05, never built. Its session aggregate (the running walk, concluded into an observation) is not needed here: in the app the walk is view state (D3), and saving it is a write (slice 6). Its couplet idea is what this slice builds. |
| `/identify` | `identification-console` | Vision only: a photo goes to the model. It is not a key and holds no couplets. |
| Field marks | `InsectFeature` (`insect-features.json`): free text per rank, e.g. Diptera "halteres", Lepidoptera "scaled wings", Coleoptera "hardened elytra" | Not couplets: open text, one-sided (no "or else"), and sparse. Six of the eight orders have marks; Neuroptera and Odonata have none, Hymenoptera and Blattodea only "complete/incomplete metamorphosis". A key cannot be derived from them (decision 2). |
| The catalogue a key ends in | insects: Blattodea, Coleoptera, Diptera, Hemiptera, Hymenoptera, Lepidoptera, Neuroptera, Odonata; arachnids: Araneae, Opiliones, Pseudoscorpiones, Mesostigmata | The mockup's first couplet (six legs or eight) crosses from insects to arachnids, so the key belongs to neither organism domain (decision 1). Mantodea and Orthoptera are not catalogued. |
| A result's names and description | catalog's `RelationshipGraph.describe(Set<EntityRef>)`: a `NodeSummary` per ref (label, scientific name, four-level `Description`), one call per domain | The result card reads what the graph's side card reads, with no new cross-domain read. |
| A result's link | catalog's `AppRefLinker` (insects: species only, `/app/insects/<slug>`), else the console's `EntityRefLinker`, as `AppGraphQuery` composes them | An order has no app link yet; `InsectsAppLinker` gains one (decision 8). |
| Storage in production | Curated data reaches Postgres through `apps/test-db-seeder` (`DeploymentDbInitializer`, the `db-init` image), one `<Domain>Seeding` per domain with a schema file, as `CladesSeeding` does | A key needs the full stack (JSON catalogue, mock, rdbms adapter, schema, seeder), which is why this slice splits in two (decision 3). |

What is missing, so it is built here: the key's records, their storage in both adapters, a public query, a read model
for the app, its routes, and the first key's content.

## Scope

Two PRs (decision 3). 5a lands the model with no client; 5b the routes and the game.

### 5a. The key in the domain

In the identification domain (decision 1), a sub-context `com.naturalist.identification.key`. Names are proposals;
"key" alone is avoided in type names, since it means a map key everywhere else, and no name may read as a credential
(`[a-z0-9]+[-_]api[-_]?key` must stay clean, so never `identification-api-key` or `api_key`).

- **`identification-api`**:
  - `DichotomousKeyName`, `CoupletName` (`EntityName`s; in identification-api, since no other domain refers to them).
  - `DichotomousKeyInfo` (`NamedEntity<DichotomousKeyName>`): `title` (Wonder words: "Who's on the leaf?"),
    `introduction` (`Description`), `first` (`CoupletName`), `photo` (`PhotoId`, nullable: the picture on the list).
  - `Couplet` (`NamedEntity<CoupletName>`): `key` (`DichotomousKeyName`, FK), `question` (`Description`), `help`
    (`Description`, "Legs grow from the middle part of the body. Count both sides."), `leads` (two, decision 5).
  - `Lead` (`ValueObject`, nested in `Couplet`: owned by it alone, no identity): `answer` (`Description`), `photo`
    (`PhotoId`, nullable: a catalogue photo that shows the trait, decision 7), and exactly one of `next`
    (`CoupletName`) or `result` (`KeyResult`).
  - `KeyResult` (`ValueObject`, sealed): `Catalogued(EntityRef ref)`, `NotCatalogued(String scientificName, String
    commonName, EolPageId eolPage)`, `KeyEnds(Description note)` (decision 6).
  - `DichotomousKey` (`ReadModel`): the info and its couplets, assembled by a package-private factory. Its invariants
    are the key's shape: the first couplet is in the key, every `next` names a couplet of the same key, every couplet
    is reachable from the first, there is no cycle, and every lead has exactly one of `next` or `result`. A malformed
    key in storage is observed by whoever reads it (rule 26), and the seeder's contract test fails on it.
  - `KeyQuery` (N=1 collapse: one top-level interface): `getByName(DichotomousKeyName)` → `Optional<DichotomousKey>`
    (bounded: one key, decision 4), `keys(PageRequest)` → a page of `DichotomousKeyInfo` (the list is not bounded, so
    it pages).
  - `KeyViews` / `KeyViewQuery` (the views namespace, as insects'): `keyView(name, linker)` → `Optional<KeyView>`;
    `keyCards(PageRequest)` → `KeyCards`. Every part a top-level `ReadModel` (ADR-013: each identifies or projects an
    entity; springdoc names nested records by simple name):
    - `KeyView(slug, title, introduction, first, couplets)`;
    - `KeyCoupletView(slug, question, help, leads, depth (its distance from the first couplet, for the trail))`;
    - `KeyLeadView(answer, photo, next (slug or null), result (nullable))`;
    - `KeyResultView(kind (`catalogued`, `not-catalogued`, `ends`, lowercase words as slice 4's `growth.kind`),
      label, scientificName, description (`Description`, nullable), url (nullable: the page the API names), eolPage
      (nullable))`;
    - `KeyCard(slug, title, introduction, photo)`, `KeyCards(cards, pageNumber, hasMore)`.
- **`identification-core`**: `KeyQueryImpl` (thin), `DichotomousKeyFactory`, `KeyViewQueryImpl`, which reads the key
  once, then every catalogued result's summary in one `RelationshipGraph.describe(refs)` (one call per domain, so the
  N+1 gate sees no fan-out), and words each result. `KeyViewQueryImpl` names no domain: a result's link comes from the
  link function the caller passes (5b), as the kernel `GraphQuery` takes one.
- **`identification-repository-test`** (new module): `DichotomousKeyInfoTestEntitySource`, `CoupletTestEntitySource`
  (FK to its key), the JSON catalogue (`identification/key/dichotomous-keys.json`, `couplets.json`), the mocks and the
  contract tests (`*EntityRepositoryTest`, three cases per select). The JSON holds the first key (below).
- **`identification-repository-rdbms`** (new module): `identification-key.sql` (`dichotomous_key`, `couplet`, `lead`
  with its result columns, soft references to the catalogue by `<domain>/<slug>` and to photos by id, no FK across
  domains), Dbos, mappers, `*RepositoryRdbms`, the schema-drift IT. The seeder gains `IdentificationSeeding` and a
  migration that adds the tables to an existing database, as clades did.
- **`identification-test-context`**: serves `KeyQuery` and `KeyViewQuery` to other tests.
- **Root `CLAUDE.md`**: the DAG lines for the two new modules; `domains/identification/CLAUDE.md`: the key's
  vocabulary.

### 5b. The routes and the game

- **`identification-rest-api`** (new module, the domain's first; DAG: `identification-api`, catalog (`AppRefLinker`,
  `EntityRefLinker`), framework, identifiers, spring-web, spring-webmvc, spring-context; `identification-test-context`
  in its tests only), composed by `apps/naturalist-rest-api`:
  - `KeyRestController`, `@RestApi`: `GET /api/v1/keys?page=N` (`KeyCards`, `PageRequest.console`) and
    `GET /api/v1/keys/{slug}` (`KeyView`; a malformed or unknown slug a `404` problem it builds itself, as
    `InsectSpeciesRestController` does). Both the same for everyone, `Cache-Control: no-cache`.
  - The link function: each `AppRefLinker`, else the console's `EntityRefLinker`, as `AppGraphQuery` composes them.
    The rest-api passes it to `KeyViewQuery.keyView`; it builds no shape of its own (D4).
- **`insects-rest-api`**: `InsectsAppLinker` links an insect order to `/app/insects?order=<slug>` (decision 8). The
  graph then sends an order to the orders screen too; its test says so.
- **Security**: `GET /api/v1/keys/**` `permitAll` in `SecurityConfiguration`; `ApiSecurityTest` (anonymous `200`).
- **The client**:
  - Routes (decision 9): `src/routes/key/+page.ts` (the list, `loadKeys(page)`) and `src/routes/key/[key]/+page.ts`
    (`loadKey(slug)`), both in `src/lib/api/`. The walk is the URL: `/app/key/who-is-on-the-leaf?path=0.1.0`, each
    digit the lead taken at a step, so the browser's back button is the key's back. The client turns the path into the
    current couplet by following `next` slugs: that is "which step of a key is showing" (D3); it decides nothing.
  - Components in `src/lib/components/key/`:
    - `KeyList`: a card per key, its photo and introduction.
    - `KeyWalk`: owns the path; shows `CoupletScreen` or `KeyResult`; back (one step), restart (with "Start again?"
      only when more than two steps would be lost).
    - `CoupletScreen`: the trail (`ClueTrail`), the key's picture or the leads' photos, the question as the heading,
      the help line, and a big `LeadButton` per answer. Keyboard: `1` and `2` choose, `Backspace` goes back. A tap
      target at least 64 px tall, the answer's number in a circle as in the mockup.
    - `ClueTrail`: the answers taken so far, each a small chip ("six legs", "scaled wings"), collected as the child
      goes. Tapping a chip goes back to that step. This is the "clues found" of the game, and it doubles as the
      progress trail.
    - `MagnifierTip`: "Not sure? Look closely" opens the couplet's help at the next depth up, so a child who is stuck
      reads more, never a wrong-answer message.
    - `KeyResult`: the found-it card. Catalogued: the label ("You found a … !"), the scientific name, the description at
      the chosen depth, the clue chips that led there, and its way on: the API's `url` (the orders screen or a species
      card in the app, else a console page), plus "Try another" (restart). Not catalogued: "Nobody has added this group
      yet", the names, the EOL page, and "Tell us about it" to `/identify` (the console). Key ends: the note, and the
      same way to `/identify`.
  - The depth pills from the species card, the same component, Wonder first, kept for the visit.
  - Motion: each new screen slides in and the result card's "found it" stamp lands; none under reduced motion, where
    the screen simply changes. No sound.
  - The orders screen's "Is my bug one of these?" opens `/app/key` (slice 4 drew nothing before it worked).
  - Fixtures recorded from the running API, as before.
- **Tests**:
  - 5a: the contract tests for both repositories in both adapters; `DichotomousKey`'s invariants (a cycle, an
    unreachable couplet, a dangling `next`, a lead with both or neither); `KeyQueryImplTest`; `KeyViewQueryImplTest`
    (the three result kinds, one `describe` call for all the catalogued results, under the N+1 gate); the seeded key
    is well formed (the whole JSON catalogue through the invariants); the schema-drift IT; the migration IT.
  - 5b: `KeyRestControllerTest` (a key, the list, a second page, a malformed and an unknown slug, the cache header);
    `ApiSecurityTest`; `InsectsAppLinkerTest` (an order); the OpenAPI document; `RestApiBoundaryComplianceTest` covers
    the new module unchanged. Vitest: `loadKey` and `loadKeys`; the path to the couplet (a valid path, a path past a
    result, a path with a bad digit, each answered by showing the last good step); back, restart and its prompt; a
    chip going back; the depth pills; the three result cards; keyboard; reduced motion.

### The first key: a draft for Pat to check

The content is the slice's real risk: it must be right for a biologist and readable by a six-year-old. Wonder
wording below; the other three depths are written in 5a for Pat to review in the JSON. Each couplet is about an adult
animal; young ones (caterpillars, nymphs) are a second key, later.

"Who's on the leaf?" (small animals with jointed legs):

1. Count the legs. How many? **Six** → 2. **Eight** → A1.
2. Look at its back. **Two hard, shiny wing cases meet in a straight line down the middle** → Coleoptera. **No hard
   cases** → 3.
3. Look at the wings. **Big wings covered in tiny coloured scales, like dust** → Lepidoptera. **No scales** → 4.
4. Count the wings. **Two wings, with tiny knobs behind them** → Diptera. **Four wings, or none you can see** → 5.
5. Look at its mouth. **A sharp beak, like a straw, tucked under its body** → Hemiptera. **No beak** → 6.
6. Look at its middle. **A very thin waist between the middle and the back** → Hymenoptera. **No thin waist** → 7.
7. **A long thin body, huge eyes and four long wings** → Odonata. **Not like that** → 8.
8. **Four clear, lacy wings held like a roof over its back** → Neuroptera. **Not like that** → 9.
9. **A flat, oval body with its head hidden under a shield, and long feelers** → Blattodea. **Not like that** → 10.
10. **Big back legs for jumping** → Orthoptera, not catalogued yet. **No jumping legs** → 11.
11. **Front legs folded as if praying, and a triangle head** → Mantodea, not catalogued yet. **Not like that** → the key
    stops here.

A1. **Two pincers in front, like a tiny scorpion with no tail** → Pseudoscorpiones. **No pincers** → A2.
A2. **Two body parts with a narrow waist between** → Araneae. **One oval body** → A3.
A3. **Legs much longer than its body** → Opiliones. **Tiny, smaller than a pinhead, with short legs** → Mesostigmata.

For Pat's eye: A3 sends every mite to Mesostigmata, the one mite order the catalogue holds, though most mites on a
leaf belong to other orders; the result can say "a mite" and name the order as "one kind of mite". Blattodea includes
termites, which 9 does not describe. The EOL pages for Orthoptera and Mantodea are looked up in the imported release
in 5a, not written from memory.

### Deferred, and where it goes

| Part | Why not now | Goes with |
|---|---|---|
| "Add to my journal" on the result | a write | slice 6 (first write), which then saves the walk's clues as the sighting's notes |
| Keys below order (families of beetles), a key for young stages, plant keys | one key first | more JSON rows, no code |
| Starting a key part-way (the roadmap's scope: "begin at Coleoptera") | nothing asks for it yet | a key per group, linked from that group's page |
| Illustrations drawn for the traits | catalogue photos first | an artist, or photos picked per lead |
| A console page for the key (for admins to read and check it) | the app is the reader | the admin portal, if Pat wants one |
| Saving a child's progress or a score | no scores (decision 10); a walk is view state | never, unless Pat asks |

## Tasks

5a, one PR, in this order; each leaves the build green:

1. **Names and records.** `DichotomousKeyName`, `CoupletName`, `DichotomousKeyInfo`, `Couplet` with `Lead`,
   `KeyResult`; their tests.
2. **The test store.** `identification-repository-test`: sources, JSON (the first key), mocks, contract tests.
3. **The read model and query.** `DichotomousKey` and its invariants, the factory, `KeyQuery`, `KeyQueryImpl`; the
   seeded key checked whole.
4. **Postgres.** `identification-repository-rdbms`, the schema, the seeder and its migration, the ITs.
5. **The views.** `KeyViews`, `KeyViewQuery`, `KeyViewQueryImpl`; the test context; their tests.
6. **Docs.** Root `CLAUDE.md` (module layout and DAG), `domains/identification/CLAUDE.md`, this plan's status.

5b, one PR:

1. **The route.** `identification-rest-api`, `KeyRestController`, the link function; composed in
   `naturalist-rest-api`; security; tests; the OpenAPI document rewritten.
2. **Orders link.** `InsectsAppLinker` for an order.
3. **The client.** Routes, `loadKey`, `loadKeys`, the components, the orders screen's link, fixtures, tests;
   `apps/naturalist-app/CLAUDE.md` if a rule changes.
4. **Docs.** This plan's as-built notes; the design's slice 5 line; `docs/plans/README.md`.

## Verification before each PR

As slice 4: the client's `npm ci --ignore-scripts && npm run check && npm run lint && npm test && npm run build`
(5b); `mvn verify -pl <changed modules> -amd` with the worktree's own `-Dmaven.repo.local=<worktree>/temp/m2`;
`mvn install -DskipTests && mvn rewrite:run` (same repo flag), the diff reviewed and every marker fixed by hand; the
credential and version greps; `docker build --target app .` and `--target db-init .` (5a adds a seeding). By hand:
the seeder on a fresh database and the migration on an existing one (5a); `/app/key` signed out on a phone width,
every lead of the key walked to its end, back, restart, a chip, a refresh mid-walk, the depths, reduced motion, and
the orders screen's link (5b). The observability reviewer is on hold.

## Decisions for Pat

Each with a recommendation.

1. **Where the key lives.** A key crosses organism domains (six legs or eight), so it cannot live in insects or
   arachnids. Options: (a) the identification domain, as a second way to identify beside the vision pipeline, in its
   own sub-context; (b) a new `keys` domain with its own five modules; (c) one key per organism domain with a
   "which domain" couplet in `naturalist-rest-api`. **Recommendation: (a).** The roadmap already put keys under
   identification, the domain names no organism domain in code (a result is a catalog `EntityRef`, as a receiver's
   answer is), and it adds two modules where (b) adds five. (c) splits one walk across domains and puts a couplet in
   the composition layer.
2. **Curated, not derived.** **Recommendation: the key is written by hand as data,** reviewed like the catalogue.
   Deriving couplets from field marks is not possible today (open text, one-sided, two orders with none), and having
   the model write a key is the oracle ADR-009 rejects. A later admin tool could draft couplets for review.
3. **Two PRs.** The model with its full storage stack is already near ADR-019's 400 lines before any client.
   **Recommendation: 5a (the key in the domain, no route) then 5b (routes and game).** The alternative is a
   mock-only 5a that production cannot serve, which leaves `db-init` and the rdbms adapter for later; it saves
   nothing, since 5b cannot ship without them.
4. **The whole key in one answer.** **Recommendation: `GET /api/v1/keys/{slug}` answers the whole key,** and the client
   follows `next` slugs. A key is one bounded aggregate (tens of couplets), so the paging rule does not apply to it;
   the list of keys pages. A tap costs no round trip on a phone in the garden, and D3 names "which step of a key is
   showing" as the client's. The alternative, a couplet per request, is a network call per tap and still leaves the
   same pointer-following to the client.
5. **Two leads per couplet.** **Recommendation: exactly two in this slice,** since it is a dichotomous key and the
   mockup draws two. Couplets 10 and 11 show the cost: jumping legs, praying legs and neither would read better as one
   question with three answers. Allowing two to four later is a change to the couplet's count check and the client's
   layout only.
6. **How a key ends.** **Recommendation: three results:** a catalogued group (`EntityRef`), a group not catalogued yet
   (names and EOL page, shown as an invitation, Pat's "encourage discovery"), and "the key stops here" (a note and the
   way to `/identify`). Never a hidden branch.
7. **Pictures.** The mockup draws an illustration; there are none. **Recommendation: a lead may carry a catalogue
   photo (`PhotoId`) picked by hand in the JSON, and a key one for its list card;** a lead without one shows its words
   in a bigger button. Drawn illustrations later.
8. **Where a result leads.** **Recommendation: the same linkers as the graph,** so the API names the page; and an
   insect order now links in the app to `/app/insects?order=<slug>`, which also changes where the home web sends an
   order (to the app's orders screen, not the console's order page). The alternative keeps the graph unchanged and
   gives the key its own link rule, which is two rules for one page.
9. **The client's path.** **Recommendation: `/app/key` and `/app/key/<key>?path=…`,** the walk in the URL. The
   alternative is `/app/identify`, which the swap will want for the photo identification.
10. **What makes it a game.** **Recommendation:** clue chips collected along the way and tappable to go back, big
    pictured answers, a "look closely" help that reads deeper instead of saying "wrong", a found-it card with the clues
    that led there, and a "Try another". **No points, timers, streaks or lose state:** the key rewards looking, and a
    child who answers wrongly lands on a real animal with a way back. Pat may want more (a sticker book of groups
    found, kept on the device), which would be view state kept in local storage, a later slice.
11. **The first key's content.** **Recommendation: the draft above,** checked by Pat before 5a's JSON is final,
    including the mite and termite caveats. Adult animals only.
12. **The result's words.** **Recommendation: from catalog's `RelationshipGraph.describe`,** the same names and
    four-level description the home web's side card shows, read in one call per domain. The key holds only the ref, so
    a renamed group shows its new name everywhere at once.
