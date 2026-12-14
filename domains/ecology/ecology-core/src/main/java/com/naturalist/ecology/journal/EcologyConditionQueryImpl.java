package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.sensors.Sensor;
import com.naturalist.sensors.SensorName;
import com.naturalist.sensors.SensorReading;
import com.naturalist.sensors.SensorsQuery;
import com.naturalist.soil.SoilProfileInfo;
import com.naturalist.soil.SoilProfileInfoQuery;
import com.naturalist.soil.SoilProfileName;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import org.jspecify.annotations.Nullable;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Looks up the soil and soil temperature of a page of journal entries (the {@link ConditionQuery} port). A call makes
 * one read of the sub-zones, one of the sensors, one of the readings across the whole span of the page and one of
 * the soil profiles, however many entries or zones the page has; the rest is arithmetic in memory.
 *
 * <p>Soil profile: the entry's sub-zone's own profile, else its zone's profile that is not scoped to a sub-zone.
 * Soil temperature: the reading nearest the entry's time (a stakeout's midpoint) within
 * {@link Conditions#READING_WINDOW}, inclusive, taken by a sensor in the entry's sub-zone, else by any sensor in
 * its zone; of two equally near, the earlier. A reading without a temperature is never a candidate.
 */
@DomainService
class EcologyConditionQueryImpl implements ConditionQuery {

    private static final Observer observer = Observer.forClass(EcologyConditionQueryImpl.class);

    private final ZoneQuery zoneQuery;
    private final SensorsQuery sensorsQuery;
    private final SoilProfileInfoQuery soilQuery;

    EcologyConditionQueryImpl(ZoneQuery zoneQuery, SensorsQuery sensorsQuery, SoilProfileInfoQuery soilQuery) {
        this.zoneQuery = Objects.requireNonNull(zoneQuery, "zoneQuery");
        this.sensorsQuery = Objects.requireNonNull(sensorsQuery, "sensorsQuery");
        this.soilQuery = Objects.requireNonNull(soilQuery, "soilQuery");
    }

    @Override
    public JournalConditions forEntries(Collection<Sighting> sightings, Collection<Stakeout> stakeouts) {
        MethodObserver methodObserver = observer.forMethod("forEntries");
        methodObserver.arguments(i -> i
                .notNull(sightings, "sightings")
                .noNullElements(sightings, "sightings")
                .notNull(stakeouts, "stakeouts")
                .noNullElements(stakeouts, "stakeouts"))
                .throwWhenInvalid();
        List<Placed> placed = new ArrayList<>();
        for (Sighting sighting : sightings.stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, e) -> s.namedEntity(e, "sighting")))
                .toList()) {
            if (sighting.zone() != null) {
                placed.add(new Placed(sighting.id(), null, sighting.zone(), sighting.subZone(), sighting.observedOn()));
            }
        }
        for (Stakeout stakeout : stakeouts.stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, e) -> s.aggregate(e, "stakeout")))
                .toList()) {
            if (stakeout.zone() != null) {
                placed.add(new Placed(null, stakeout.id(), stakeout.zone(), stakeout.subZone(),
                        stakeout.startedOn().plus(stakeout.duration().dividedBy(2))));
            }
        }
        Map<SightingId, Conditions> sightingConditions = new HashMap<>();
        Map<StakeoutId, Conditions> stakeoutConditions = new HashMap<>();
        if (!placed.isEmpty()) {
            Lookup lookup = lookup(methodObserver, placed);
            for (Placed entry : placed) {
                Conditions conditions = lookup.conditionsOf(entry);
                if (!conditions.recorded()) {
                    continue;
                }
                if (entry.sighting() != null) {
                    sightingConditions.put(entry.sighting(), conditions);
                } else {
                    stakeoutConditions.put(entry.stakeout(), conditions);
                }
            }
        }
        return new JournalConditions(sightingConditions, stakeoutConditions);
    }

    private Lookup lookup(MethodObserver methodObserver, List<Placed> placed) {
        Set<ZoneName> zones = new HashSet<>();
        Instant earliest = placed.get(0).at();
        Instant latest = earliest;
        for (Placed entry : placed) {
            zones.add(entry.zone());
            earliest = entry.at().isBefore(earliest) ? entry.at() : earliest;
            latest = entry.at().isAfter(latest) ? entry.at() : latest;
        }
        Map<SubZoneName, SubZone> subZones = new HashMap<>();
        zoneQuery.subZones().forZones(zones).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "subZone")))
                .forEach(subZone -> subZones.put(subZone.name(), subZone));
        Map<SensorName, Sensor> sensors = new HashMap<>();
        sensorsQuery.sensors().forZones(zones).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "sensor")))
                .forEach(sensor -> sensors.put(sensor.name(), sensor));
        Map<ZoneName, SoilProfileName> zoneProfiles = new HashMap<>();
        soilQuery.forZones(zones).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "soilProfile")))
                .filter(profile -> !profile.isSubZoneScoped())
                .sorted(Comparator.comparing((SoilProfileInfo profile) -> NamedValues.value(profile.name())).reversed())
                .forEach(profile -> zoneProfiles.put(profile.zoneName(), profile.name()));
        Map<ZoneName, List<Candidate>> candidates = new HashMap<>();
        sensorsQuery.readings()
                .forZonesBetween(zones, earliest.minus(Conditions.READING_WINDOW),
                        latest.plus(Conditions.READING_WINDOW))
                .stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.namedEntity(e, "reading")))
                .filter(reading -> reading.temperatureCelsius() != null && sensors.containsKey(reading.sensorName()))
                .forEach(reading -> candidates
                        .computeIfAbsent(reading.zoneName(), zone -> new ArrayList<>())
                        .add(new Candidate(reading, sensors.get(reading.sensorName()))));
        candidates.values().forEach(each -> each.sort(Comparator.comparing(candidate -> candidate.reading().recordedAt())));
        return new Lookup(subZones, zoneProfiles, candidates);
    }

    /** One entry with the zone it names and the instant its conditions are read at. */
    private record Placed(@Nullable SightingId sighting, @Nullable StakeoutId stakeout, ZoneName zone,
                          @Nullable SubZoneName subZone, Instant at) {
    }

    /** A reading that has a temperature, with the sensor that took it. */
    private record Candidate(SensorReading reading, Sensor sensor) {
    }

    /** Everything the four reads returned, indexed to answer an entry without another read. */
    private record Lookup(Map<SubZoneName, SubZone> subZones, Map<ZoneName, SoilProfileName> zoneProfiles,
                          Map<ZoneName, List<Candidate>> candidates) {

        Conditions conditionsOf(Placed entry) {
            return new Conditions(profileOf(entry), temperatureOf(entry));
        }

        private @Nullable SoilProfileName profileOf(Placed entry) {
            SubZone subZone = entry.subZone() == null ? null : subZones.get(entry.subZone());
            if (subZone != null && subZone.soilProfileName() != null) {
                return subZone.soilProfileName();
            }
            return zoneProfiles.get(entry.zone());
        }

        private Conditions.@Nullable SoilReading temperatureOf(Placed entry) {
            List<Candidate> inZone = candidates.get(entry.zone());
            if (inZone == null) {
                return null;
            }
            Instant from = entry.at().minus(Conditions.READING_WINDOW);
            Instant to = entry.at().plus(Conditions.READING_WINDOW);
            Candidate nearestInSubZone = null;
            Candidate nearestInZone = null;
            for (Candidate candidate : inZone) {
                Instant recordedAt = candidate.reading().recordedAt();
                if (recordedAt.isBefore(from)) {
                    continue;
                }
                if (recordedAt.isAfter(to)) {
                    break;
                }
                nearestInZone = nearer(entry.at(), nearestInZone, candidate);
                if (entry.subZone() != null && entry.subZone().equals(candidate.sensor().subZoneName())) {
                    nearestInSubZone = nearer(entry.at(), nearestInSubZone, candidate);
                }
            }
            Candidate chosen = nearestInSubZone != null ? nearestInSubZone : nearestInZone;
            if (chosen == null) {
                return null;
            }
            return new Conditions.SoilReading(chosen.reading().temperatureCelsius(), chosen.sensor().depthInches(),
                    chosen.reading().recordedAt(), chosen.sensor().name());
        }

        /** The nearer of the two to {@code at}; candidates arrive earliest first, so a tie keeps the earlier. */
        private static Candidate nearer(Instant at, @Nullable Candidate best, Candidate candidate) {
            if (best == null) {
                return candidate;
            }
            Duration bestGap = Duration.between(best.reading().recordedAt(), at).abs();
            Duration gap = Duration.between(candidate.reading().recordedAt(), at).abs();
            return gap.compareTo(bestGap) < 0 ? candidate : best;
        }
    }
}
