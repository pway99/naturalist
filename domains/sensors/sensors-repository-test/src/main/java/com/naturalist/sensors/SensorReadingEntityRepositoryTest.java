package com.naturalist.sensors;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.measurements.MoisturePercent;
import com.naturalist.measurements.TemperatureCelsius;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link SensorsRepository.ReadingRepository}: the inherited
 * {@link EntityRepositoryTest} cases (ADR-002), plus the batched {@code getByZonesBetween}.
 */
interface SensorReadingEntityRepositoryTest extends EntityRepositoryTest<SensorReadingId, SensorReading> {

    com.naturalist.zone.ZoneId BACKYARD = com.naturalist.zone.TestZoneIdentifiers.Zone.Backyard.id;
    com.naturalist.zone.ZoneId BOX_1 = com.naturalist.zone.TestZoneIdentifiers.Zone.Box1.id;
    /** 13:00 local garden time (PDT) on 2026-04-06, i.e. 20:00Z. */
    Instant PEAK =
            ZonedDateTime.of(2026, 4, 6, 13, 0, 0, 0, ZoneId.of("America/Los_Angeles")).toInstant();

    @Override
    SensorsRepository.ReadingRepository repository();

    @Override
    default TestEntitySource<SensorReadingId, SensorReading> source() {
        return db.getNamed(SensorReadingTestEntitySource.class);
    }

    @Override
    default SensorReadingId notFoundName() {
        return TestSensorsIdentifiers.Readings.NotFound.id;
    }

    @Override
    default List<SensorReadingId> knownEntityNames() {
        return List.of(
                TestSensorsIdentifiers.Readings.BackyardPeak.id,
                TestSensorsIdentifiers.Readings.Box1First.id);
    }

    @Override
    default SensorReading newEntity() {
        return sample(SensorReadingId.create());
    }

    @Override
    default SensorReading ghostEntity() {
        return sample(SensorReadingId.create());
    }

    @Override
    default SensorReading modifiedEntity(SensorReading original) {
        return new SensorReading(
                original.id(),
                TestSensorsIdentifiers.Sensors.Box1Shallow.name,
                BOX_1,
                null,
                Instant.parse("2026-05-01T00:00:00Z"),
                333,
                MoisturePercent.of(new BigDecimal("70.1")),
                null,
                TemperatureCelsius.of(new BigDecimal("12.5")),
                RandomValue.string());
    }

    @Test
    default void getByZonesBetween_nullZones() {
        assertThatThrownBy(() -> repository().getByZonesBetween(null, PEAK, PEAK))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zones");
    }

    @Test
    default void getByZonesBetween_nullFrom() {
        assertThatThrownBy(() -> repository().getByZonesBetween(Set.of(BACKYARD), null, PEAK))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("from");
    }

    @Test
    default void getByZonesBetween_nullTo() {
        assertThatThrownBy(() -> repository().getByZonesBetween(Set.of(BACKYARD), PEAK, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("to");
    }

    @Test
    default void getByZonesBetween_fromAfterTo() {
        assertThatThrownBy(() -> repository().getByZonesBetween(Set.of(BACKYARD), PEAK, PEAK.minusSeconds(1)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("fromNotAfterTo");
    }

    @Test
    default void getByZonesBetween_windowWithNoReadings_returnsEmpty() {
        assertThat(repository().getByZonesBetween(Set.of(BACKYARD),
                Instant.parse("2027-01-01T00:00:00Z"), Instant.parse("2027-01-02T00:00:00Z"))).isEmpty();
    }

    /** The peak reading, 29.3 C (84.8 F), and none of box-1's readings, which are at the same instant. */
    @Test
    default void getByZonesBetween_peakWindow_returnsTheBackyardPeakOnly() {
        List<SensorReading> result = repository().getByZonesBetween(Set.of(BACKYARD), PEAK, PEAK);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().id()).isEqualTo(TestSensorsIdentifiers.Readings.BackyardPeak.id);
        assertThat(result.getFirst().temperatureCelsius())
                .isEqualTo(TemperatureCelsius.of(new BigDecimal("29.3")));
        assertThat(result).extracting(SensorReading::zone).containsOnly(BACKYARD);
    }

    /** Both zones, one window, one read: each zone contributes its own reading at that instant. */
    @Test
    default void getByZonesBetween_twoZones_returnsBoth() {
        List<SensorReading> result = repository().getByZonesBetween(Set.of(BACKYARD, BOX_1), PEAK, PEAK);

        assertThat(result).extracting(SensorReading::zone)
                .containsExactlyInAnyOrder(BACKYARD, BOX_1);
    }

    @Test
    default void getByZonesBetween_boundsAreInclusive() {
        List<SensorReading> result = repository().getByZonesBetween(Set.of(BACKYARD),
                PEAK.minusSeconds(4 * 3600), PEAK.plusSeconds(4 * 3600));

        assertThat(result).extracting(SensorReading::recordedAt)
                .containsExactlyInAnyOrder(PEAK.minusSeconds(4 * 3600), PEAK, PEAK.plusSeconds(4 * 3600));
    }

    private static SensorReading sample(SensorReadingId id) {
        return new SensorReading(
                id,
                TestSensorsIdentifiers.Sensors.BackyardEc.name,
                BACKYARD,
                null,
                Instant.parse("2026-04-20T12:00:00Z"),
                250,
                MoisturePercent.of(new BigDecimal("53.2")),
                null,
                null,
                null);
    }
}
