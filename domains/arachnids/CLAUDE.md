# Arachnids Domain

Conventions for the arachnids domain. Insects is the reference and plants the closest
template (see [`domains/plants/CLAUDE.md`](../plants/CLAUDE.md)); arachnids differs only
where the biology does.

## How spiders differ from insects in this model

- **Hunting strategy, not guild.** Every spider is a predator, so pollinator /
  decomposer guilds do not apply. `ArachnidFamily.huntingStrategy` is required, because in
  spiders the strategy is a family trait (crab spiders ambush, wolf spiders pursue, orb
  weavers build webs). `ArachnidSpecies.huntingStrategy` is an optional override. The rule
  "species' own, else its family's" lives once, in `ArachnidSpecies.huntingStrategyOr`; the
  query and the species page both call it. Family and genus pages read the family's directly. Orders carry no strategy.
- **No life stages.** Spiders hatch as spiderlings and molt to adulthood; there is no
  metamorphosis, so there is no life-stage model and no life-stages page.
- **Clade.** `ArachnidOrder.placedIn` is a `@Nullable CladeName` (`arachnida` for every order today), a plain
  name with no foreign key, checked for its form only; `ArachnidPlacementsNameKnownCladesTest` (arachnids-core)
  holds every placement in the JSON to a clade library's `TreeOfLifeQuery` knows. `arachnids-api` needs only
  `identifiers` for it. arachnids-console reads the tree only through `TreeOfLifeQuery`: an `ArachnidCladeTrail`
  (steps, the view's `narrower` hover menus, the current clade), and `ArachnidCladeTree.pageUrl` routing a
  `CladeStep` by region: Arachnida and below to `/arachnids/clades/{slug}`, plant clades to `/plants/clades/`,
  other animal clades and the shared Eukaryota root to `/insects/clades/`, a plain EOL node to `/eol/pages/{id}`. Clade
  links for Arachnida and below go to `/arachnids/clades/{slug}` from every console.
- `sightingNotes` sits on family and species: the original field notes were family-level
  and dated to the month, too coarse to become observations.

## Layout

```
arachnids-api/com/naturalist/arachnids/
  ArachnidOrder, ArachnidFamily, ArachnidGenus, ArachnidSpecies — rank records
  HuntingStrategy                                              — vocabulary
  ArachnidRepository, ArachnidQuery, ArachnidEntityCollections — namespaces
  ArachnidsDomain                                              — DomainId subtype
```

Names and ids (`ArachnidOrderName` … `ArachnidSpeciesName`, sealed `ArachnidRankName`,
`ArachnidObservationId`, `ArachnidImageId`) live flat in
`domains/identifiers/.../arachnids/`. Observations and photos are
`OrganismObservation<ArachnidObservationId, ArachnidRankName>` and
`OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>`. An image's `photo` is a `PhotoId` in the
one photo store (`domains/photos`): the pages link `/photos/{id}` and `/photos/{id}/tile` from the id alone, and the
arachnids console serves no image of its own. A catalogue image's photo is a `photos.json` row with no owner, public;
`arachnid_image.photo_id` is a soft reference, no FK (migration `deploy/migrations/2026-12-16-organism-image-photo-ids.sql`).
A naturalist's shared journal photo, once approved, arrives through `ArachnidCommand.photos().share(subject, photo,
naturalist, observedOn)`: one transaction (`ArachnidSharePhotoTransaction` over the kernel aggregate `ObservedPhoto`) inserts
an observation (that date; notes, location, area and identification null), then an image under it referencing the
same `PhotoId`, never a copy. A subject the catalogue does not hold at its rank is refused before anything is written
(`subjectCatalogued`). Sharing is idempotent on the `PhotoId`: when an image of that rank already references the photo, one read of the rank's images before the transaction finds it and `share` returns, counted at INFO (`photoNotYetShared`). `withdraw(subject, photo, naturalist)` takes it off that rank when its naturalist corrects
the identification: one read of the rank's images and one batched read of the observations they sit under, then one
`ArachnidWithdrawPhotoTransaction` (over the kernel aggregate `WithdrawnPhoto`, `imagesOfTheNaturalist`) deletes, with one
`deleteAll` each, the images of the photo under the naturalist's own observations, then those observations no other
image at the rank references (an image sits at its observation's subject rank). A catalogue image of the same photo
(no observation) and another naturalist's are never touched. The photo itself stays stored. Nothing to remove returns, counted at
INFO (`photoShared`). Arachnids never reads ecology: the app's `ArachnidSharedPhotoReceiver` (ecology-api's `SharedPhotoReceiver`)
is the only bridge.

## Test data

The seed JSON is deployed, so it holds only real records. The taxa are real catalogue entries
written from published sources: four orders (Araneae, Opiliones, Pseudoscorpiones,
Mesostigmata), four families, four genera and four species, so every rank meets the default
floor of four. Observations and photos are the exception: they are the naturalist's own
sightings and cannot be gathered from references, so the seed holds one of each, their
`TestEntitySourceTest`s keep a floor of one, and their contract tests insert a clearly
test-only second entity (`TestArachnidsIdentifiers.TestOnly`) in per-test setup, never in
the seed files. Raise that floor as real sightings are added.

Not every order is spiders: harvestmen are omnivores and scavengers, and mites include
parasites. A hunting strategy belongs to spider families only, which is why orders carry
none.

## Receiving identifications

A photo identified on the shared `/identify` page (see
[`domains/identification/CLAUDE.md`](../identification/CLAUDE.md)) lands here when EOL's lineage holds the anchor
`Arachnida` (its only alias). `ArachnidIdentificationReceiver` (arachnids-core) prepares the write and
`ArachnidCatalogIdentificationTransaction` commits it through the write ports: `ArachnidCommand` and its entity
commands (orders, families, genera, species), new ranks inserted top-down in one
transaction. It writes names and ranks only: no photo and no observation.

- **Names come from EOL's lineage** when EOL placed the answer, else from the model's own names; the chain is cut at
  the first missing rung (C4), and the model's names never fill EOL's gap.
- **A placed lineage with no order** (a mite under Acari) is refused `UNPLACEABLE`; the pipeline deletes the photo.
- **Ranks holding the placeholder are described in the background.** `prepare` saves each new order, family and genus
  with the placeholder description (a new identified rank keeps the model's own description and is never queued, unless
  the catalogue is cut to the order, which is then itself a placeholder), and `commit` requests `ArachnidRanksToDescribe`
  after the transaction, naming those ranks and every catalogued rank of the chain that still holds the placeholder, the
  identified rank included (one read per rank query), so a placeholder heals on the next identification to it or under
  it. `ArachnidDescriptionWorker` calls `ArachnidCommand.descriptions().describe(ranks)`, which writes each description from
  EOL's facts (`ArachnidRankDescriber`, lineage anchored at Animalia > Arachnida) and cites them; a rank whose save fails is noticed (`sqlUpdateRank`, `SWALLOWED`), keeps the
  placeholder, and the batch goes on. A family the inline hunting-strategy call described keeps that real text and is
  not queued. The request admits a species too, but the receiver never names one: only the admin's Redescribe button
  (`ArachnidRedescribeController`, `POST /admin/arachnids/{orders|families|genera|species}/{name}/redescribe`, shown
  on a rank page to an admin while its description is the placeholder) asks for a species, which the worker writes
  from its own EOL page's facts and cites.
- **Required-field cut.** A new family needs a hunting strategy (the model's `arachnid` block, else the family's
  description call). Only spiders carry one: without it the catalogue is cut to the order, counted at WARN for
  Araneae and at INFO for every other order (harvestmen, mites, scorpions have none, correctly).
- **Citations** to each new rank's EOL page are built in `prepare` and returned from `commit` with the identified
  rank (a `Catalogued`); the identification pipeline writes them, each in its own library transaction, after the
  ranks are saved. They are best-effort: a step with no page id, a citation that fails to build, or a failed write is
  counted and the identification still lands.
- **A new order is placed** in the deepest bookmarked clade above it on EOL's lineage, with Arachnida as the floor.

**Your journal on rank pages.** Every arachnid rank page (order, family, genus, species) shows the signed-in naturalist
"Your journal (only you see this)": their own sightings with exactly that rank as a participant, newest first, paged by
`?journalPage=`, with the photos tagged with it (`ArachnidsController.addYourJournal`, `ArachnidJournalSection`, `arachnids/yourJournal.jte`).
It reads ecology-api's `JournalQuery` (`arachnids-console → ecology-api`, a console reading another domain's api): one page
of sightings and one batched photo read. Signed out, nothing is read and there is no section.
