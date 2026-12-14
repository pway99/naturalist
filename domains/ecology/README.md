# Ecology

A naturalist's private journal: sightings, timed stakeouts and stories. Vocabulary and rules are in
[`CLAUDE.md`](CLAUDE.md), and the design is in
[`docs/plans/2026-12-13-ecology-domain-design.md`](../../docs/plans/2026-12-13-ecology-domain-design.md).

## Model

These are the types in `ecology-api` (package `com.naturalist.ecology.journal`), each tagged with the framework marker
it implements.

- **One aggregate, `Stakeout`.** It holds a `StakeoutInfo` (its root) and the `StakeoutFind`s that belong to it, and
  is recorded, revised and deleted as a unit. Every other entry is an `Entity` that stands on its own.
- **No named entities of its own.** The `NamedEntity` records tagged with another domain's name belong to that domain. Ecology holds
  only their names. A participant can be anything in the catalogue (an insect, a plant at any rank, and so on), and
  it is held as an `EntityRef`.
- **Read models are computed when read and never stored:** the timeline, conditions and patterns.

How to read the diagrams:

- **Colours:**
  - purple for an `Aggregate`;
  - blue for an `Entity`;
  - green for a `ValueObject` (and the enum);
  - amber for a `ReadModel`;
  - grey for another domain's `NamedEntity`.
- **Arrow styles:**
  - A diamond (`*--`) means the owner holds the part: an entry its values, the `Stakeout` aggregate its info and
    finds.
  - A solid arrow (`-->`) is a reference by id inside ecology.
  - A dashed arrow (`..>`) is a reference by name to another domain, or a read model pointing at what it reads.
- **`?` on a component** means it can be null.
- **Each type's components are drawn once**, in the diagram that owns it. Elsewhere it appears as a bare box with
  only its marker.
- **`SoilReading`** nests inside `Conditions`. `Group` and `RateGroup` nest inside `Pattern`.
- **`CatalogueEntry`** stands for whichever `NamedEntity` an `EntityRef` names: an insect species, a plant genus, and
  so on.
- **Ids never cross domains.** `Sighting`, `StakeoutInfo`, `StakeoutFind`, `Story` and `SightingPhoto` are referenced
  only from inside ecology. Other domains are reached only by name.

### A sighting

What a naturalist saw at one time, with its photos.

```mermaid
classDiagram
    direction LR
    class Sighting {
        <<Entity>>
        SightingId id
        NaturalistName observedBy
        List~Participant~ participants
        List~Interaction~ interactions
        Instant observedOn
        ZoneName zone?
        SubZoneName subZone?
        GridCell area?
        String notes?
        Identification identification?
    }
    class SightingPhoto {
        <<Entity>>
        SightingPhotoId id
        SightingId sightingId
        Instant dateAdded
        FileName resourceName
        List~EntityRef~ shows
    }
    class Participant {
        <<ValueObject>>
        EntityRef subject
        Integer count?
        String stage?
    }
    class Interaction {
        <<ValueObject>>
        EntityRef subject
        InteractionKind kind
        EntityRef object
    }
    class Identification {
        <<ValueObject>>
        Double confidence
        String evidence
        List~Candidate~ alternatives
    }
    class GridCell {
        <<ValueObject>>
        int latIndex
        int lonIndex
    }
    class EntityRef {
        <<ValueObject>>
        DomainId domain
        EntityName name
    }
    class InteractionKind {
        <<enumeration>>
        NECTAR_FROM
        POLLEN_FROM
        EATS
        LAYS_EGGS_IN
        PARASITE_OF
        PREYS_ON
        RESTS_ON
        VISITS
        GROWS_IN
    }
    Sighting *-- "1..*" Participant
    Sighting *-- "0..*" Interaction
    Sighting *-- "0..1" Identification
    Sighting *-- "0..1" GridCell
    SightingPhoto --> "1" Sighting : sightingId
    SightingPhoto --> "0..*" EntityRef : shows
    Participant *-- EntityRef
    Interaction *-- "2" EntityRef
    Interaction --> InteractionKind
    style Sighting fill:#dbeafe,stroke:#2563eb
    style SightingPhoto fill:#dbeafe,stroke:#2563eb
    style Participant fill:#dcfce7,stroke:#16a34a
    style Interaction fill:#dcfce7,stroke:#16a34a
    style Identification fill:#dcfce7,stroke:#16a34a
    style GridCell fill:#dcfce7,stroke:#16a34a
    style EntityRef fill:#dcfce7,stroke:#16a34a
    style InteractionKind fill:#dcfce7,stroke:#16a34a
```

### A stakeout

The one aggregate: a timed watch of one target and what came to it, recorded, revised and deleted as a unit.

```mermaid
classDiagram
    direction LR
    class Stakeout {
        <<Aggregate>>
        StakeoutInfo info
        List~StakeoutFind~ finds
    }
    class StakeoutInfo {
        <<Entity · AggregateRoot>>
        StakeoutId id
        NaturalistName observedBy
        Participant target
        Instant startedOn
        Duration duration
        ZoneName zone?
        SubZoneName subZone?
        GridCell area?
        String notes?
    }
    class StakeoutFind {
        <<Entity>>
        StakeoutFindId id
        StakeoutId stakeoutId
        EntityRef subject
        InteractionKind kind
        Integer count
    }
    class Participant {
        <<ValueObject>>
    }
    class GridCell {
        <<ValueObject>>
    }
    class EntityRef {
        <<ValueObject>>
    }
    class InteractionKind {
        <<enumeration>>
    }
    Stakeout *-- "1" StakeoutInfo : info
    Stakeout *-- "0..*" StakeoutFind : finds
    StakeoutFind --> "1" StakeoutInfo : stakeoutId
    StakeoutInfo *-- "1" Participant : target
    StakeoutInfo *-- "0..1" GridCell
    StakeoutFind *-- EntityRef : subject
    StakeoutFind --> InteractionKind
    style Stakeout fill:#ede9fe,stroke:#7c3aed
    style StakeoutInfo fill:#dbeafe,stroke:#2563eb
    style StakeoutFind fill:#dbeafe,stroke:#2563eb
    style Participant fill:#dcfce7,stroke:#16a34a
    style GridCell fill:#dcfce7,stroke:#16a34a
    style EntityRef fill:#dcfce7,stroke:#16a34a
    style InteractionKind fill:#dcfce7,stroke:#16a34a
```

### A story

The naturalist's own account, linked by id to their sightings and stakeouts.

```mermaid
classDiagram
    direction LR
    class Story {
        <<Entity>>
        StoryId id
        NaturalistName writtenBy
        String title
        String body
        List~SightingId~ sightings
        List~StakeoutId~ stakeouts
        Instant writtenOn
    }
    class Sighting {
        <<Entity>>
    }
    class Stakeout {
        <<Aggregate>>
    }
    Story --> "0..*" Sighting : sightings
    Story --> "0..*" Stakeout : stakeouts
    style Story fill:#dbeafe,stroke:#2563eb
    style Sighting fill:#dbeafe,stroke:#2563eb
    style Stakeout fill:#ede9fe,stroke:#7c3aed
```

### What ecology points at in other domains

Every link out of ecology is by name. Ids never leave the domain.

```mermaid
classDiagram
    direction LR
    class Naturalist {
        <<NamedEntity · naturalists>>
    }
    class ZoneInfo {
        <<NamedEntity · zone>>
    }
    class SubZone {
        <<NamedEntity · zone>>
    }
    class SoilProfileInfo {
        <<NamedEntity · soil>>
    }
    class CatalogueEntry {
        <<NamedEntity · any organism domain>>
    }
    class Sighting {
        <<Entity>>
    }
    class StakeoutInfo {
        <<Entity · AggregateRoot>>
    }
    class Story {
        <<Entity>>
    }
    class EntityRef {
        <<ValueObject>>
    }
    Sighting ..> Naturalist : observedBy
    StakeoutInfo ..> Naturalist : observedBy
    Story ..> Naturalist : writtenBy
    Sighting ..> ZoneInfo : zone
    Sighting ..> SubZone : subZone
    StakeoutInfo ..> ZoneInfo : zone
    StakeoutInfo ..> SubZone : subZone
    SubZone ..> SoilProfileInfo : soilProfile
    EntityRef ..> CatalogueEntry : domain + name
    style Naturalist fill:#f3f4f6,stroke:#9ca3af
    style ZoneInfo fill:#f3f4f6,stroke:#9ca3af
    style SubZone fill:#f3f4f6,stroke:#9ca3af
    style SoilProfileInfo fill:#f3f4f6,stroke:#9ca3af
    style CatalogueEntry fill:#f3f4f6,stroke:#9ca3af
    style Sighting fill:#dbeafe,stroke:#2563eb
    style StakeoutInfo fill:#dbeafe,stroke:#2563eb
    style Story fill:#dbeafe,stroke:#2563eb
    style EntityRef fill:#dcfce7,stroke:#16a34a
```

### The journal list

The `/journal` page: one newest-first list across every kind of entry.

```mermaid
classDiagram
    direction LR
    class JournalTimeline {
        <<ReadModel>>
        List~JournalEntry~ entries
        JournalCursor older?
    }
    class JournalEntry {
        <<ReadModel>>
        OfSighting | OfStakeout | OfStory
        Instant at()
        JournalCursor position()
    }
    class JournalCursor {
        <<ValueObject>>
        Instant at
        UUID tieBreak
    }
    class Sighting {
        <<Entity>>
    }
    class Stakeout {
        <<Aggregate>>
    }
    class Story {
        <<Entity>>
    }
    JournalTimeline *-- "0..*" JournalEntry
    JournalTimeline *-- "0..1" JournalCursor : older
    JournalEntry ..> Sighting
    JournalEntry ..> Stakeout
    JournalEntry ..> Story
    style JournalTimeline fill:#fef3c7,stroke:#d97706
    style JournalEntry fill:#fef3c7,stroke:#d97706
    style JournalCursor fill:#dcfce7,stroke:#16a34a
    style Sighting fill:#dbeafe,stroke:#2563eb
    style Stakeout fill:#ede9fe,stroke:#7c3aed
    style Story fill:#dbeafe,stroke:#2563eb
```

### Conditions

Looked up when an entry is read, never stored on it.

```mermaid
classDiagram
    direction LR
    class JournalConditions {
        <<ReadModel>>
        Map sightings : SightingId to Conditions
        Map stakeouts : StakeoutId to Conditions
    }
    class Conditions {
        <<ReadModel>>
        SoilProfileName soilProfile?
        SoilReading soilTemperature?
    }
    class SoilReading {
        <<ValueObject>>
        BigDecimal celsius
        DepthInches depth
        Instant recordedAt
        SensorName sensor
    }
    class Sensor {
        <<NamedEntity · sensors>>
    }
    class SoilProfileInfo {
        <<NamedEntity · soil>>
    }
    JournalConditions *-- "0..*" Conditions
    Conditions ..> SoilProfileInfo : soilProfile
    Conditions *-- "0..1" SoilReading
    SoilReading ..> Sensor : sensor
    style JournalConditions fill:#fef3c7,stroke:#d97706
    style Conditions fill:#fef3c7,stroke:#d97706
    style SoilReading fill:#dcfce7,stroke:#16a34a
    style Sensor fill:#f3f4f6,stroke:#9ca3af
    style SoilProfileInfo fill:#f3f4f6,stroke:#9ca3af
```

### Patterns and the participant picker

Computed over one naturalist's own journal.

```mermaid
classDiagram
    direction LR
    class Pattern {
        <<ReadModel>>
        PatternSubject subject
        LocalDate firstSeen?
        LocalDate lastSeen?
        List~Group~ sightingsBySoil
        List~Group~ sightingsBySoilTemperature
        List~RateGroup~ stakeoutRatesBySoil
        List~SightingId~ sightings
        List~StakeoutId~ stakeouts
        List~JournalEntry~ entries
    }
    class PatternSubject {
        <<ValueObject>>
        Of(EntityRef participant)
        Between(EntityRef subject, InteractionKind kind, EntityRef object)
    }
    class Group {
        <<ValueObject>>
        String label
        Integer count
        List~SightingId~ entries
    }
    class RateGroup {
        <<ValueObject>>
        String label
        BigDecimal perTenMinutes
        Duration watched
        List~StakeoutId~ entries
    }
    class ParticipantCandidate {
        <<ValueObject>>
        EntityRef ref
        String rank
    }
    class JournalEntry {
        <<ReadModel>>
    }
    class EntityRef {
        <<ValueObject>>
    }
    class InteractionKind {
        <<enumeration>>
    }
    Pattern *-- PatternSubject
    Pattern *-- "0..*" Group
    Pattern *-- "0..*" RateGroup
    Pattern *-- "0..*" JournalEntry : entries
    PatternSubject --> InteractionKind
    ParticipantCandidate *-- EntityRef
    style Pattern fill:#fef3c7,stroke:#d97706
    style PatternSubject fill:#dcfce7,stroke:#16a34a
    style Group fill:#dcfce7,stroke:#16a34a
    style RateGroup fill:#dcfce7,stroke:#16a34a
    style ParticipantCandidate fill:#dcfce7,stroke:#16a34a
    style JournalEntry fill:#fef3c7,stroke:#d97706
    style EntityRef fill:#dcfce7,stroke:#16a34a
    style InteractionKind fill:#dcfce7,stroke:#16a34a
```
