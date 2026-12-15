package com.naturalist.zone;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Behavioral contract for {@link ZoneRepository.InfoRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus {@code getAll} — a garden has a handful of zones, so it is input-bounded.
 */
interface ZoneInfoRepositoryTest extends EntityRepositoryTest<ZoneId, ZoneInfo> {

    @Override
    ZoneRepository.InfoRepository repository();

    @Override
    default TestEntitySource<ZoneId, ZoneInfo> source() {
        return db.getNamed(ZoneInfoTestEntitySource.class);
    }

    @Override
    default ZoneId notFoundName() {
        return TestZoneIdentifiers.Zone.NotFound.id;
    }

    @Override
    default List<ZoneId> knownEntityNames() {
        return List.of(
                TestZoneIdentifiers.Zone.Backyard.id,
                TestZoneIdentifiers.Zone.Box1.id);
    }

    /** Two real zones, so page at one to keep the multi-page boundary covered. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default ZoneInfo newEntity() {
        return new ZoneInfo(ZoneId.create(), ZoneName.of("Container"), ZoneType.CONTAINER);
    }

    @Override
    default ZoneInfo ghostEntity() {
        return new ZoneInfo(ZoneId.create(), ZoneName.of("Border"), ZoneType.BORDER);
    }

    @Override
    default ZoneInfo modifiedEntity(ZoneInfo original) {
        return new ZoneInfo(original.id(), ZoneName.of("Orchard"), ZoneType.ORCHARD);
    }

    @Test
    default void fixtureZonesCarryTheirTitles() {
        assertThat(repository().getAll())
                .extracting(ZoneInfo::name)
                .containsExactlyInAnyOrder(ZoneName.of("Backyard"), ZoneName.of("Box 1"));
    }

    @Test
    default void getByName_findsTheZoneByItsId() {
        assertThat(repository().getByName(TestZoneIdentifiers.Zone.Backyard.id))
                .map(ZoneInfo::name)
                .contains(ZoneName.of("Backyard"));
        assertThat(repository().getByName(TestZoneIdentifiers.Zone.NotFound.id)).isEmpty();
    }

    @Test
    default void getAll_returnsEveryZone() {
        assertThat(repository().getAll())
                .extracting(ZoneInfo::id)
                .containsExactlyInAnyOrder(
                        TestZoneIdentifiers.Zone.Backyard.id,
                        TestZoneIdentifiers.Zone.Box1.id);
    }

    @Test
    default void getAll_afterInsert_includesTheNewZone() {
        ZoneInfo added = newEntity();

        repository().insert(added);

        assertThat(repository().getAll()).contains(added).hasSize(3);
    }
}
