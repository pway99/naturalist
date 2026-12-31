# Step 3, Explore: implementation plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Status:** approved by Pat on 2026-12-30, as written: choice 1 as Pat decided it, choices 2, 3 and 4 as recommended. PR A merged (PR 132); PR B
merged (PR 133); PR C built, not yet tried by Pat.

**Goal:** A visitor moves through the graph by answering "Where to next?", and every organism invites them outside.

**Architecture:** The catalog kernel turns the links around an organism into an ordered list of questions, worded at four levels, inside
`RelationshipView`. The client draws them, keeps the trail in the browser's history, and holds one remembered reading level in the header.
Two content corrections go first, with a hand-run migration for databases that already exist.

**Tech stack:** Java records and the catalog kernel, PostgreSQL, SvelteKit 3, Svelte 5 runes, TypeScript strict, Vitest.

**Spec:** [2026-12-30-naturalist-app-explore-design.md](2026-12-30-naturalist-app-explore-design.md), step 3, "Where to next", "The menu", "The four levels".

"(call)" marks a choice made in writing this plan, open to correction.

## Choices for Pat

All four are settled. The words in choices 2 and 3 are the approved words: use them exactly.

### 1. Where the level switch goes: decided (Pat, 2026-12-30)

**A small control in the header bar, always in reach.** It replaces the wide switch above the side card. As planned:

| Screen | What Pat will see |
|---|---|
| Every screen | A drop-down at the right of the bar showing the level in use, "Relationships ▾". One tap opens the four |
| Explore, species card | The wide switch goes. The words change in place when a level is picked |
| Insect orders | The chosen order's description follows the level. Today it shows only the Wonder text |
| Phone | The drop-down stands in the bar beside Menu, not inside it |

Three details are calls:

- **The bar stays at the top while the page scrolls.** Without that the control is out of reach halfway down a card.
- **On a phone the bar shows the logo without the words "The Backyard Naturalist".** Logo, name, level and Menu do not fit 375 px in one line.
- **It is the browser's own drop-down** (`<select>`), so a phone opens its familiar picker and the keyboard works with nothing written.

### 2. The words of the questions

Edit any cell. "Young" and "larvae" are used throughout, because a ladybird's or a bee's young are not caterpillars. The rows are in the
order the questions appear: what leads furthest first.

**Recommended: accept the table.** The alternative, "its caterpillar" for butterflies and moths only, would need the insects domain to supply a word
for each insect. It can be added later.

| # | Link, asked from | Wonder | Relationships | How it works | Science |
|---|---|---|---|---|---|
| 1 | larva eats, the insect | What do its babies eat? | What do its young eat? | Which plants do its larvae feed on? | What are its larval host plants? |
| 2 | nectar, the insect | Where does it go for a sweet drink? | Where does it drink nectar? | Which flowers do the adults visit for nectar? | What are its adult nectar sources? |
| 3 | armour, the insect | How does it stay safe? | How does it protect itself? | Which chemicals does it store for defence? | Which defensive compounds does it sequester? |
| 4 | makes, the plant | What does it make inside? | What does it make? | Which chemicals does it make? | Which compounds does it synthesise? |
| 5 | armour, the chemical | Who borrows it to stay safe? | Who borrows it for protection? | Which insects store it as a defence? | Which insects sequester it? |
| 6 | larva eats, the plant | Whose babies eat it? | Whose young eat it? | Which insects' larvae feed on it? | Which insects use it as a larval host? |
| 7 | nectar, the plant | Who comes for a sweet drink? | Who drinks its nectar? | Which insects visit its flowers for nectar? | Which adult insects take nectar from it? |
| 8 | makes, the chemical | Who makes it? | Which plant makes it? | Which plants make this chemical? | Which plants synthesise it? |
| 9 | contains, the product | What is inside it? | What is in it? | Which chemicals does it contain? | What are its active compounds? |
| 10 | contains, the chemical | What is it used in? | Which products contain it? | Which garden products contain it? | Which products are formulated with it? |
| 11 | protected by, the plant | How do we help it? | How do we look after it? | What garden work protects it? | Which management practices protect it? |
| 12 | protected by, the garden work | Who does this help? | What does this protect? | Which plants does this work protect? | Which plants does this practice protect? |

The invitations. The second sentence of "not explored yet" shows only for something a naturalist can see outdoors:

| When | Wonder | Relationships | How it works | Science |
|---|---|---|---|---|
| Not explored yet | We don't know who it lives with yet. | This one is not explored yet. | No links are recorded for it yet. | No relationships are catalogued for it yet. |
| … and outdoors | Watch one! What is it doing? | Watch one for a while. What does it eat, and who visits it? | Watch one, and note what it feeds on and what visits it. | A timed watch of its feeding and its visitors would be a first record. |
| Not catalogued yet | This one is not in our book yet. Can you find one? | Not catalogued yet. We know what it is linked to, and little more. | Not catalogued yet. We hold its name and its links, but no description. | Not catalogued yet. Only its name and its links are held. |

Fixed at every level (call): "Where to next?", "Have you seen one?", "Record a sighting", "Watch a place", "Your trail".

### 3. The two content corrections

**The mimics.** The two pages disagree at How it works. The insect's own records say in several places that no mimics have evolved in California.
**Recommended:** replace one sentence on each page.

| Page | Now | Proposed |
|---|---|---|
| California Pipevine | This chemical defence is mimicked by several co-occurring butterfly species (Spicebush Swallowtail, Black Swallowtail). | Elsewhere in the butterfly's range, harmless species such as the Spicebush Swallowtail and Black Swallowtail copy its warning colours. In California none is known to. |
| Pipevine Swallowtail | Adults exhibit iridescent blue hindwing colouration that serves as a warning signal reinforced by multiple unrelated species mimicking the pattern (Battus mimicry complex including Papilio troilus and Limenitis arthemis). | Adults exhibit iridescent blue hindwing colouration that serves as a warning signal. Elsewhere in its range unrelated species copy the pattern (the Battus mimicry complex, including Papilio troilus and Limenitis arthemis); no mimics have evolved in California. |

**"Stores as armour".** Today it is four life-stage texts joined, most of it not about armour. The full current text is in the
[appendix](#appendix-the-current-stores-as-armour-text). **Recommended:** a short text of its own, using only facts already in the catalogue.

| Level | Now | Proposed |
|---|---|---|
| Wonder | 84 words | The caterpillar eats leaves that taste horrible. The horrible taste stays in its body, even when it is a butterfly. Birds learn to leave it alone. |
| Relationships | 196 words | The caterpillars eat pipevine leaves and keep the plant's poison in their bodies. It stays with them in the chrysalis and in the butterfly, and the mother passes some into her eggs. Birds that taste one learn to leave the rest alone. |
| How it works | 258 words | The larvae take aristolochic acids from Aristolochia leaves and keep them, a process called sequestration. The acids survive the change from caterpillar to butterfly, and the female passes some into her eggs, so every stage is defended. Red eggs, red-spiked caterpillars and blue-sheened wings warn predators. Only the chrysalis hides instead. |
| Science | 367 words | Larvae sequester aristolochic acids I and II from Aristolochia foliage into hemolymph and integument. The compounds are retained through metamorphosis, expressed in adult wing scales, hemolymph and integument, and transferred maternally to the egg chorion, so all four stages are defended. Eggs, larvae and adults are aposematic; the pupa is cryptic but still defended. Naive avian predators show strong aversive learning after a first encounter. |

### 4. What comes first on a phone

On a wide screen the web stays left, the card right, and the questions run underneath. On a phone they stack.

| Order | For | Against |
|---|---|---|
| **Card, questions, web (recommended)** | The organism and its questions come first, and a child can go on by questions alone | The web, which Pat likes, is further down |
| Web, card, questions (as today, and in the design's sketch) | Opens on the picture | The web is about 350 px tall and the card about 700, so the questions start more than a screen down |

## Global constraints

- The server decides and the client draws (ADR-030 D3): which questions, their order, their words, and whether a sighting makes sense.
- No new npm package. Runes only. `fetch` only in `src/lib/api/`. Colours are tokens in `src/lib/app.css`.
- An uncatalogued organism is an invitation, never hidden. No list is cut short.
- Private place names never appear in public text, tests, fixtures or messages. Never name a credential.
- Exploring calls no language model. No new public route: `GET /api/v1/graph` answers more, not elsewhere.
- **Commit, push, open a PR or merge only on Pat's word. Nothing runs against Pat's database without it.**
- Every Maven install here uses `-Dmaven.repo.local=<worktree>/temp/m2`.
- **Java gate**, per PR: `mvn install -DskipTests`, `mvn verify`, `mvn rewrite:run`, the credential and version greps, then the `observability-reviewer`.
  PR B changes a kernel, so its verify is of the whole reactor.
- **Client gate**, per task, in `apps/naturalist-app`: `npm run check && npm run lint && npm test && npm run build`.
- Out of scope: clues (step 4), places (step 5), notes (step 6), search, and any change to the console's own graph but the one in "Logic to move".

## Logic to move

Pat's rule for every slice: a rule a second front end would have to repeat moves out of the console to its domain's api and core, in the PR
before the screen, and the console loses its copy.

| Rule | Where it is now | Where it goes | When |
|---|---|---|---|
| Which entries can be recorded as a sighting | twice in `management-console`: `home.jte` and `relationship-graph.js`. Both offer it for anything not catalogued, a chemical included | the decision: ecology-api and ecology-core. The address: ecology-console | Task 4 |
| Which questions an entry has, their order and words | nowhere yet | catalog kernel | Task 3 |
| Why an insect is protected by a compound | insects-core already | stays; its rule is corrected | Task 1 |

Looked at and left: the console's own checks of `?focus=` and `?zone=` (reading a request), and `GraphView` (its JSON shape, which gains only `sightingUrl`). The zone rules in
`ZoneScopedGraphQuery` and `ZoneOverlay` move with step 5, as the design says. Task by task, whoever builds this keeps looking, and adds what they
find to the list in the [shell plan](2026-12-29-naturalist-app-shell-plan.md#logic-found-in-the-presentation-layer).

## Review focus

- **An organism with no links** (most catalogued insects today): the "not explored yet" invitation, not an empty heading. Tasks 3 and 7.
- **A question chosen while the network fails:** the visitor stays, is told, and the same question tries again. Task 7.
- **Refresh, or Back after a loop** (swallowtail, pipevine, acid, swallowtail): the trail matches the organism shown. Task 8.
- **Storage blocked or holding an unknown level:** the app opens on Relationships and the control still works. Task 5.
- **A chemical, product or garden task in the centre:** no "Have you seen one?". Tasks 4 and 7.

## Pull requests

Three, in this order (call). Each ships alone and keeps the app working.

| PR | Tasks | Why apart |
|---|---|---|
| A. The words are right | 1, 2 | Catalogue text and a migration, with no screen to review |
| B. The server asks | 3, 4 | Kernel and API. The client only gains types and fixtures |
| C. Explore | 5 to 9 | Client only |

**Existing databases (call).** Fresh ones are seeded from the corrected files. Pat's gets the migration of task 2, by the runbook, after a dump and on
Pat's word. It must run before PR A's version first starts, because `db-init` refuses a database with missing columns.

**Run the [text catch-up](2026-12-30-catalogue-text-catch-up-plan.md) first.** It recognises a cell by its exact old text. If this
migration changed the swallowtail's text before it, the catch-up would leave that cell alone, private place name included. This one replaces single
sentences, so it works either way round. If the order is ever reversed, the catch-up's list must be made again.

## What the live data says (2026-12-30)

- The path of "done" exists: swallowtail, one answer to question 1, pipevine, two answers to question 4, Aristolochic Acid I, one answer to
  question 5, swallowtail.
- No organism has more than three questions. The longest list of answers is six.
- An insect's links of one kind share one `why`, so it is shown once. A plant's `makes` and `protected by` links each have their own, shown with
  the answer (corrected in PR B: `fixtures/pipevine.ts` has both). `contains` has none.
- Genera and families (*Halictus*, Syrphidae) are answers but cannot be a centre. They open their console page.
- **The committed fixtures `battus-web.ts` and `vanessa-web.ts` hold a place name the November clean-up removed,** because they were recorded from
  a database that has not caught up. Task 4 records them again from the files.

---

## PR A: the words are right

### Task 1: The armour text and the mimics

**Files**
- Modify `domains/insects/insects-api/.../lifestage/StageChemistryRole.java`, `insects-core/.../catalog/InsectsRelations.java`.
- Modify `insects-repository-rdbms`: `schema/insects.sql` (`insect_life_stage`), `InsectLifeStageDbo.java`, `InsectLifeStageMapper.java`.
- Modify data: `insects/life-stages.json` (`battus-philenor-larva`), `insects/insect-species.json`, `plants/plant-species.json`.
- Constructor calls that gain an argument: `StageChemistryRoleTest`, `InsectTest`, `InsectLifeStageEntityRepositoryTest` (4), `InsectLifeStageDbo`.
- Test `InsectsRelationsTest`, `StageChemistryRoleTest`, `InsectLifeStageEntityRepositoryTest`.

**Interfaces, produced**

```java
/** @param description how the stage's chemistry protects the insect, in four levels; null when nobody has written it */
public record StageChemistryRole(Role role, @Nullable String notes, List<CompoundName> compounds, @Nullable Description description)
```

Four nullable columns: `chemistry_description_preschool`, `_elementary`, `_secondary`, `_university`, all set or all null (a `CHECK`).

- [ ] **Step 1: Failing tests.** In `InsectsRelationsTest`, replacing `armourWhy_joinsStageDescriptionsInLifeOrder`, whose rule goes. The choice of
  text is `LifeStageCollection.armourDescription()` in insects-api (Pat's review, PR 132), so its tests are in `LifeStageCollectionTest`:

  | Test | Asserts |
  |---|---|
  | `armourWhy_isTheTextWrittenForIt` | the larva's role has a description: both armour links have exactly that `why` |
  | `armourDescription_writtenOnTwoStages_isTheFirstInLifeOrder` | egg and larva both written: the egg's |
  | `armourDescription_notWritten_isTheAcquiringStagesDescription` | none written: the description of the stage whose role is `ACQUISITION` |
  | `armourDescription_notWrittenAndNoneAcquires_isTheFirstStagesDescription` | the first stage with a chemistry role, in life order |
  | `armourDescription_leavesOutAStageWithoutAChemistryRole` | an egg with no role and a larva with one: the larva's |
  | `armourDescription_noStageHasAChemistryRole_isEmpty` | empty, and empty for no stages |

  In the repository contract: a role with a description round-trips, and one without reads back null. `modifiedEntity` changes it too.
- [ ] **Step 2:** Run them; they fail to compile. **Step 3: Implement.** `inLifeOrder` and `join` go. `description` uses `valueObjectOrNull`.
- [ ] **Step 4:** Put the approved words of choice 3 in the three JSON files, unescaped UTF-8, touching no other field.
- [ ] **Step 5:** `mvn verify -pl domains/insects,domains/plants -amd` passes, `DeploymentSchemaDriftIT` included.

### Task 2: The migration

**Files:** Create `deploy/migrations/2026-12-30-armour-text-and-mimics.sql`,
`apps/test-db-seeder/src/test/java/com/naturalist/seeder/ArmourTextAndMimicsMigrationIT.java`. Modify `docs/runbooks/local-stack.md`.

One `DO` block: add the four columns and their `CHECK` if absent; fill them on `battus-philenor-larva` where null; `replace()` the one wrong
sentence in `insect_species` and in `plant_species`. It ends with `NOTICE: <n> texts updated, <m> already right, <k> not found`, naming each one not found.

- [ ] **Step 1: Failing tests**, in the pattern of `CatalogSearchNamesMigrationIT`:

  | Test | Asserts |
  |---|---|
  | an older database is corrected | the three texts equal the catalogue files' |
  | the rest of a corrected text is kept | made-up words before and after the sentence are unchanged |
  | an edited sentence is left alone | text unchanged, and named in the notice |
  | a second run changes nothing | `0 texts updated` |
  | a missing table refuses | nothing changed, no column added |

- [ ] **Step 2:** See them fail. **Step 3:** Write the migration. **Step 4:** They pass.
- [ ] **Step 5:** Runbook section "Correcting the armour text and the mimics (one-off)", like "Adding the life-stage compounds": dump first, run before
  starting the new version, after the text catch-up, and what a good run prints.

---

## PR B: the server asks

### Task 3: Questions in the kernel

**Files**
- Create in `kernels/catalog/src/main/java/com/naturalist/catalog/`: `LinkKind.java`, `RelationshipQuestion.java`, `RelationshipAnswer.java`.
- Modify `Relation.java`, `RelationshipView.java`, and the three owners of labels: `InsectsRelations`, `PlantsRelations`, `ChemistryRelations`.
- Create `RelationshipQuestionsTest.java`. Modify the tests that build a `Relation`: `GraphQueryTest`, `RelationshipGraphTest`, `GraphViewTest`,
  `ZoneOverlayTest`, `ChemistryRelationsTest`, `ZoneNetworkTest`, `JournalControllerTestConfig`, `ApiTestApplication`. Labels they made up ("visits",
  "pollinates", "lives beside") become real kinds, and only the words they assert change with them.

**Interfaces, produced**

```java
/** The kinds of link the catalogue holds. Each has its label, and a question from either end. */
public enum LinkKind {
    LARVA_EATS, DRINKS_NECTAR, STORES_AS_ARMOUR, MAKES, PROTECTED_BY, CONTAINS;
    public String label();              // "larva eats", "adult drinks nectar", … exactly as today
    public Description askedOfFrom();   // choice 2's words, asked at the link's `from`
    public Description askedOfTo();
}

public record Relation(EntityRef from, LinkKind kind, EntityRef to, @Nullable Description why, @Nullable EntityRef inheritedFrom) {
    public String label();              // kind().label()
}

/** @param key stable, "larva-eats-from"  @param why shared by every answer, else null */
public record RelationshipQuestion(String key, Description words, @Nullable Description why, List<RelationshipAnswer> answers) implements ReadModel

/** @param why this answer's own, null when the question's covers it or there is none */
public record RelationshipAnswer(String id, @Nullable Description why, @Nullable String inherited) implements ReadModel

public record RelationshipView(String focus, List<RelationshipNode> nodes, List<RelationshipLink> links,
                               List<RelationshipQuestion> questions) implements ReadModel
```

A typed kind means a new link cannot be added without its questions: the compiler asks for them. `RelationshipLink` keeps its `label` text, and the
console's `/graph` JSON does not change in this task.

- [x] **Step 1: Failing tests** in `RelationshipQuestionsTest`:

  | Test | Asserts |
  |---|---|
  | asks one question per kind and direction, in the order of choice 2 | the pipevine: keys `makes-from`, `larva-eats-to`, `protected-by-from` |
  | ignores a link that does not touch the focus | the pipevine's `makes` link in the swallowtail's web asks nothing |
  | puts catalogued answers first, then by label | |
  | says a shared `why` once | the question has it, the answers have null |
  | gives each answer its own `why` when they differ | the question has null |
  | carries who the link is inherited from | "Papilionidae" |
  | no links, no questions | an empty list |
  | every kind is worded from both ends | all 12 `Description`s valid, no two of one level alike |

- [x] **Step 2:** See them fail. **Step 3: Implement.** `RelationshipView.of` builds the questions from the links it kept. New invariants: every answer is a
  node, none is the focus, no question is without answers. The order is one list in `RelationshipView`, not the enum's order.
- [x] **Step 4:** Those tests pass, with every module that builds a `Relation`. `GraphViewTest`'s JSON assertions are untouched.

### Task 4: "Have you seen one?", and the API

**Files**
- Create `kernels/catalog/.../SightingLinker.java`; `domains/ecology/ecology-console/.../JournalSightingLinker.java` and its test.
- Modify `ParticipantQuery` (ecology-api) and its implementation in ecology-core, with a test there.
- Modify `GraphView`, `home.jte` and `relationship-graph.js` (`management-console`): they draw `sightingUrl` and lose their own rule.
- Modify `RelationshipNode`, `RelationshipView`, `GraphQuery`, `AppGraphQuery`, `CatalogConfiguration`, `ApiTestApplication`, and the tests that call `RelationshipView.of`:
  `RelationshipGraphTest`, `GraphViewTest`, `ZoneOverlayTest`.
- Regenerate `apps/naturalist-app/openapi/naturalist-api.json` and `src/lib/api/schema.ts`. Modify `src/lib/api/index.ts` (export the new types) and
  the fixtures in `src/lib/api/fixtures/`.
- Test `GraphQueryTest`, `GraphRestControllerTest`.

**Interfaces, produced**

```java
/** Where a naturalist records seeing an entry, or null for what cannot be seen as an organism. The journal answers it. */
public interface SightingLinker { @Nullable String linkFor(EntityRef ref, String label, boolean known); }

public GraphQuery(RelationshipGraph graph, EntityRefLinker linker, SightingLinker sightings)
RelationshipView.of(Neighbourhood neighbourhood, EntityRefLinker linker, SightingLinker sightings)
// RelationshipNode gains a last component: @Nullable String sightingUrl

// ParticipantQuery, ecology-api: whether a naturalist can record seeing it. An organism at any rank, catalogued or not
boolean canBeSighted(EntityRef ref);
```

ecology-core decides what can be sighted. The console module only builds the address, as each console does for its own pages, so neither front end holds
the rule.

- [x] **Step 1: Failing tests** in `JournalSightingLinkerTest`:

  | Given | Answers |
  |---|---|
  | the swallowtail, catalogued | `/journal/sightings/new?organism=insects%7CSPECIES%7Cbattus-philenor` |
  | *Aesculus californica*, not catalogued | `/journal/sightings/new?lookingFor=Aesculus+californica` |
  | a compound, a product, a garden program | null |
  | a label longer than the form takes (120) | null, counted |

  In ecology-core, `canBeSighted`: true for a species, a genus and an uncatalogued plant; false for a compound, a product and a garden program.
  In `GraphRestControllerTest`: the swallowtail's answer has its questions in order and its node a `sightingUrl`.
  In `HomeGraphWebMvcTest`: the uncatalogued plant keeps its "Record a sighting" link, and an uncatalogued compound has none.
- [x] **Step 2:** See them fail. **Step 3: Implement.** `canBeSighted` in ecology-core: the ref's name is a taxonomy `RankName`.
  `ParticipantRefCodec.supports` goes by domain and would accept a garden program. The rank comes from the codec's `rankOf`.
- [x] **Step 4:** Write the API files with `OpenApiDocumentTest -Dnaturalist.openapi.write=true`, then run it without the switch.
- [x] **Step 5: Record the fixtures again** from a scratch stack: its own compose project, ports and volumes, freshly seeded. Never Pat's. Keep each
  file's shape. Search the client for the names removed in commit `a9e23943f`: nothing is found.
- [x] **Step 6:** Java gate and client gate. The client's tests pass with no change but the fixtures' words.

**As built, where the plan left room:**

- A `Relation` without a kind is broken, as one without a label was. A link from an entry to itself is still drawn but asks nothing, and is counted.
- `sightingUrl` is filled for **every** organism, as the test of the swallowtail asks, so the console's panel now shows "Record a sighting" for
  catalogued organisms too, genera and families included. An uncatalogued chemical reads "Not catalogued yet." and loses "Can you find it?".
- `sightingUrl` is left out of the console's JSON when there is none, as `photo` is.
- The label's length (120) is checked only where the label is sent, for an organism not catalogued yet. A catalogued one is sent by reference.
- No compound in the test catalogue is linked but undescribed, so `HomeGraphWebMvcTest` draws a graph of its own for that case.

---

## PR C: Explore

Paths are under `apps/naturalist-app/src/`.

### Task 5: The level, in the header and remembered

**Files:** Create `lib/reading.svelte.ts`, `lib/components/shell/LevelPicker.svelte`, and a test for each. Modify `SiteHeader.svelte`, `Home.svelte`,
`SpeciesCard.svelte`, `Orders.svelte`, `OrderSpotlight.svelte`, `lib/depth.ts`, `../CLAUDE.md`. Delete `home/DepthPills.svelte`.

**Interfaces, produced**

```ts
export class Reading {
	constructor(storage?: Pick<Storage, 'getItem' | 'setItem'>);
	get depth(): Depth;
	set depth(value: Depth);
}
export const reading: Reading;      // one for the app; the key is 'naturalist.level'
```

`SideCard` and `StageArmour` keep their `depth` prop; `OrderSpotlight` gains one. Screens pass `reading.depth`.

- [x] **Step 1: Failing tests**

  | Test | Asserts |
  |---|---|
  | `Reading` starts on Relationships, and on what was stored | `elementary`; then `university` from storage |
  | ignores a stored word that is no level | `elementary` |
  | works when storage throws, on reading and on writing | the level still changes |
  | the header has one control named "Reading level" with the four levels in order | a `combobox`, outside `nav` |
  | picking Science re-words the side card, the species card and the order spotlight | each shows its `university` text |
  | the control is there with the phone's menu closed | visible, one of it |

- [x] **Step 2:** See them fail. **Step 3: Implement.** The header is `position: sticky; top: 0`, above the page and below the skip link. An open phone
  menu scrolls within the screen's height. Below 40rem the name's words are hidden to the eye and stay in the link for a screen reader. The web's own `top`
  and every `scroll-margin-top` allow for the bar's height.
- [x] **Step 4: Tests that change:** Home's "puts the depth switch between the web and the card" and "says the ages…" go, as do the two `DepthPills` tests;
  the header tests above replace them. `page.test.ts` "keeps the svg and the reading depth" picks Science through `reading`. `CLAUDE.md` says the level is
  the one choice that is not a `PillSwitch`, and why: it has to fit the bar.
- [x] **Step 5:** Client gate.

### Task 6: Six entries, and More

**Files:** Modify `lib/nav.ts`, `lib/app.css` (dots), `../vite.config.ts` (add `/vertebrates` to the proxy). Create `routes/more/+page.svelte`,
`lib/components/more/More.svelte`, `More.test.ts`. Test `nav.test.ts`, `SiteHeader.test.ts`.

| Menu | Opens | | More | Opens | Line |
|---|---|---|---|---|---|
| Explore | `/` | | Insects | `/insects` | The orders of six-legged animals, and how they grow up. |
| Places | `/zones` ↗ | | Plants | `/plants` ↗ | What grows here, and who depends on it. |
| Garden | `/garden` ↗ | | Arachnids | `/arachnids` ↗ | Spiders and their eight-legged relatives. |
| Identify | `/identify` ↗ | | Vertebrates | `/vertebrates` ↗ | Birds and reptiles. |
| My journal | `/journal` ↗ | | Chemistry | `/chemistry` ↗ | What plants make, and what garden products contain. |
| More | `/more` | | Soil | `/soil` ↗ | What the ground holds, and how it is measured. |
| | | | Library | `/clades` ↗ | The tree of life, and where our facts come from. |

- [x] **Step 1: Failing tests:** the six entries in order, four of them the console's; `/insects`, `/insects/battus-philenor` and `/more` mark More; `/`
  marks Explore; the More page lists the seven in order, each with its line, six marked as opening the console with `rel="external"`.
- [x] **Step 2:** See them fail. **Step 3: Implement.** `MORE` stands beside `ENTRIES` in `nav.ts`. An app entry may name further routes it covers. The
  "eleven entries" and "nine console" tests change to the six. **Step 4:** Client gate.

### Task 7: Where to next?

**Files:** Create `lib/components/explore/Questions.svelte`, `SeenOne.svelte`, `lib/invitations.ts`, and tests. Modify `Home.svelte`, `SideCard.svelte`.
Delete `home/NextCards.svelte`.

**Interfaces, produced**

```ts
// Questions.svelte
{ view: RelationshipView; depth: Depth; onfollow: (id: string) => void; pending?: string }
// SeenOne.svelte
{ sightingUrl: string | null }
// invitations.ts: choice 2's second table
export const NOT_EXPLORED: Description; export const WATCH_ONE: Description; export const NOT_CATALOGUED: Description;
```

- One card per question, in the server's order, in the colours of the kind it leads to: today's three cards, reused.
- **One answer that can be a centre:** the card is a link to it. **Otherwise** the card opens its answers in place: each with photo, name and its own `why`,
  the shared `why` once above them, "Not catalogued yet" where it applies, and "Inherited from …".
- An answer that cannot be a centre links to its console page, marked ↗. With no page it is plain text.
- Links are real links (`/?focus=…`). A plain click calls `onfollow`; one with a modifier key opens a tab as usual.
- `sightingUrl` is the centre node's. "Record a sighting" opens it; "Watch a place" opens `/journal/stakeouts/zone/new`. Both are marked ↗. With no `sightingUrl` the
  whole block is absent.

- [x] **Step 1: Failing tests**

  | Test | Asserts |
  |---|---|
  | draws the questions in the order given, at the level | the swallowtail's three; Science words after a change |
  | one answer goes straight there | "What do its young eat?" is a link to the pipevine; a click calls `onfollow` once |
  | several answers open a list, catalogued first | six for nectar, `aria-expanded` true, the shared `why` once |
  | an uncatalogued answer is there and says so | |
  | a family opens its console page | `rel="external"`, no `onfollow` |
  | no questions: the invitation; the watching sentence only with a `sightingUrl` | |
  | a double click follows once; Ctrl-click does not call `onfollow` | |
  | a refusal keeps the web, and says so; the same question asks again | the status text of step 2 |
  | a compound has no "Have you seen one?" | |

- [x] **Step 2:** See them fail. **Step 3: Implement.** `onfollow` is `Home`'s `choose`. The questions follow the centre, never a circle that is only
  selected. An opened list closes when the centre changes. Page order in the markup is choice 4's; the wide screen places the web first by grid area.
- [x] **Step 4:** Home's "offers three places to go next" goes with the cards it tested; the lead line becomes "Pick a question, or tap anything in the web."
  Client gate.

### Task 8: Your trail

**Files:** Create `lib/trail.ts`, `lib/components/explore/Trail.svelte`, and tests. Modify `app.d.ts`, `Home.svelte`, `SideCard.svelte`.

**Interfaces, produced**

```ts
export interface Stop { id: string; label: string }
declare global { namespace App { interface PageState { trail?: Stop[] } } }      // the stops before this one, oldest first
export function onward(trail: Stop[], from: Stop): Stop[];                        // keeps the last 20
export function backTo(trail: Stop[], index: number): Stop[];                     // the stops before that one
```

- Every move inside Explore, by question or circle, goes `goto(url, { reset: false, …, state: { trail }, persistState: true })`. The browser keeps the trail with
  each step, so Back shortens it, Forward lengthens it and a refresh keeps it. Nothing is stored elsewhere.
- Choosing an earlier stop is a new step with the trail cut there. The same organism may appear twice. Explore in the menu starts afresh.
- **How you got here (call).** After a move, the card first says how this organism is linked to the last stop, with that link's `why`, above the
  description. This is where a visitor reads the swallowtail's protection, since a question with one answer goes straight there.
- After a question or a trail stop, focus goes to the card's heading, which brings it into view. A circle moves as in step 2.

- [x] **Step 1: Failing tests**

  | Test | Asserts |
  |---|---|
  | `onward` adds, allows a repeat, and keeps 20; `backTo` cuts | |
  | shows the stops and the current one | three links and "Pipevine Swallowtail" with `aria-current` |
  | is absent before the first move | |
  | a question passes the trail on | `goto` called with `state.trail` ending in the swallowtail, `persistState: true` |
  | an earlier stop cuts the trail | `state.trail` as `backTo` gives |
  | the card says how you got here | from the acid to the swallowtail: "Pipevine Swallowtail stores as armour Aristolochic Acid I" and its `why`, before the description |
  | a question focuses the card's heading; a circle does not | `document.activeElement` |

- [x] **Step 2:** See them fail. **Step 3: Implement.** `Refocus.test.ts` pins `goto`'s exact options: those assertions gain `state` and `persistState`, and
  nothing else in it changes. **Step 4:** Client gate.

### Task 9: The species card, and the whole path

**Files:** Modify `lib/components/species/SpeciesCard.svelte`, `SpeciesCard.test.ts`, `../CLAUDE.md`, `docs/plans/README.md`, the design's status line.

The card asks `webs.around(card.id)`, the cache Explore already uses, so the insects API does not change (call). The questions and "Have you seen one?" follow the
description. Choosing one opens Explore there, with this species as the last stop. "Open the card" and "See how it connects" carry the trail as well.

- [x] **Step 1: Failing tests:** the card shows the same questions as Explore; choosing one goes to `/?focus=…` with the species in the trail; when the web cannot
  be had the card is whole and only the questions are missing; an answer for the last species never shows on the next.
- [x] **Step 2:** See them fail. **Step 3: Implement. Step 4:** Client gate, then `docker build --target app .`.
- [x] **Step 5: "Done", in a browser with no account,** at 375 px and 1280 px, against a freshly seeded scratch stack. At **each** of the four levels, by
  questions alone:
  1. Swallowtail, "What do its young eat?", to the pipevine.
  2. "What does it make?", then Aristolochic Acid I from the two answers.
  3. "Who borrows it for protection?", back to the swallowtail, whose card opens with the short protection text.
  4. The trail shows four stops. Back retraces them. A refresh halfway keeps the trail.
- [ ] **Step 6:** Also by keyboard alone; with VoiceOver; with reduced motion; with the network off and on; on a phone or its simulator; the level kept after
  closing the browser; "Record a sighting" and "Watch a place" lead to the sign-in, then to the right form.
- [ ] **Step 7:** Show Pat. **Step 3 is done when Pat has walked the path on a phone and says it is right.**

**As built, where the plan left room:**

- **A question or a trail stop that cannot be had** leaves the card as it was and says so where it was tapped; only a circle shows its own card, as in
  step 2. On a phone the web, and its message, is far below. After Back, or "Follow this thread", the message stands above the card.
- A status that is said twice in a row is emptied while the web is fetched again, so that a screen reader says it again.
- **The trail stands after "Have you seen one?"**, as in the design's sketch. It changes with the web, not with the address, so it always ends at the
  organism shown, while a web is fetched and when it cannot be had.
- The card's top, and not only its heading, is brought under the bar after a question.
- `scroll-padding-top` on the page stands in for a `scroll-margin-top` on each target; `--bar-height` in `app.css` holds the bar's height.
- `Questions` takes one more property, `refused`; `SideCard` takes `from`, `onfollow` and `onopen`; a species card's question fetches the web before it
  leaves, as Explore does.
- The ages of the levels went with the wide switch, and so did `PillSwitch`'s `hiddenHint`, which only they used.
- Links on the species card that are not questions (where the adults drink, the compounds a stage carries) start a new trail.
- The dev server also passes `/insects` to the console, where an answer that is a genus or a family opens.
- **From the fresh review.** The phone menu lies over the page and closes when the keyboard or a press leaves it, because the header is now sticky. A
  circle holds the web still on the screen (`Home.svelte` scrolls by what it would have moved), for a browser that does not do so itself. A question
  on the species card also takes the focus to the next card's heading (`lib/arrival.ts`, read once). The status says nothing between a choice and its web.
- **A lookup that times out is no longer taken for a fact (Pat, 2026-12-30).** `RelationshipGraph` leaves a domain that fails or takes over 200 ms
  (`catalog.fanout`) out of its answer, as before, but `Neighbourhood` and `RelationshipView` now say so in `complete`. When it is false the app draws what
  came, says "Some of what we know about it could not be loaded just now. Try again in a moment." (words approved by Pat, the same at every level) in place of "not explored yet" and "not catalogued yet",
  and does not keep the web, so the next visit asks again. The console's own graph draws as before. Still open: a timeout while the *name* is looked up
  answers 404.
- **Open, for Pat:** the "not catalogued yet" words at Wonder ask "Can you find one?", which would not suit a chemical. None is uncatalogued today.

## Appendix: the current "stores as armour" text

As the catalogue files join it today, egg, larva, chrysalis and adult.

**Wonder** (84 words). The butterfly lays shiny red eggs in little bunches on the Pipevine plant. The red color warns animals not to eat them. The caterpillars are dark with soft red spikes. They only eat the Pipevine plant. Never spray anything on the Pipevine! The caterpillar hangs upside-down and turns into a chrysalis. Some wait just a little, some wait all winter, before becoming butterflies. The butterfly is big and dark and shiny blue-green. It drinks from flowers and visits the Pipevine plant to lay eggs.

**Relationships** (196 words). Female Pipevine Swallowtails lay bright brick-red egg clusters on the young tips of California Pipevine. The mother passes her plant-based poison into the eggs, so even before hatching they are protected. The red color tells birds and lizards to leave them alone. Pipevine caterpillars are dark-bodied with fleshy red filaments — bright colors that warn birds. They can only eat the California Pipevine plant, and they take the plant's natural poison into their own bodies so they become protected too. They eat a lot and grow fast. When a Pipevine caterpillar is done eating, it finds a stem, spins a silk belt, and becomes a chrysalis. Some chrysalises hatch into butterflies a few weeks later; others wait through the whole winter and hatch the next spring. In one batch of siblings you get both kinds — it depends on the water in the leaves they ate. Pipevine Swallowtail adults are beautiful dark butterflies with iridescent blue and green hindwings. The shining colors are a warning to birds that they taste terrible. Adults drink nectar from many flowers and the females lay eggs on the California Pipevine. They fly from late winter all the way through autumn.

**How it works** (258 words). Battus philenor females oviposit clusters of 5–20 bright brick-red eggs exclusively on young tender shoots of Aristolochia species (Aristolochiaceae). Maternal provisioning transfers sequestered aristolochic acids into the egg chorion, producing a chemically defended propagule stage. The conspicuous red coloration is aposematic — advertising unpalatability before the larva has acquired its own toxin load. Battus philenor larvae are aposematically colored — dark-bodied with fleshy reddish-orange filaments (scoli) — warning predators of their chemical unpalatability. They feed exclusively on Aristolochia species, sequestering aristolochic acids from host leaf tissue into their own hemolymph. Early instars feed gregariously; later instars disperse. Development proceeds through five instars over four to six weeks at Central Valley temperatures. Battus philenor pupae attach to stems by cremaster and silk girdle. The chrysalis is dimorphic — either green or brown with delicate golden filigree — and is the only cryptic stage in an otherwise aposematic life cycle. Split diapause produces both direct-developers (eclose within weeks) and diapausers (overwinter and eclose in spring) from a single clutch, regulated by larval food water content rather than photoperiod. This is the mechanism behind the species's indeterminate voltinism. Battus philenor adults are large dark swallowtails with iridescent blue to blue-green hindwing scaling, forming the aposematic signal of the species's chemical defense. They are the model species in a mimicry complex that includes Papilio troilus (Spicebush Swallowtail), female Papilio polyxenes (Black Swallowtail), Limenitis arthemis astyanax (Red-spotted Purple), and dark-morph female Papilio glaucus — though in California the species occurs without local mimics. Adults nectar widely; females return to Aristolochia californica for oviposition.

**Science** (367 words). Oviposition is obligate on Aristolochia spp. (Aristolochiaceae); in the garden on A. californica confirmed April 2026. Clutch size typically 5–20 per oviposition bout, deposited on young, chemically richest shoot tips. The brick-red chorion carries maternally transferred aristolochic acid derivatives, producing an aposematic chemically defended egg stage. Host selection is mediated by volatile aristolochic acid derivatives acting as ovipositional stimulants; this semiochemical dependence is why host-switching is evolutionarily constrained. Lepidoptera: Papilionidae: Troidini. Five larval instars. Obligate monophagy on Aristolochia (most commonly A. californica in this range); host selection cued by aristolochic acid derivatives. Sequestration mechanism accumulates aristolochic acids I and II into hemolymph and integumentary tissue at concentrations producing emetic and aversive conditioning in naive avian predators. Larval warning coloration (black ground with reddish-orange fleshy tubercles) is both Müllerian signal shared with related Troidini and — at the garden's range edge — an honest individual signal, as no California mimics have evolved. Larvae can defoliate individual Aristolochia plants; host abundance is a direct population-limiting factor. Pupation by cremaster-and-girdle attachment to woody substrate; prepupal larvae leave the host plant and move several metres to pupate. Chrysalis dimorphism (green / brown with golden filigree) is the sole cryptic stage in the life cycle — chemical defense is retained but aposematic signaling is suspended. Diapause regulation is decoupled from photoperiod and cued by larval food water content at pupation; this mechanism generates the mixed direct-developer / diapauser cohort from a single clutch and explains site-level INDETERMINATE voltinism. Retention of aristolochic acids through metamorphosis is a non-trivial biochemical trait — the compounds survive the reorganization that destroys many other sequestered secondary metabolites in Lepidoptera. Adult wingspan 70–100 mm; marked sexual dimorphism with males showing more extensive iridescent blue hindwing coloration. Adults are strong fliers and range widely along riparian corridors. Aristolochic acid expression in wing scales, hemolymph, and integumentary tissues — predator naive-conditioning trials demonstrate strong aversive learning on first encounter. Mimicry complex: California populations present the model phenotype without local mimics, consistent with molecular evidence of recent (late Quaternary) colonization. Adult lifespan typically 2–4 weeks; overwintering-emerged spring brood can live longer given cooler thermal regime. Nectar reliance is broad but Yellow Star Thistle bridges the mid-summer floral gap in the garden.

