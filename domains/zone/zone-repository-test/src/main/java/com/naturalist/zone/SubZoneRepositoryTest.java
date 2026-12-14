package com.naturalist.zone;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.zone.subzone.RelativePosition;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import com.naturalist.zone.subzone.ThripsHabitatRisk;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link ZoneRepository.SubZoneRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus the batched {@code getByZoneNames}.
 */
interface SubZoneRepositoryTest extends EntityRepositoryTest<SubZoneName, SubZone> {

    @Override
    ZoneRepository.SubZoneRepository repository();

    @Override
    default TestEntitySource<SubZoneName, SubZone> source() {
        return db.getNamed(SubZoneTestEntitySource.class);
    }

    @Override
    default SubZoneName notFoundName() {
        return TestZoneIdentifiers.SubZone.NotFound.name;
    }

    @Override
    default List<SubZoneName> knownEntityNames() {
        return List.of(
                TestZoneIdentifiers.SubZone.BackyardNorth.name,
                TestZoneIdentifiers.SubZone.BackyardSouth.name);
    }

    @Override
    default SubZone newEntity() {
        return sample(SubZoneName.of(RandomValue.string()), TestZoneIdentifiers.Zone.Box1.name,
                RelativePosition.WEST_END);
    }

    @Override
    default SubZone ghostEntity() {
        return sample(SubZoneName.of(RandomValue.string()), TestZoneIdentifiers.Zone.Box1.name,
                RelativePosition.EAST_END);
    }

    @Override
    default SubZone modifiedEntity(SubZone original) {
        return original
                .withSurfaceHabitatRisk(ThripsHabitatRisk.HIGH)
                .withSoilProfileName(null);
    }

    @Test
    default void getByZoneNames_nullArgument() {
        assertThatThrownBy(() -> repository().getByZoneNames(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zoneNames");
    }

    @Test
    default void getByZoneNames_unknownZone_returnsEmpty() {
        assertThat(repository().getByZoneNames(Set.of(TestZoneIdentifiers.Zone.NotFound.name))).isEmpty();
    }

    /** The back yard's crop rows, and none of Box 1's. */
    @Test
    default void getByZoneNames_backyard_returnsItsSubZonesOnly() {
        List<SubZone> result = repository().getByZoneNames(Set.of(TestZoneIdentifiers.Zone.Backyard.name));

        assertThat(result)
                .extracting(SubZone::parentZoneName)
                .containsOnly(TestZoneIdentifiers.Zone.Backyard.name);
        assertThat(result)
                .extracting(SubZone::name)
                .contains(TestZoneIdentifiers.SubZone.BackyardNorth.name,
                        TestZoneIdentifiers.SubZone.BackyardSouth.name)
                .hasSize(3);
    }

    /** A zone with no sub-zones contributes nothing, and does not hide the zone that has some. */
    @Test
    default void getByZoneNames_twoZones_returnsOnlyTheSubZonesThatExist() {
        List<SubZone> result = repository().getByZoneNames(Set.of(
                TestZoneIdentifiers.Zone.Backyard.name,
                TestZoneIdentifiers.Zone.Box1.name));

        assertThat(result).hasSize(3);
    }

    private static SubZone sample(SubZoneName name, ZoneName parent, RelativePosition position) {
        return new SubZone(
                name,
                parent,
                position,
                AreaSquareFeet.of(new BigDecimal("12.5")),
                ThripsHabitatRisk.LOW,
                null,
                List.of());
    }
}
