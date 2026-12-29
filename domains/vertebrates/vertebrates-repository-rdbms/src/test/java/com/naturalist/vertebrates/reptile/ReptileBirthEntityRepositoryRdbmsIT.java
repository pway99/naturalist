package com.naturalist.vertebrates.reptile;

import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.vertebrates.ReptileBirthId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The {@link ReptileBirthRepositoryTest} contract against real Postgres, on the seeded standing database; each test rolls back. */
class ReptileBirthEntityRepositoryRdbmsIT implements ReptileBirthRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ReptileRepository.BirthRepository repository() {
        return new ReptileBirthEntityRepositoryRdbms(rdbms.mapper(ReptileBirthMapper.class));
    }

    /** One fact of a kind per rank, whatever its id: the store refuses a second. */
    @Test
    void aSecondFactForTheSameRankIsRefused() {
        ReptileBirth first = source().entityStream().findFirst().orElseThrow();
        ReptileBirth second = new ReptileBirth(ReptileBirthId.create(), first.subject(), first.mode());

        assertThatThrownBy(() -> repository().insert(second)).isInstanceOf(PrimaryKeyConstraintException.class);
    }
}
