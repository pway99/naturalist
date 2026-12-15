package com.naturalist.soil;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.zone.TestZoneIdentifiers;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link SoilProfileInfoRepository}. Inherits the
 * {@link EntityRepositoryTest} cases (ADR-002); supplies soil identity constants and entity
 * construction. No domain-specific query methods.
 */
interface SoilProfileInfoEntityRepositoryTest extends EntityRepositoryTest<SoilProfileName, SoilProfileInfo> {

    @Override
    SoilProfileInfoRepository repository();

    @Override
    default TestEntitySource<SoilProfileName, SoilProfileInfo> source() {
        return db.getNamed(SoilProfileInfoTestEntitySource.class);
    }

    @Override
    default SoilProfileName notFoundName() {
        return TestSoilIdentifiers.SoilProfiles.NotFound.soilProfile;
    }

    @Override
    default List<SoilProfileName> knownEntityNames() {
        return List.of(
                TestSoilIdentifiers.SoilProfiles.Box1.name,
                TestSoilIdentifiers.SoilProfiles.Backyard.name);
    }

    /**
     * Two real profiles, so page at one to keep the multi-page boundary covered — the default of
     * two would fit the whole catalog on a single page and test nothing.
     */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default SoilProfileInfo newEntity() {
        return new SoilProfileInfo(
                SoilProfileName.of(RandomValue.string()),
                ZoneId.create(),
                null);
    }

    @Override
    default SoilProfileInfo ghostEntity() {
        return new SoilProfileInfo(
                SoilProfileName.of(RandomValue.string()),
                ZoneId.create(),
                null);
    }

    @Override
    default SoilProfileInfo modifiedEntity(SoilProfileInfo original) {
        return new SoilProfileInfo(
                original.name(),
                ZoneId.create(),
                SubZoneName.of(RandomValue.string()));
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
    default void getByZoneNames_oneZone_returnsOnlyItsProfile() {
        assertThat(repository().getByZoneNames(Set.of(TestZoneIdentifiers.Zone.Backyard.id)))
                .extracting(SoilProfileInfo::name)
                .containsExactly(TestSoilIdentifiers.SoilProfiles.Backyard.name);
    }

    @Test
    default void getByZoneNames_twoZones_returnsEachZonesProfile() {
        assertThat(repository().getByZoneNames(Set.of(TestZoneIdentifiers.Zone.Backyard.id, TestZoneIdentifiers.Zone.Box1.id)))
                .extracting(SoilProfileInfo::name)
                .containsExactlyInAnyOrder(
                        TestSoilIdentifiers.SoilProfiles.Backyard.name,
                        TestSoilIdentifiers.SoilProfiles.Box1.name);
    }
}
