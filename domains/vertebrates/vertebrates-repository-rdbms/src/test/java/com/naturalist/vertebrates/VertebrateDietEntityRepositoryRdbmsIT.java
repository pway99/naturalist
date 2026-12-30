package com.naturalist.vertebrates;

import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The {@link VertebrateDietRepositoryTest} contract against real Postgres, on the seeded standing database; each test rolls back. */
class VertebrateDietEntityRepositoryRdbmsIT implements VertebrateDietRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public VertebrateRepository.DietRepository repository() {
        return new VertebrateDietEntityRepositoryRdbms(rdbms.mapper(VertebrateDietMapper.class),
                new VertebrateDietTransaction(rdbms.mapper(VertebrateDietMapper.class)));
    }

    /** One fact of a kind per rank, whatever its id: the store refuses a second. */
    @Test
    void aSecondFactForTheSameRankIsRefused() {
        VertebrateDiet first = source().entityStream().findFirst().orElseThrow();
        VertebrateDiet second = new VertebrateDiet(VertebrateDietId.create(), first.subject(), first.foods());

        assertThatThrownBy(() -> repository().insert(second)).isInstanceOf(PrimaryKeyConstraintException.class);
    }
}
