package com.naturalist.zone;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.naturalist.NaturalistName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link ZoneRepository.InfoRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), plus {@code getAll} — a garden has a handful of zones, so it is input-bounded.
 */
interface ZoneInfoRepositoryTest extends EntityRepositoryTest<ZoneId, ZoneInfo> {

    NaturalistName PATRICK = TestEcologyIdentifiers.Naturalists.Patrick.name;
    NaturalistName DELIA = TestEcologyIdentifiers.Naturalists.Delia.name;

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
                TestZoneIdentifiers.Zone.Box1.id,
                TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    /** Three zones, so page at one to keep the multi-page boundary covered. */
    @Override
    default int pageSize() {
        return 1;
    }

    @Override
    default ZoneInfo newEntity() {
        return new ZoneInfo(ZoneId.create(), ZoneName.of("Container"), ZoneType.CONTAINER, PATRICK, ZoneSharing.PRIVATE);
    }

    @Override
    default ZoneInfo ghostEntity() {
        return new ZoneInfo(ZoneId.create(), ZoneName.of("Border"), ZoneType.BORDER, PATRICK, ZoneSharing.PRIVATE);
    }

    @Override
    default ZoneInfo modifiedEntity(ZoneInfo original) {
        return new ZoneInfo(original.id(), ZoneName.of("Orchard"), ZoneType.ORCHARD, original.owner(),
                original.sharing() == ZoneSharing.EVERYONE ? ZoneSharing.PRIVATE : ZoneSharing.EVERYONE);
    }

    @Test
    default void fixtureZonesCarryTheirNames() {
        assertThat(repository().getAll())
                .extracting(ZoneInfo::name)
                .containsExactlyInAnyOrder(ZoneName.of("Backyard"), ZoneName.of("Box 1"), ZoneName.of("Pond"));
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
                        TestZoneIdentifiers.Zone.Box1.id,
                        TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    default void getAll_afterInsert_includesTheNewZone() {
        ZoneInfo added = newEntity();

        repository().insert(added);

        assertThat(repository().getAll()).contains(added).hasSize(4);
    }

    @Test
    default void getVisibleTo_patrick_returnsBackyardAndBox1_notDeliasPond() {
        assertThat(repository().getVisibleTo(PATRICK))
                .extracting(ZoneInfo::id)
                .containsExactlyInAnyOrder(
                        TestZoneIdentifiers.Zone.Backyard.id,
                        TestZoneIdentifiers.Zone.Box1.id);
    }

    @Test
    default void getVisibleTo_delia_returnsAllThree() {
        assertThat(repository().getVisibleTo(DELIA))
                .extracting(ZoneInfo::id)
                .containsExactlyInAnyOrder(
                        TestZoneIdentifiers.Zone.Backyard.id,
                        TestZoneIdentifiers.Zone.Box1.id,
                        TestZoneIdentifiers.Zone.DeliaPond.id);
    }

    @Test
    default void findByOwnerAndName_findsTheOwnersZone() {
        assertThat(repository().findByOwnerAndName(PATRICK, ZoneName.of("Backyard")))
                .extracting(ZoneInfo::id)
                .isEqualTo(TestZoneIdentifiers.Zone.Backyard.id);
    }

    @Test
    default void findByOwnerAndName_ignoresCase() {
        assertThat(repository().findByOwnerAndName(PATRICK, ZoneName.of("box 1")))
                .extracting(ZoneInfo::id)
                .isEqualTo(TestZoneIdentifiers.Zone.Box1.id);
    }

    @Test
    default void findByOwnerAndName_anotherOwnersName_isNull() {
        assertThat(repository().findByOwnerAndName(PATRICK, ZoneName.of("Pond"))).isNull();
    }

    @Test
    default void findByOwnerAndName_rejectsNullOwner() {
        assertThatThrownBy(() -> repository().findByOwnerAndName(null, ZoneName.of("Backyard")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("owner");
    }

    @Test
    default void findByOwnerAndName_rejectsNullName() {
        assertThatThrownBy(() -> repository().findByOwnerAndName(PATRICK, null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("name");
    }

    @Test
    default void getVisibleTo_rejectsNull() {
        assertThatThrownBy(() -> repository().getVisibleTo(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("naturalist");
    }

    @Test
    default void insert_sameOwnerSameName_isRefused() {
        ZoneInfo clash = new ZoneInfo(ZoneId.create(), ZoneName.of("Backyard"), ZoneType.BORDER, PATRICK, ZoneSharing.PRIVATE);

        assertThatThrownBy(() -> repository().insert(clash))
                .isInstanceOf(UniqueConstraintException.class);
    }

    @Test
    default void insert_sameOwnerNameInAnotherCase_isRefused() {
        ZoneInfo clash = new ZoneInfo(ZoneId.create(), ZoneName.of("BACKYARD"), ZoneType.BORDER, PATRICK, ZoneSharing.PRIVATE);

        assertThatThrownBy(() -> repository().insert(clash))
                .isInstanceOf(UniqueConstraintException.class);
    }

    @Test
    default void insert_otherOwnerSameName_isAccepted() {
        ZoneInfo sameName = new ZoneInfo(ZoneId.create(), ZoneName.of("Backyard"), ZoneType.BORDER, DELIA, ZoneSharing.PRIVATE);

        repository().insert(sameName);

        assertThat(repository().getByName(sameName.id())).contains(sameName);
    }

    @Test
    default void update_toANameTheOwnerUses_isRefused() {
        ZoneInfo box = repository().getByName(TestZoneIdentifiers.Zone.Box1.id).orElseThrow();

        assertThatThrownBy(() -> repository().update(box.withName(ZoneName.of("Backyard"))))
                .isInstanceOf(UniqueConstraintException.class);
    }
}
