# Arachnids Domain

Conventions for the arachnids domain. Insects is the reference and plants the closest
template (see [`domains/plants/CLAUDE.md`](../plants/CLAUDE.md)); arachnids differs only
where the biology does.

## How spiders differ from insects in this model

- **Hunting strategy, not guild.** Every arachnid here is a predator, so pollinator /
  decomposer guilds do not apply. `ArachnidFamily.huntingStrategy` is required, because in
  spiders the strategy is a family trait (crab spiders ambush, wolf spiders pursue, orb
  weavers build webs). `ArachnidSpecies.huntingStrategy` is an optional override. The rule
  "species' own, else its family's" lives once, in `ArachnidSpecies.huntingStrategyOr`; the
  query and the species page both call it. Family and genus pages read the family's directly. Orders carry no strategy.
- **No life stages.** Spiders hatch as spiderlings and molt to adulthood; there is no
  metamorphosis, so there is no life-stage model and no life-stages page.
- **Clade.** Orders are placed in `Arachnida` (kernels/clades), whose parent is `Arthropoda`.
  Clade links for Arachnida and below go to `/arachnids/clades/{slug}` from every console.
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

The seed JSON is deployed, so it holds only real records: one order, three families, one
genus, one species, one observation and one photo. Most ranks therefore have a single real
record; contract tests that need two insert a clearly test-only entity
(`TestArachnidsIdentifiers.TestOnly`) in per-test setup, never in the seed files.
