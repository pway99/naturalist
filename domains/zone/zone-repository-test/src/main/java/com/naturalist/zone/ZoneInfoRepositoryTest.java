package com.naturalist.zone;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Behavioral contract for {@link ZoneRepository.InfoRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus {@code getAll} — a garden has a handful of zones, so it is input-bounded.
 */
interface ZoneInfoRepositoryTest extends EntityRepositoryTest<ZoneName, ZoneInfo> {

    @Override
    ZoneRepository.InfoRepository repository();

    @Override
    default TestEntitySource<ZoneName, ZoneInfo> source() {
        return db.getNamed(ZoneInfoTestEntitySource.class);
    }

    @Override
    default ZoneName notFoundName() {
        return TestZoneIdentifiers.Zone.NotFound.name;
    }

    @Override
    default List<ZoneName> knownEntityNames() {
        return List.of(
                TestZoneIdentifiers.Zone.Backyard.name,
                TestZoneIdentifiers.Zone.Box1.name);
    }

    /** Two real zones, so page at one to keep the multi-page boundary covered. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default ZoneInfo newEntity() {
        return new ZoneInfo(ZoneName.of(RandomValue.string()), ZoneType.CONTAINER);
    }

    @Override
    default ZoneInfo ghostEntity() {
        return new ZoneInfo(ZoneName.of(RandomValue.string()), ZoneType.BORDER);
    }

    @Override
    default ZoneInfo modifiedEntity(ZoneInfo original) {
        return new ZoneInfo(original.name(), ZoneType.ORCHARD);
    }

    @Test
    default void getAll_returnsEveryZone() {
        assertThat(repository().getAll())
                .extracting(ZoneInfo::name)
                .containsExactlyInAnyOrder(
                        TestZoneIdentifiers.Zone.Backyard.name,
                        TestZoneIdentifiers.Zone.Box1.name);
    }

    @Test
    default void getAll_afterInsert_includesTheNewZone() {
        ZoneInfo added = newEntity();

        repository().insert(added);

        assertThat(repository().getAll()).contains(added).hasSize(3);
    }
}
