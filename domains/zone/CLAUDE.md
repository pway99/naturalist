# Zone Domain

## Domain Vocabulary

**Zone** — Aggregate root. A named physical space with permanent geographic, solar,
and substrate characteristics. Exists independently of its occupants.

**SubZone** — Entity within Zone aggregate. A named spatial subdivision within a Zone
with distinct management characteristics. Emerged from April 7 2026 TSWV outbreak management.

**MulchType** — STRAW (HIGH thrips habitat risk), PINE_NEEDLE (LOW), WOOL (VERY_LOW — lanolin
deters insects), BURLAP_COLLAR, BARE.

**TreatmentTarget** — Sealed interface: `ZoneTreatmentTarget | SubZoneTreatmentTarget`.
Enables exhaustive pattern matching at application layer.

**PestPressureRecord** — Immutable value object. Dated record of pest or disease pressure
in a SubZone. Drives crop rotation decisions.

**SubstrateType** — NATIVE_CLAY, RAISED_BED_AMENDED, NATIVE_CLAY_AMENDED, CONTAINER.
Determines drainage characteristics and biological amplification factor.

## Domain Model

**Zone** — Aggregate root. A named physical space with permanent geographic, solar,
and substrate characteristics. Exists independently of its occupants.

**SubZone** — Entity within Zone aggregate. A named spatial subdivision with distinct
management characteristics. Emerged from April 7 2026 TSWV outbreak management.

**ZoneInfo** — `Entity<ZoneId>`. The zone's UUIDv7 id, its name (a `ZoneName` such as "Box 1"), its type, its `owner` (a `NaturalistName`) and its
`ZoneSharing` (`PRIVATE` or `EVERYONE`). `visibleTo(naturalist)` is true for the owner and, when shared with everyone, for anyone.
A name is unique per owner whatever its case (a unique index on `(owner_name, lower(name))`); it is kept as typed.
`ZoneCommand` is the write port: `add` (a new zone starts `PRIVATE`), `rename`, `changeType`, `share`. A zone that does not exist and one
another naturalist owns are both `NotZoneOwnerException`; a name the owner already uses is `ZoneNameTakenException`
(a pre-check, with the repository's unique constraint as the backstop for a race).
`ZoneId` lives in `domains/identifiers`, so other domains hold it by value (ADR-022, Amendment 1).

**ZonePhoto** — `Entity<ZonePhotoId>`. A dated photo in a zone's gallery: its zone, `takenOn` (the day the owner says
it shows), `dateAdded` and `photo`, the `PhotoId` of the photo stored once in the photos domain (`zone-core →
photos-api`). `ZoneCommand.photos()` is the gallery's write port (`PhotoCommand`): `addAll` checks the owner before any
photo is stored, stores it through the photos domain's `PhotoCommand` (owned by the zone's owner, and as visible as the
zone: public while it is shared with everyone, private otherwise), then writes the row (a refused or failed row releases
the photo); an upload that is refused or fails is skipped and counted, and the rest still go in. `remove` deletes the
row, then releases the photo (a failed release is counted, `photoRelease`, not thrown). Only the owner changes a
gallery. The gallery's tiles are `/photos/{photo}/tile`, served by the photos domain to whoever may see the photo.
A zone shared with everyone serves its photos to anyone, signed in or not: `GET /photos/**` is open and the photo is
`PUBLIC` (served `public, no-cache`, so making the zone private again takes effect at once).

**A gallery is as visible as its zone.** `ZoneCommand.share` sets every gallery photo's visibility in one batched
`PhotoCommand.setVisibility` call (one read of the gallery, `getByZone`): `EVERYONE` publishes them, `PRIVATE` makes
them private again. The order means a private zone never has public photos. Going private, the photos change first;
a failure is rethrown (`photosHide`, RETHROWN) and the zone stays shared, so the owner can try again. Going
public, the zone changes first; a failure after that is counted (`photosShow`, SWALLOWED), not thrown, and
visitors see the zone without its tiles until it is shared again. Both directions set the photos even when the zone
already had that sharing, so sharing again repairs a change that failed. The fixture's shared zones (Backyard, Box 1)
have public photos in `photos.json`.

**Visibility outside the zone domain.** Garden and soil read zone names without a viewer check
(`GardenController.zoneNames`, `SoilsController.zoneNames`): nothing there can yet attach to a private zone. The first
write path that attaches a planting or a soil profile to a zone must filter with `ZoneInfo.visibleTo`.

**Boundary** — ValueObject. `areaSqft()` and spatial coordinates.

**Microclimate** — ValueObject. `summerThermalRisk()`, shading characteristics.

**SunExposure** — ValueObject. `hasAfternoonShade()`, orientation.

## SubZone Design

SubZone was introduced as a named sub-division within a Zone when TSWV management
required tracking pest pressure at a finer granularity than the whole Zone.

Key SubZone fields:

- `@Nullable SoilProfileName soilProfileName` — links to a SoilProfile (nullable: not all sub-zones have a dedicated
  soil profile)
- `ThripsHabitatRisk surfaceHabitatRisk` — driven by `MulchType`
- `List<PestPressureRecord> pestPressureHistory` — immutable historical records

**PestPressureRecord** — Immutable value object. Dated record of pest or disease pressure
in a SubZone. Drives crop rotation decisions.

## TreatmentTarget (sealed interface)

```java
sealed interface TreatmentTarget permits ZoneTreatmentTarget, SubZoneTreatmentTarget {}
```

Enables exhaustive pattern matching at the application layer when a treatment
applies to either an entire Zone or a specific SubZone.

## MulchType and Thrips Habitat Risk

| MulchType     | ThripsHabitatRisk | Notes                             |
|---------------|-------------------|-----------------------------------|
| STRAW         | HIGH              | High thrips overwintering habitat |
| PINE_NEEDLE   | LOW               |                                   |
| WOOL          | VERY_LOW          | Lanolin deters insects            |
| BURLAP_COLLAR | —                 |                                   |
| BARE          | —                 |                                   |

## SubstrateType

NATIVE_CLAY, RAISED_BED_AMENDED, NATIVE_CLAY_AMENDED, CONTAINER.
Determines drainage characteristics and biological amplification factor.

## Zone Delegate Methods

Zone delegates to its child value objects for convenience accessors:

```java
public ZoneId zone()                { return zoneInfo.id(); }
public ZoneType zoneType()            { return zoneInfo.type(); }
public double areaSqft()              { return boundary.areaSqft(); }
public ThermalRisk summerThermalRisk(){ return microclimate.summerThermalRisk(); }
public boolean hasAfternoonShade()    { return sunExposure.hasAfternoonShade(); }
```

These are behavior methods — not record components. Do not confuse with record accessors.

## Pending: GardenZoneFixtures

Populate ZoneRepository with real property zones. Each zone needs:
substrate type, sun exposure, aspect, area, summer thermal risk.

## zone-console

`/zones` (`ZonesController`): the viewer's own zones and those other naturalists share with everyone; `/zones/new`
adds one (with optional photos, and `then=sighting|stakeout|zone-stakeout` to go on to a journal form);
`/zones/{zone}` is a zone's page, with "Watch this zone" (`/journal/stakeouts/zone/new?zone=`), the owner's controls
(`POST .../name`, `.../type`, `.../sharing`) and its gallery (`POST .../photos`,
`POST .../photos/{photo}/delete`; the photos themselves are served at `/photos/{id}` by the photos domain). A malformed id, a missing zone, a zone
the viewer cannot see and a change by someone who is not the owner are all the same `404`.
