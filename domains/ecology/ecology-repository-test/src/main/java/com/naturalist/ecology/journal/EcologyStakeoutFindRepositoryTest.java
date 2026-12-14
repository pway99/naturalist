package com.naturalist.ecology.journal;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Behavioral contract for {@link JournalRepository.StakeoutFindRepository}: the inherited {@link EntityRepositoryTest}
 * cases (ADR-002), the foreign key to the stakeout, the batched {@code getByStakeouts} and {@code deleteByStakeout}.
 */
interface EcologyStakeoutFindRepositoryTest extends EntityRepositoryTest<StakeoutFindId, StakeoutFind> {

    @Override
    JournalRepository.StakeoutFindRepository repository();

    @Override
    default TestEntitySource<StakeoutFindId, StakeoutFind> source() {
        return db.getNamed(EcologyStakeoutFindTestEntitySource.class);
    }

    @Override
    default StakeoutFindId notFoundName() {
        return TestEcologyIdentifiers.NotFound.find;
    }

    @Override
    default List<StakeoutFindId> knownEntityNames() {
        return List.of(
                TestEcologyIdentifiers.Stakeouts.BorageBees.Finds.HoneyBees.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEggs.Finds.Swallowtail.id);
    }

    @Override
    default StakeoutFind newEntity() {
        return new StakeoutFind(
                StakeoutFindId.create(),
                TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id,
                EcologyFixtureRefs.HONEY_BEE,
                InteractionKind.VISITS,
                1);
    }

    @Override
    default StakeoutFind ghostEntity() {
        return new StakeoutFind(
                StakeoutFindId.create(),
                TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id,
                EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL,
                InteractionKind.VISITS,
                3);
    }

    @Override
    default StakeoutFind modifiedEntity(StakeoutFind original) {
        return new StakeoutFind(
                original.id(),
                TestEcologyIdentifiers.Stakeouts.SchoolBorage.id,
                EcologyFixtureRefs.HONEY_BEE,
                InteractionKind.NECTAR_FROM,
                9);
    }

    // =========================================================================
    // foreign key
    // =========================================================================

    @Test
    default void insert_findOfAnUnknownStakeout_throwsForeignKeyConstraintException() {
        StakeoutFind orphan = new StakeoutFind(
                StakeoutFindId.create(),
                TestEcologyIdentifiers.NotFound.stakeout,
                EcologyFixtureRefs.HONEY_BEE,
                InteractionKind.VISITS,
                1);

        assertThatThrownBy(() -> repository().insert(orphan))
                .isInstanceOf(ForeignKeyConstraintException.class);
    }

    // =========================================================================
    // getByStakeouts
    // =========================================================================

    @Test
    default void getByStakeouts_nullStakeouts() {
        assertThatThrownBy(() -> repository().getByStakeouts(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("stakeouts");
    }

    @Test
    default void getByStakeouts_noStakeouts_returnsEmpty() {
        assertThat(repository().getByStakeouts(Set.of())).isEmpty();
    }

    /** An empty stakeout found nothing, and an unknown one has nothing to find. */
    @Test
    default void getByStakeouts_stakeoutWithNoFinds_returnsEmpty() {
        assertThat(repository().getByStakeouts(Set.of(TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id))).isEmpty();
        assertThat(repository().getByStakeouts(Set.of(TestEcologyIdentifiers.NotFound.stakeout))).isEmpty();
    }

    @Test
    default void getByStakeouts_returnsTheFindsOfThatStakeout() {
        List<StakeoutFind> result = repository().getByStakeouts(
                Set.of(TestEcologyIdentifiers.Stakeouts.BorageBees.id));

        assertThat(result).extracting(StakeoutFind::id)
                .containsExactly(TestEcologyIdentifiers.Stakeouts.BorageBees.Finds.HoneyBees.id);
        assertThat(result.get(0).subject()).isEqualTo(EcologyFixtureRefs.HONEY_BEE);
        assertThat(result.get(0).kind()).isEqualTo(InteractionKind.NECTAR_FROM);
        assertThat(result.get(0).count()).isEqualTo(4);
    }

    /** Several stakeouts and an unknown one, one read: each known stakeout contributes its own finds. */
    @Test
    default void getByStakeouts_severalStakeouts_returnsTheFindsOfEach() {
        Set<StakeoutId> stakeouts = Set.of(
                TestEcologyIdentifiers.Stakeouts.BorageBees.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEggs.id,
                TestEcologyIdentifiers.NotFound.stakeout);

        assertThat(repository().getByStakeouts(stakeouts)).extracting(StakeoutFind::id).containsExactlyInAnyOrder(
                TestEcologyIdentifiers.Stakeouts.BorageBees.Finds.HoneyBees.id,
                TestEcologyIdentifiers.Stakeouts.PipevineEggs.Finds.Swallowtail.id);
    }

    /** Finds read back in the order they were stored. */
    @Test
    default void getByStakeouts_readsFindsInTheOrderTheyWereStored() {
        StakeoutId stakeout = TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id;
        StakeoutFind first = StakeoutFind.of(stakeout, EcologyFixtureRefs.HONEY_BEE, InteractionKind.VISITS, 1);
        StakeoutFind second = StakeoutFind.of(stakeout, EcologyFixtureRefs.PIPEVINE_SWALLOWTAIL, InteractionKind.VISITS, 2);
        repository().insert(first);
        repository().insert(second);

        assertThat(repository().getByStakeouts(Set.of(stakeout))).containsExactly(first, second);
    }

    // =========================================================================
    // deleteByStakeout
    // =========================================================================

    @Test
    default void deleteByStakeout_nullStakeout() {
        assertThatThrownBy(() -> repository().deleteByStakeout(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("stakeout");
    }

    @Test
    default void deleteByStakeout_stakeoutWithNoFinds_isANoOp() {
        long before = source().entityStream().count();

        assertThatCode(() -> repository().deleteByStakeout(TestEcologyIdentifiers.Stakeouts.PipevineEmpty.id))
                .doesNotThrowAnyException();

        assertThat(source().entityStream().count()).isEqualTo(before);
    }

    @Test
    default void deleteByStakeout_removesEveryFindOfThatStakeoutOnly() {
        repository().deleteByStakeout(TestEcologyIdentifiers.Stakeouts.BorageBees.id);

        assertThat(repository().getByStakeouts(Set.of(TestEcologyIdentifiers.Stakeouts.BorageBees.id))).isEmpty();
        assertThat(repository().getByStakeouts(Set.of(TestEcologyIdentifiers.Stakeouts.PipevineEggs.id))).hasSize(1);
    }
}
