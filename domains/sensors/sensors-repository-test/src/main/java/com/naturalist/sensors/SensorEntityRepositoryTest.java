package com.naturalist.sensors;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.measurements.DepthInches;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link SensorsRepository.SensorRepository}: the inherited
 * {@link EntityRepositoryTest} cases (ADR-002), plus the batched {@code getByZoneNames}.
 */
interface SensorEntityRepositoryTest extends EntityRepositoryTest<SensorName, Sensor> {

    ZoneId BACKYARD = TestZoneIdentifiers.Zone.Backyard.id;
    ZoneId BOX_1 = TestZoneIdentifiers.Zone.Box1.id;

    @Override
    SensorsRepository.SensorRepository repository();

    @Override
    default TestEntitySource<SensorName, Sensor> source() {
        return db.getNamed(SensorTestEntitySource.class);
    }

    @Override
    default SensorName notFoundName() {
        return TestSensorsIdentifiers.Sensors.NotFound.name;
    }

    @Override
    default List<SensorName> knownEntityNames() {
        return List.of(
                TestSensorsIdentifiers.Sensors.BackyardEc.name,
                TestSensorsIdentifiers.Sensors.Box1Shallow.name);
    }

    @Override
    default Sensor newEntity() {
        return sample(SensorName.of(RandomValue.string()), Sensor.SensorModel.WH51, BOX_1);
    }

    @Override
    default Sensor ghostEntity() {
        return sample(SensorName.of(RandomValue.string()), Sensor.SensorModel.WH51L, BOX_1);
    }

    @Override
    default Sensor modifiedEntity(Sensor original) {
        return new Sensor(
                original.name(),
                Sensor.SensorModel.WH51L,
                BACKYARD,
                null,
                DepthInches.of(new BigDecimal("11.0")),
                LocalDate.of(2026, 5, 1),
                LocalDate.of(2026, 5, 20),
                true,
                120,
                480,
                RandomValue.string());
    }

    @Test
    default void getByZoneNames_nullArgument() {
        assertThatThrownBy(() -> repository().getByZoneNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zones");
    }

    @Test
    default void getByZoneNames_unknownZone_returnsEmpty() {
        assertThat(repository().getByZoneNames(Set.of(TestZoneIdentifiers.Zone.NotFound.id))).isEmpty();
    }

    @Test
    default void getByZoneNames_twoZones_returnsEachZonesSensor() {
        List<Sensor> result = repository().getByZoneNames(Set.of(BACKYARD, BOX_1));

        assertThat(result).extracting(Sensor::name)
                .containsExactlyInAnyOrder(
                        TestSensorsIdentifiers.Sensors.BackyardEc.name,
                        TestSensorsIdentifiers.Sensors.Box1Shallow.name);
    }

    @Test
    default void getByZoneNames_oneZone_returnsOnlyItsSensor() {
        assertThat(repository().getByZoneNames(Set.of(BACKYARD))).extracting(Sensor::name)
                .containsExactly(TestSensorsIdentifiers.Sensors.BackyardEc.name);
    }

    private static Sensor sample(SensorName name, Sensor.SensorModel model, ZoneId zone) {
        return new Sensor(
                name,
                model,
                zone,
                null,
                DepthInches.of(new BigDecimal("5.0")),
                LocalDate.of(2026, 4, 1),
                null,
                false,
                null,
                null,
                null);
    }
}
