package com.naturalist.ecology.journal;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.measurements.DepthInches;
import com.naturalist.measurements.MoisturePercent;
import com.naturalist.measurements.TemperatureCelsius;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.sensors.Sensor;
import com.naturalist.sensors.SensorName;
import com.naturalist.sensors.SensorReading;
import com.naturalist.sensors.SensorReadingId;
import com.naturalist.sensors.SensorReadingTestEntitySource;
import com.naturalist.sensors.SensorTestEntitySource;
import com.naturalist.sensors.SensorsQuery;
import com.naturalist.soil.SoilProfileInfo;
import com.naturalist.soil.SoilProfileInfoQuery;
import com.naturalist.soil.SoilProfileInfoTestEntitySource;
import com.naturalist.soil.SoilProfileName;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.SubZoneTestEntitySource;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.ZoneQuery;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EcologyConditionQueryImplTest {

    private static final NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    private static final ZoneId BACKYARD = TestZoneIdentifiers.Zone.Backyard.id;
    private static final ZoneId BOX_1 = TestZoneIdentifiers.Zone.Box1.id;
    private static final SubZoneName NORTH = SubZoneName.of("backyard-north");
    private static final SubZoneName CENTER = SubZoneName.of("backyard-center");
    private static final SensorName BACKYARD_EC = SensorName.of("backyard-ec");
    private static final SensorName NORTH_PROBE = SensorName.of("north-probe");
    /** A day with no fixture readings, so a test's own readings are the only ones. */
    private static final Instant NOON = Instant.parse("2026-06-01T12:00:00Z");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ConditionQuery conditions;
    @Wired
    JournalQuery journal;
    @Wired
    ZoneQuery zoneQuery;
    @Wired
    SensorsQuery sensorsQuery;
    @Wired
    SoilProfileInfoQuery soilQuery;

    @Test
    void forEntries_nullSightings_throwsInvariantViolationException() {
        assertThatThrownBy(() -> conditions.forEntries(null, List.of()))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("sightings");
    }

    @Test
    void forEntries_nullStakeouts_throwsInvariantViolationException() {
        assertThatThrownBy(() -> conditions.forEntries(List.of(), null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("stakeouts");
    }

    @Test
    void forEntries_noEntries_isEmpty() {
        JournalConditions result = conditions.forEntries(List.of(), List.of());

        assertThat(result.sightings()).isEmpty();
        assertThat(result.stakeouts()).isEmpty();
    }

    @Test
    void forEntries_fixtureSighting_getsTheBackyardProfileAndTheNearestReading() {
        Sighting sighting = journal.sightings().getByName(TestEcologyIdentifiers.Sightings.BeeOnBorage.id).orElseThrow();

        Conditions result = conditions.forEntries(List.of(sighting), List.of()).of(sighting.id());

        assertThat(result.soilProfile()).isEqualTo(SoilProfileName.of("backyard"));
        assertThat(result.soilTemperature().celsius()).isEqualTo(celsius("29.3"));
        assertThat(result.soilTemperature().recordedAt()).isEqualTo(Instant.parse("2026-04-06T20:00:00Z"));
        assertThat(result.soilTemperature().sensor()).isEqualTo(BACKYARD_EC);
        assertThat(NamedValues.value(result.soilTemperature().depth())).isEqualByComparingTo("10");
        assertThat(result.recorded()).isTrue();
    }

    @Test
    void forEntries_aReadingExactlyTheWindowAway_isUsed_andOneMinuteMoreIsNot() {
        reading("2026-06-01T12:00:00Z", "18.5");
        Sighting inside = sighting(NOON.plus(Conditions.READING_WINDOW), BACKYARD, null);
        Sighting before = sighting(NOON.minus(Conditions.READING_WINDOW), BACKYARD, null);
        Sighting outside = sighting(NOON.plus(Conditions.READING_WINDOW).plusSeconds(60), BACKYARD, null);

        JournalConditions result = conditions.forEntries(List.of(inside, before, outside), List.of());

        assertThat(result.of(inside.id()).soilTemperature().celsius()).isEqualTo(celsius("18.5"));
        assertThat(result.of(before.id()).soilTemperature().celsius()).isEqualTo(celsius("18.5"));
        assertThat(result.of(outside.id()).soilTemperature()).isNull();
        assertThat(result.of(outside.id()).soilProfile()).isEqualTo(SoilProfileName.of("backyard"));
    }

    @Test
    void forEntries_twoReadingsEquallyNear_theEarlierWins() {
        reading("2026-06-01T11:00:00Z", "17.0");
        reading("2026-06-01T13:00:00Z", "19.0");
        Sighting sighting = sighting(NOON, BACKYARD, null);

        Conditions result = conditions.forEntries(List.of(sighting), List.of()).of(sighting.id());

        assertThat(result.soilTemperature().celsius()).isEqualTo(celsius("17.0"));
    }

    @Test
    void forEntries_theNearerReadingWinsOverAnEarlierOne() {
        reading("2026-06-01T11:00:00Z", "17.0");
        reading("2026-06-01T12:30:00Z", "19.0");
        Sighting sighting = sighting(NOON, BACKYARD, null);

        Conditions result = conditions.forEntries(List.of(sighting), List.of()).of(sighting.id());

        assertThat(result.soilTemperature().celsius()).isEqualTo(celsius("19.0"));
    }

    @Test
    void forEntries_aStakeoutIsPlacedAtItsMidpoint() {
        reading("2026-06-01T14:00:00Z", "21.0");
        Stakeout long3h = stakeout(NOON.minusSeconds(3600), Duration.ofHours(4), BACKYARD, null);
        Stakeout outOfReach = stakeout(NOON.minusSeconds(3 * 3600), Duration.ofMinutes(10), BACKYARD, null);

        JournalConditions result = conditions.forEntries(List.of(), List.of(long3h, outOfReach));

        // Midpoint 13:00 is one hour from 14:00; the start alone (09:00) is five hours away.
        assertThat(result.of(long3h.id()).soilTemperature().celsius()).isEqualTo(celsius("21.0"));
        assertThat(result.of(outOfReach.id()).soilTemperature()).isNull();
    }

    @Test
    void forEntries_fixtureStakeout_isPlacedAtItsMidpoint() {
        Stakeout stakeout = journal.stakeouts().forNaturalistAndId(PATRICK, TestEcologyIdentifiers.Stakeouts.BorageBees.id)
                .orElseThrow();

        Conditions result = conditions.forEntries(List.of(), List.of(stakeout)).of(stakeout.id());

        assertThat(result.soilProfile()).isEqualTo(SoilProfileName.of("backyard"));
        assertThat(result.soilTemperature()).isNotNull();
    }

    @Test
    void forEntries_aZoneStakeout_isLookedUpFromItsZone() {
        reading("2026-06-01T12:00:00Z", "18.5");
        Stakeout watched = Stakeout.of(StakeoutInfo.ofZone(PATRICK, NOON, Duration.ofMinutes(10), BACKYARD, null, null),
                List.of());

        Conditions result = conditions.forEntries(List.of(), List.of(watched)).of(watched.id());

        assertThat(result.soilProfile()).isEqualTo(SoilProfileName.of("backyard"));
        assertThat(result.soilTemperature().celsius()).isEqualTo(celsius("18.5"));
    }

    @Test
    void forEntries_aSubZoneEntryPrefersItsSubZonesSensor() {
        sensor(NORTH_PROBE, BACKYARD, NORTH, "6.0");
        reading(BACKYARD_EC, BACKYARD, null, "2026-06-01T12:00:00Z", "20.0");
        reading(NORTH_PROBE, BACKYARD, NORTH, "2026-06-01T11:00:00Z", "18.0");
        Sighting north = sighting(NOON, BACKYARD, NORTH);
        Sighting center = sighting(NOON, BACKYARD, CENTER);
        Sighting wholeZone = sighting(NOON, BACKYARD, null);

        JournalConditions result = conditions.forEntries(List.of(north, center, wholeZone), List.of());

        assertThat(result.of(north.id()).soilTemperature().sensor()).isEqualTo(NORTH_PROBE);
        assertThat(NamedValues.value(result.of(north.id()).soilTemperature().depth())).isEqualByComparingTo("6");
        assertThat(result.of(center.id()).soilTemperature().sensor()).isEqualTo(BACKYARD_EC);
        assertThat(result.of(wholeZone.id()).soilTemperature().sensor()).isEqualTo(BACKYARD_EC);
    }

    @Test
    void forEntries_aSubZoneSensorWithNothingInTheWindow_fallsBackToTheZonesSensors() {
        sensor(NORTH_PROBE, BACKYARD, NORTH, "6.0");
        reading(BACKYARD_EC, BACKYARD, null, "2026-06-01T12:00:00Z", "20.0");
        reading(NORTH_PROBE, BACKYARD, NORTH, "2026-06-01T06:00:00Z", "12.0");
        Sighting north = sighting(NOON, BACKYARD, NORTH);

        Conditions result = conditions.forEntries(List.of(north), List.of()).of(north.id());

        assertThat(result.soilTemperature().sensor()).isEqualTo(BACKYARD_EC);
    }

    @Test
    void forEntries_aReadingWithoutTemperature_isNeverACandidate() {
        Sighting box = sighting(Instant.parse("2026-04-06T12:00:00Z"), BOX_1, null);

        Conditions result = conditions.forEntries(List.of(box), List.of()).of(box.id());

        assertThat(result.soilProfile()).isEqualTo(SoilProfileName.of("box1"));
        assertThat(result.soilTemperature()).isNull();
        assertThat(result.recorded()).isTrue();
    }

    @Test
    void forEntries_aSubZonesOwnProfile_winsOverTheZones() {
        nte.getNamed(SoilProfileInfoTestEntitySource.class).insert(
                new SoilProfileInfo(SoilProfileName.of("north-rows"), BACKYARD, NORTH));
        SubZoneTestEntitySource subZones = nte.getNamed(SubZoneTestEntitySource.class);
        subZones.update(subZones.getByName(NORTH).orElseThrow().withSoilProfileName(SoilProfileName.of("north-rows")));
        Sighting north = sighting(NOON, BACKYARD, NORTH);
        Sighting center = sighting(NOON, BACKYARD, CENTER);

        JournalConditions result = conditions.forEntries(List.of(north, center), List.of());

        assertThat(result.of(north.id()).soilProfile()).isEqualTo(SoilProfileName.of("north-rows"));
        assertThat(result.of(center.id()).soilProfile()).isEqualTo(SoilProfileName.of("backyard"));
    }

    @Test
    void forEntries_aSubZoneScopedProfileIsNotTheZonesProfile() {
        nte.getNamed(SoilProfileInfoTestEntitySource.class).insert(
                new SoilProfileInfo(SoilProfileName.of("a-corner"), BOX_1, SubZoneName.of("box-1-corner")));
        Sighting box = sighting(NOON, BOX_1, null);

        Conditions result = conditions.forEntries(List.of(box), List.of()).of(box.id());

        assertThat(result.soilProfile()).isEqualTo(SoilProfileName.of("box1"));
    }

    @Test
    void forEntries_anEntryWithNoZone_hasNoConditions() {
        Sighting nowhere = sighting(Instant.parse("2026-04-06T20:00:00Z"), null, null);
        Stakeout stakeoutNowhere = stakeout(Instant.parse("2026-04-06T20:00:00Z"), Duration.ofMinutes(10), null, null);

        JournalConditions result = conditions.forEntries(List.of(nowhere), List.of(stakeoutNowhere));

        assertThat(result.of(nowhere.id()).recorded()).isFalse();
        assertThat(result.of(stakeoutNowhere.id()).recorded()).isFalse();
        assertThat(result.of(SightingId.create())).isEqualTo(Conditions.none());
        assertThat(result.of(StakeoutId.create())).isEqualTo(Conditions.none());
    }

    @Test
    void forEntries_aZoneWithNothingKnown_hasNoConditions() {
        Sighting meadow = sighting(NOON, ZoneId.create(), null);

        Conditions result = conditions.forEntries(List.of(meadow), List.of()).of(meadow.id());

        assertThat(result.recorded()).isFalse();
        assertThat(result.soilProfile()).isNull();
        assertThat(result.soilTemperature()).isNull();
    }

    /** A page of twenty entries across two zones: one read of each source, whatever the count. */
    @Test
    void forEntries_aPageOfTwentyAcrossTwoZones_isOneReadOfEachSource() {
        AtomicInteger subZoneReads = new AtomicInteger();
        AtomicInteger sensorReads = new AtomicInteger();
        AtomicInteger readingReads = new AtomicInteger();
        AtomicInteger soilReads = new AtomicInteger();
        ZoneQuery.SubZoneQuery countedSubZones = counting(ZoneQuery.SubZoneQuery.class, zoneQuery.subZones(),
                "forZones", subZoneReads);
        SensorsQuery.SensorQuery countedSensors = counting(SensorsQuery.SensorQuery.class, sensorsQuery.sensors(),
                "forZones", sensorReads);
        SensorsQuery.ReadingQuery countedReadings = counting(SensorsQuery.ReadingQuery.class,
                sensorsQuery.readings(), "forZonesBetween", readingReads);
        EcologyConditionQueryImpl counted = new EcologyConditionQueryImpl(
                new ZoneQuery() {
                    @Override
                    public InfoQuery info() {
                        return zoneQuery.info();
                    }

                    @Override
                    public SubZoneQuery subZones() {
                        return countedSubZones;
                    }

                    @Override
                    public PhotoQuery photos() {
                        return zoneQuery.photos();
                    }
                },
                new SensorsQuery() {
                    @Override
                    public SensorQuery sensors() {
                        return countedSensors;
                    }

                    @Override
                    public ReadingQuery readings() {
                        return countedReadings;
                    }
                },
                counting(SoilProfileInfoQuery.class, soilQuery, "forZones", soilReads));
        List<Sighting> sightings = new ArrayList<>();
        List<Stakeout> stakeouts = new ArrayList<>();
        for (int n = 0; n < 10; n++) {
            Instant at = Instant.parse("2026-04-04T00:00:00Z").plus(Duration.ofHours(7L * n));
            sightings.add(sighting(at, n % 2 == 0 ? BACKYARD : BOX_1, n % 4 == 0 ? NORTH : null));
            stakeouts.add(stakeout(at, Duration.ofMinutes(20), n % 2 == 0 ? BOX_1 : BACKYARD, null));
        }

        JournalConditions result = counted.forEntries(sightings, stakeouts);

        assertThat(subZoneReads).hasValue(1);
        assertThat(sensorReads).hasValue(1);
        assertThat(readingReads).hasValue(1);
        assertThat(soilReads).hasValue(1);
        assertThat(sightings).allSatisfy(s -> assertThat(result.of(s.id()).recorded()).isTrue());
        assertThat(stakeouts).allSatisfy(w -> assertThat(result.of(w.id()).recorded()).isTrue());
    }

    private Sighting sighting(Instant at, ZoneId zone, SubZoneName subZone) {
        return new Sighting(SightingId.create(), PATRICK,
                List.of(new Participant(EcologyFixtureRefs.HONEY_BEE, null, null)), List.of(), at, zone, subZone,
                null, null, null);
    }

    private Stakeout stakeout(Instant startedOn, Duration duration, ZoneId zone, SubZoneName subZone) {
        return Stakeout.of(StakeoutInfo.of(PATRICK, new Participant(EcologyFixtureRefs.BORAGE, null, null),
                startedOn, duration, zone, subZone, null, null), List.of());
    }

    private void sensor(SensorName name, ZoneId zone, SubZoneName subZone, String depthInches) {
        nte.getNamed(SensorTestEntitySource.class).insert(new Sensor(name, Sensor.SensorModel.WH52, zone, subZone,
                DepthInches.of(new BigDecimal(depthInches)), LocalDate.of(2026, 4, 1), null, false, null, null,
                null));
    }

    private void reading(String at, String celsius) {
        reading(BACKYARD_EC, BACKYARD, null, at, celsius);
    }

    private void reading(SensorName sensor, ZoneId zone, SubZoneName subZone, String at, String celsius) {
        nte.getNamed(SensorReadingTestEntitySource.class).insert(new SensorReading(SensorReadingId.create(), sensor,
                zone, subZone, Instant.parse(at), 300, MoisturePercent.of(new BigDecimal("40.0")), null,
                celsius(celsius), null));
    }

    private static TemperatureCelsius celsius(String degrees) {
        return TemperatureCelsius.of(new BigDecimal(degrees));
    }

    /** {@code target} behind {@code type}, counting each call to the one named method. */
    private static <T> T counting(Class<T> type, T target, String method, AtomicInteger calls) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (proxy, called, args) -> {
            if (called.getName().equals(method)) {
                calls.incrementAndGet();
            }
            try {
                return called.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }));
    }
}
