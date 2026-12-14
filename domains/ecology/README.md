# Ecology

A naturalist's private log: sightings, timed watches and stories. Vocabulary and rules are in
[`CLAUDE.md`](CLAUDE.md), and the design is in
[`docs/plans/2026-12-13-ecology-domain-design.md`](../../docs/plans/2026-12-13-ecology-domain-design.md).

## Model

These are the types in `ecology-api` (package `com.naturalist.ecology.log`), each tagged with the framework marker
it implements.

- **No aggregates.** Each entry is an `Entity` that stands on its own.
- **No named entities of its own.** The `NamedEntity` records tagged with another domain's name belong to that domain. Ecology holds
  only their names. A participant can be anything in the catalogue (an insect, a plant at any rank, and so on), and
  it is held as an `EntityRef`.
- **Read models are computed when read and never stored:** the timeline, conditions and patterns.

```mermaid
classDiagram
    direction LR

    %% ---- entities (UUIDv7 ids, owner-only) ----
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
    class Watch {
        <<Entity>>
        WatchId id
        NaturalistName observedBy
        Participant target
        Instant startedOn
        Duration duration
        List~Found~ found
        ZoneName zone?
        SubZoneName subZone?
        GridCell area?
        String notes?
    }
    class Story {
        <<Entity>>
        StoryId id
        NaturalistName writtenBy
        String title
        String body
        List~SightingId~ sightings
        List~WatchId~ watches
        Instant writtenOn
    }
    class SightingPhoto {
        <<Entity>>
        SightingPhotoId id
        SightingId sightingId
        Instant dateAdded
        FileName resourceName
    }

    %% ---- value objects ----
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
    class Found {
        <<ValueObject>>
        EntityRef subject
        InteractionKind kind
        Integer count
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
    class GridCell {
        <<ValueObject>>
        int latIndex
        int lonIndex
    }
    class Identification {
        <<ValueObject>>
        Double confidence
        String evidence
        List~Candidate~ alternatives
    }
    class LogCursor {
        <<ValueObject>>
        Instant at
        UUID tieBreak
    }
    class PatternSubject {
        <<ValueObject>>
        Of(EntityRef participant)
        Between(EntityRef subject, InteractionKind kind, EntityRef object)
    }
    class SoilReading {
        <<ValueObject>>
        BigDecimal celsius
        DepthInches depth
        Instant recordedAt
        SensorName sensor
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
        List~WatchId~ entries
    }
    class ParticipantCandidate {
        <<ValueObject>>
        EntityRef ref
        String rank
    }

    %% ---- read models (computed when read, never stored) ----
    class LogTimeline {
        <<ReadModel>>
        List~LogEntry~ entries
        LogCursor older?
    }
    class LogEntry {
        <<ReadModel>>
        OfSighting | OfWatch | OfStory
        Instant at()
        LogCursor position()
    }
    class Conditions {
        <<ReadModel>>
        SoilProfileName soilProfile?
        SoilReading soilTemperature?
    }
    class LogConditions {
        <<ReadModel>>
        Map sightings : SightingId to Conditions
        Map watches : WatchId to Conditions
    }
    class Pattern {
        <<ReadModel>>
        PatternSubject subject
        LocalDate firstSeen?
        LocalDate lastSeen?
        List~Group~ sightingsBySoil
        List~Group~ sightingsBySoilTemperature
        List~RateGroup~ watchRatesBySoil
        List~SightingId~ sightings
        List~WatchId~ watches
        List~LogEntry~ entries
    }

    %% ---- other domains' named entities, referenced by name ----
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
    class Sensor {
        <<NamedEntity · sensors>>
    }
    class CatalogueEntry {
        <<NamedEntity · any organism domain>>
    }

    %% composition: the value objects an entry owns
    Sighting *-- "1..*" Participant
    Sighting *-- "0..*" Interaction
    Sighting *-- "0..1" GridCell
    Sighting *-- "0..1" Identification
    Watch *-- "1" Participant : target
    Watch *-- "0..*" Found
    Watch *-- "0..1" GridCell
    Participant *-- EntityRef
    Interaction *-- "2" EntityRef
    Interaction --> InteractionKind
    Found *-- EntityRef
    Found --> InteractionKind

    %% references by id, inside ecology
    SightingPhoto --> "1" Sighting : sightingId
    Story --> "0..*" Sighting : sightings
    Story --> "0..*" Watch : watches

    %% references by name, to other domains
    Sighting ..> Naturalist : observedBy
    Watch ..> Naturalist : observedBy
    Story ..> Naturalist : writtenBy
    Sighting ..> ZoneInfo : zone
    Sighting ..> SubZone : subZone
    Watch ..> ZoneInfo : zone
    Watch ..> SubZone : subZone
    EntityRef ..> CatalogueEntry : domain + name
    SubZone ..> SoilProfileInfo : soilProfile

    %% read models
    LogTimeline *-- "0..*" LogEntry
    LogTimeline *-- "0..1" LogCursor : older
    LogEntry ..> Sighting
    LogEntry ..> Watch
    LogEntry ..> Story
    LogConditions *-- "0..*" Conditions
    Conditions ..> SoilProfileInfo : soilProfile
    Conditions *-- "0..1" SoilReading
    SoilReading ..> Sensor : sensor
    Pattern *-- PatternSubject
    Pattern *-- "0..*" Group
    Pattern *-- "0..*" RateGroup
    Pattern *-- "0..*" LogEntry : entries
    PatternSubject --> InteractionKind
    ParticipantCandidate *-- EntityRef

    %% colours by framework marker
    classDef entity fill:#dbeafe,stroke:#2563eb,color:#111
    classDef valueObject fill:#dcfce7,stroke:#16a34a,color:#111
    classDef readModel fill:#fef3c7,stroke:#d97706,color:#111
    classDef external fill:#f3f4f6,stroke:#9ca3af,color:#111
    cssClass "Sighting,Watch,Story,SightingPhoto" entity
    cssClass "Participant,Interaction,Found,EntityRef,InteractionKind,GridCell,Identification,LogCursor,PatternSubject,SoilReading,Group,RateGroup,ParticipantCandidate" valueObject
    cssClass "LogTimeline,LogEntry,Conditions,LogConditions,Pattern" readModel
    cssClass "Naturalist,ZoneInfo,SubZone,SoilProfileInfo,Sensor,CatalogueEntry" external
```

How to read the diagram:

- **Colours:** blue for an `Entity`, green for a `ValueObject` (and the enum), amber for a `ReadModel`, and grey for
  another domain's `NamedEntity`.
- **Arrow styles:**
  - A diamond (`*--`) means the entry owns the value: it is stored with it.
  - A solid arrow (`-->`) is a reference by id inside ecology.
  - A dashed arrow (`..>`) is a reference by name to another domain, or a read model pointing at what it reads.
- **`?` on a component** means it can be null.
- **`Found` and `SoilReading`** nest inside `Watch` and `Conditions`. `Group` and `RateGroup` nest inside
  `Pattern`.
- **`CatalogueEntry`** stands for whichever `NamedEntity` an `EntityRef` names: an insect species, a plant genus, and
  so on.
- **Ids never cross domains.** `Sighting`, `Watch`, `Story` and `SightingPhoto` are referenced only from inside
  ecology. Other domains are reached only by name.
