package com.naturalist.vertebrates.bird;

import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.vertebrates.BirdNestingId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The {@link BirdNestingRepositoryTest} contract against real Postgres, on the seeded standing database; each test rolls back. */
class BirdNestingEntityRepositoryRdbmsIT implements BirdNestingRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public BirdNestingRepository repository() {
        return new BirdNestingEntityRepositoryRdbms(rdbms.mapper(BirdNestingMapper.class));
    }

    /** One fact of a kind per rank, whatever its id: the store refuses a second. */
    @Test
    void aSecondFactForTheSameRankIsRefused() {
        BirdNesting first = source().entityStream().findFirst().orElseThrow();
        BirdNesting second = new BirdNesting(BirdNestingId.create(), first.subject(), first.nest(), first.chicks());

        assertThatThrownBy(() -> repository().insert(second)).isInstanceOf(PrimaryKeyConstraintException.class);
    }
}
