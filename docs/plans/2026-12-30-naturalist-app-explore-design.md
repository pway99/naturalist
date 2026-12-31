# The naturalist app: explore, look, record

Status: approved by Pat on 2026-12-30, in three parts. Step 1 is built, and Pat approved its three screens the same day.
Step 2 is built, and Pat approved it the same day. Step 3 is built; Pat has not tried it yet.

Changes the direction of the [naturalist app design](2026-12-20-naturalist-app-design.md) and replaces part of the
[shell plan](2026-12-29-naturalist-app-shell-plan.md) (see "What happens to the current plans").
[ADR-030](../adr/ADR-030-naturalist-app-static-client.md) stands unchanged.

Marks used below: **(Pat)** is something Pat decided. **(call)** is a choice made in writing this, open to correction.

## Why

Pat showed the site to a natural science teacher. There was a great deal of content, but no clear path to follow, and
it was overwhelming. What the teacher valued was how it presents and teaches the relationships between organisms and
their environment, and the four-level descriptions: a tool for learning ecology, more than identification.

The management console shows the catalogue; it does not invite a naturalist to take part. The app should.

## Who it is for

**A child exploring (Pat).** Also anyone who is curious and browsing an organism or a place they do not know (Pat).
Reading needs no account. Recording needs one, and for now that is an adult's account: accounts for children stay
postponed until the privacy review the accounts design asks for.

## Goals

1. One thing at a time: an organism or a place, and a few questions leading on from it.
2. Relationships are the way through the app, not a feature beside it.
3. Every screen invites the naturalist outside, and into the journal.
4. It works for any organism with links, with nothing written for that organism alone.
5. One switch between the four levels, on every screen, from the start (Pat).

**Not goals:** written paths or lessons for single organisms (Pat: hard to scale); a teacher's lesson view; children's
accounts; sharing journals between naturalists.

**It has failed if** the first screen feels like a catalogue again, if exploring spends the model credential, or if a clue
says something its source does not.

## The idea

**The graph is the guide (Pat).** A naturalist stands at one organism and is offered questions, one for each kind of link
it has. Choosing one leads to the next organism. The trail is simply where they have been.

```
 Pipevine Swallowtail                              [photo]
 A short description, at the chosen level
 [ the web of its links ]

 Where to next?
   > What does its caterpillar eat?
   > Where does it drink nectar?
   > How does it protect itself?

 Things to look for
   > Something with eight legs has been recorded
     eating it. Who could it be?             [ Show me ]

 Have you seen one?   [ Record a sighting ]  [ Watch a place ]

 Your trail:  Pipevine Swallowtail > California Pipevine
```

"Story" keeps its meaning in the journal: a naturalist's own account. The guided thing has no name of its own. The screen
is **Explore**, and the row of places visited is **Your trail** (call).

### Where to next

- One question per kind of link the organism has, in either direction. Today's six labels give up to twelve:

  | Link | Asked from the first organism | Asked from the second |
  |---|---|---|
  | larva eats | What does its caterpillar eat? | Whose caterpillars eat it? |
  | adult drinks nectar | Where does it drink nectar? | Who drinks its nectar? |
  | stores as armour | How does it protect itself? | Who borrows it for protection? |
  | makes | What does it make? | Which plant makes it? |
  | protected by | How do we look after it? | What does this protect? |
  | contains | What is in it? | Which products contain it? |

  Not every larva is a caterpillar, so the wording must suit the insect or be general (call: general, "its young", unless
  the insect is a butterfly or moth). Final wording, at four levels, is approved by Pat in the step's plan.
- A question with one answer goes straight there. With several, it lists them, each with its photo and its `why`.
- **The server chooses the questions** and their order; the client draws them (ADR-030 D3). This replaces the shell plan's
  `next`, a list of at most two neighbours.
- An organism not catalogued yet is shown as an invitation, never hidden. One with no links says it is not explored yet
  and invites the naturalist to watch and find out.

### Clues

**TraitBank suggests things to look for (Pat).** It is already in the database, so a clue costs nothing to make.

- A clue has a prompt, an answer and a source. **The answer is hidden but easily reached (Pat):** one tap on "Show me", with
  no sign-in and no confirmation. An opened answer links to the organism it names.
- A clue is made from a kind of fact, not written for an organism. First kinds (call): flowers visited, plants its young
  are recorded on, who has been recorded eating it, and habitat.
- **The words match the record.** TraitBank's "eat" mixes larvae feeding with adults taking nectar, so a clue says "has been
  recorded on", never "eats", unless the record gives the life stage.
- **A prompt hints only at what the catalogue knows (call).** Each organism domain, and birds and reptiles
  apart, has one approved phrase per level ("something with eight legs", "something with feathers"). An answer the catalogue does not hold is just "something".
- **Where an answer leads (call):** to Explore when the graph can centre on the organism, else to its console page, marked
  as such. Arachnids and vertebrates give the graph nothing yet, so the spider opens its console page; adding them to the
  graph is a later piece. An uncatalogued answer shows the invitation and its source.
- Every clue shows its source and links to it, through `EolAttribution`. The interaction records read so far come from
  Global Biotic Interactions, whose licence the import holds as "unknown". Its terms are checked before step 4 ships; a gap
  is solved with a citation, not by hiding the fact.
- Names: the catalogue's common name where the organism is catalogued, else the scientific name with "not catalogued yet".
  A record with no name at all makes no clue (call). Catalogued organisms are offered first (call).
- At most three clues at a time (call), chosen by the server, the same ones on each visit until the data changes.

### Places

**The app opens with an organism; "Explore a place" is the clear second choice (Pat).** A place is a zone.

```
 Front yard meadow                                 [photo]

 Seen here    Pipevine Swallowtail · Honey Bee · ...

 Clues
   > The swallowtail was seen here, but not the plant
     its young need. Could one be growing nearby?  [ Show me ]

 Your turn    [ Watch this place for 10 minutes ]
```

- **Clues come from gaps**: what was seen here, compared with what those organisms' links need.
- **The invitation is open (Pat):** "Find a place in nature and watch it for 10 minutes. Look under the leaves. Dig in the
  soil. Look up into the trees. What do you see? What is it doing?" It never limits the naturalist to one plant.
- **A public place shows** its name, its gallery, the organisms its owner saw there and the date of each
  sighting: dates matter and are shared (Pat). **Never** its location or area, notes not chosen for showing, or the owner's
  name. A sighting photo appears only once it has been
  approved through the existing review queue.
- **Opening a zone to visitors is a new choice by its owner, zone by zone (Pat)**, beyond `PRIVATE` and `EVERYONE`. Owners are told today that
  "everyone" means every naturalist signed in to this site, who sees the zone's name, type and photos with the owner's
  handle. So no zone shared that way becomes public by itself. The new choice says in plain words what visitors will see,
  the dates included.
- **"Seen here" is what the owner recorded (call):** the organisms in their sightings, and the named finds of their
  watches. A find in words only stays private. Another naturalist's records are never shown.
- **What was sown here (call)** is shown under the same choice from step 7, and the wording of the choice says so.

### The four levels

- One switch in the header, on every screen: Wonder, Relationships, How it works, Science (Pat). It is a small control in the bar,
  a button or drop-down, always in reach (Pat, 2026-12-30). It starts on Relationships and is remembered on the device, without an
  account (call). It replaces the switch each screen holds today, the one above the side card included.
- Screens, steps and order are the same at every level; only the words change (call).
- New text the app adds (questions, clue prompts, invitations) is written at all four levels. Text that exists at one level
  only, such as field marks, shows on organism pages at How it works and Science (call).

## The two examples (Pat)

| | What is there | What is missing |
|---|---|---|
| **Pipevine Swallowtail** | 10 nodes and 11 links, the only insect of the nine checked whose web reaches chemistry; two photos; hundreds of TraitBank records, one of them a predator | Its EOL page is in the catalogue file but not in the running database. Its text and the pipevine's disagree about mimics in California |
| **Front yard meadow** | A private zone with eight sightings, each with a photo, one of them the swallowtail | Written notes, stakeouts, its sown blends, a fitting zone type, the owner's choice to open it to visitors |

Pat agreed that the app may show his real photos and notes, and that visitors without an account may see the meadow.

Other gaps: in the running database 19 of 22 insects and all 18 plants have no EOL page; several insects, the honey bee
among them, have no links; the "stores as armour" text is about 200 words at the child's level, four stages joined.

## The menu

Six entries (Pat): **Explore, Places, Garden, Identify, My journal, More.**

| Entry | What it is | Until its step is built |
|---|---|---|
| Explore | `/app/`, opening on the Pipevine Swallowtail | built in step 3 |
| Places | Zones to explore and watch | the console's `/zones` |
| Garden | What was planted, seed blends included | the console's `/garden` |
| Identify | A photo and "What is this?" | the console's `/identify`; no step here moves it |
| My journal | Notes, sightings, watches, stories | the console's `/journal` |
| More | A page listing the rest, a line on each: Insects (in the app), Plants, Arachnids, Vertebrates, Chemistry, Soil, Library | built in step 3 |

Garden is what you planted; Places is anywhere you watch. A zone can be in both. Console pages and their addresses do not
change, and the console links stay marked as now. The app's name stays "The Backyard Naturalist".

**Existing screens.** Home becomes Explore, keeping the web and the dark panel. The species card stays the full account of
an insect and gains "Where to next?" and "Have you seen one?". The insect orders screen stays, under More.

## Approaches

| Approach | For | Against |
|---|---|---|
| **1. Grow the app one working step at a time (Pat's choice)** | Each step can be opened and shown; the first three answer what the demonstration found | Some menu entries open console pages for a while |
| 2. A clickable mock-up first | Learns early whether it feels right | None of it is kept |
| 3. All the data first, then the screens | Less rework behind the screens | Nothing visible until late |

For where the guidance comes from, hand-picked paths and paths written from scratch were set aside (Pat): they do not scale.

## The steps

Each step has its own plan, and ships alone. Logic goes to the port it belongs to before its screen is built.

### Step 1. The look (the first piece to build)

**The app matches the mockups that started this effort (Pat),** in `docs/plans/assets/2026-12-20-naturalist-app/`. On the
running app today the header, fonts and palette are close; the screens are not.

- **Home:** the heading "Follow the thread" and its lead line; the level switch directly above the side card, whose words it changes
  (Pat, 2026-12-30, after trying step 2; it stood beside the heading before); the web in the
  dark panel with amber links and the legend inside; the side card at the panel's height; the coloured cards below. Labels
  do not overlap or sit under links, using the layout worked out in shell PR 3.
- **The three cards** are fixed links to what exists (call): "Meet the insect orders", "Explore a place" (the console's
  `/zones`, marked as such) and "Meet the chemistry" (the web around an aristolochic acid). The mockup's insect key card
  waits for the key. Step 3's questions then take the cards' place and their look.
- **Species card and insect orders:** the look described in shell PR 4.
- Where a mockup and this design differ, this design wins: the six-entry menu, the questions, the switch in the header from
  step 3, and nothing drawn for a feature that does not exist yet (search, a signed-in name, the insect key).

*Done when* Pat has the three screens side by side with their mockups, at desktop and phone width, and says they match.

### Beside step 1. The database catches up (call)

The running database is behind the catalogue files: it lacks EOL pages, and catalogue text in 15 tables is from before the
2026-11-25 clean-up of place names. One migration brings the text up to the files; the console's admin action already fills
in EOL pages. It is small, independent of the screens, and comes first because those pages need no account.
[Plan](2026-12-30-catalogue-text-catch-up-plan.md).

*Done when* no public text in the database differs from the files on either point.

### Step 2. The graph re-focuses

Today a click in the app only selects a node: the side card changes and the web stays put. When the focus does change, the
screen is thrown away and drawn again (`{#key}` in `routes/+page.svelte`). **It should re-focus as the console's does (Pat):**

- choosing a node moves it to the centre, and the web around it becomes its own;
- nodes in both webs glide to their new places in about half a second, new ones appear and the others leave; with reduced
  motion they change at once;
- the side card follows the focus, the address changes, and Back returns to the web before;
- a web already seen is not fetched again; if one cannot be fetched, the current web stays and the card shows the node;
- a node that cannot be a focus only shows its card;
- it works the same by keyboard, and the new focus is announced.

The console's page is `static/js/relationship-graph.js`, over Cytoscape. The app keeps its own SVG and adds no library (call).
`GET /api/v1/graph?focus=` already answers all this needs.

*Done when* a visitor can go from the swallowtail to the pipevine to an aristolochic acid by choosing circles alone, and
Back retraces each stop.

### Step 3. Explore

The six-entry menu and the More page; the level switch in the header; Explore with questions and the trail; the same
questions and "Have you seen one?" on the species card.

- Catalog kernel: `RelationshipView` gains the questions, each with its four-level words and the ids it leads to.
- The trail lives in the browser tab only, and going back one stop is the browser's Back (call).
- "Record a sighting" and "Watch a place" open the console's forms, which ask for a sign-in.
- Two content corrections, with Pat's approval of the words: the mimic contradiction, and a shorter "stores as armour".

*Done when* a visitor with no account can go from the swallowtail to the pipevine, to its poison and back to the
swallowtail's protection, at any of the four levels, on a phone, by questions alone.

### Step 4. Clues

- Any EOL page still missing after the catch-up is matched to its species and checked.
- A clue query over TraitBank, with its source, and the clues on Explore and the species card.
- "Who eats it" reads records that point *at* a page. `EolTraitQuery` has no such read, and the 19.5 million row table has
  no index on `object_page_id`; both are needed.

*Done when* the swallowtail shows three sourced clues, and the honey bee, which has no links, still has something to find.

### Step 5. Places

- The rules now in `ZoneScopedGraphQuery`, `ZoneOverlay` and `ZoneNetwork` move to the ecology query family (shell plan,
  rows E, F and G).
- The owner's choice to open a zone to visitors; a place view built only from what may be shown; gap clues.
- `WILDFLOWER_PATCH`, "Wildflower patch", joins the zone types (call on the word).

*Done when* a visitor with no account can explore the front yard meadow and see when each organism was seen there, and a
test proves that no location, private note or owner's name is in the answer.

### Step 6. Quick notes, the first write

- Shell PR 2 (who is signed in) comes here, with the CSRF mechanism slice 6 was to decide.
- Only the owner of a sighting or a zone writes a note on it (call).
- One box, "What did you notice?", on a place and a sighting, with nothing else to fill in: the app adds date and place.
- **A public note is reviewed; a private one is not (Pat).** The owner always sees their own text at once, whatever its state:
  private, waiting for review, public or returned. Others see it only once it is approved. A public note that is edited is
  reviewed again, and visitors keep seeing the approved words until then (call).
- Sightings hold one `notes` text today and a zone holds none, so this needs a small note of its own in the journal; its
  shape is settled in the step's plan.
- Recording a sighting or a watch from the app follows in the same step if it stays small, else in the next.

*Done when* a signed-in naturalist adds a note to the meadow in one tap, some typing and one save.

### Step 7. Garden: seed blends

- A sowing is entered once: the blend, where it came from, the place, the date and its plants. A place may have several
  blends (Pat). `Planting` already records one plant in one zone on a date, but garden has no command to add one.
- Each plant is "sown, not seen yet" until it is recorded there, which makes it a clue. Sown is never shown as growing.
- Plants not in the catalogue yet are kept and shown as invitations. `Planting` names plants by typed slug, so the plan
  settles how an uncatalogued one is held.

*Done when* one of the meadow's blends is entered and the place shows which of its plants have been seen.

## What happens to the current plans

| Plan | Becomes |
|---|---|
| Shell PR 1 | Built. Its eleven entries become six in step 3 |
| Shell PR 2, sign-in | Moves to step 6, unchanged |
| Shell PR 3, home | Its look and label layout are step 1. Its `next` is replaced by step 3's questions |
| Shell PR 4, species card and orders | Step 1, with `catalogueRoot` and `genusOrBelow` |
| Shell PR 5, one tree builder | Unchanged, whenever wanted |
| Search | Still its own slice; it belongs on More and Explore |
| Slice 5, the key as a game | Kept, after these steps, under Identify |
| Slice 6, first write | Becomes step 6 |
| Slice 7, the swap | Unchanged, when Pat says the app covers enough |

## Constraints

- The client holds view state only; every answer comes from a query through `/api/v1`. Nothing loads from another host.
- Nothing about an organism is invented: facts come from the catalogue or TraitBank, with their source.
- Exploring, clues and places never call the language model.
- A new public route is added to the security chain by name, and answers only what an anonymous visitor may see.

## Left to the builder

Type and route names, where the clue query lives within the module DAG, layout and motion within the existing palette,
and how the switch is remembered.

## Questions Pat decided

1. **How does a zone become visible without an account?** Decided (Pat, 2026-12-30): a new choice, "Anyone, without an
   account", made by the owner for each zone. Zones shared with signed-in naturalists stay as they are.
2. **Is a shown note reviewed before it is public?** Decided (Pat, 2026-12-30): yes. The owner always sees their own text.
3. **"Wildflower patch" for the new zone type?** Decided (Pat, 2026-12-30): yes, with the rest of the design.
