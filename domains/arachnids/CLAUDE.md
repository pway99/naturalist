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
`OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>`.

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
