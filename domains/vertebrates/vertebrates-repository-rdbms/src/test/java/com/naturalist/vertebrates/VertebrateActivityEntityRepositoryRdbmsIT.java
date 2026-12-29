package com.naturalist.vertebrates;

import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The {@link VertebrateActivityRepositoryTest} contract against real Postgres, on the seeded standing database; each test rolls back. */
class VertebrateActivityEntityRepositoryRdbmsIT implements VertebrateActivityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public VertebrateRepository.ActivityRepository repository() {
        return new VertebrateActivityEntityRepositoryRdbms(rdbms.mapper(VertebrateActivityMapper.class),
                new VertebrateActivityTransaction(rdbms.mapper(VertebrateActivityMapper.class)));
    }

    /** One fact of a kind per rank, whatever its id: the store refuses a second. */
    @Test
    void aSecondFactForTheSameRankIsRefused() {
        VertebrateActivity first = source().entityStream().findFirst().orElseThrow();
        VertebrateActivity second = new VertebrateActivity(VertebrateActivityId.create(), first.subject(), first.times());

        assertThatThrownBy(() -> repository().insert(second)).isInstanceOf(PrimaryKeyConstraintException.class);
    }
}
