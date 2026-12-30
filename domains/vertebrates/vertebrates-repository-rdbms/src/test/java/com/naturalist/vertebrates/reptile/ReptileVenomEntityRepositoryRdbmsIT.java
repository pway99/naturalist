package com.naturalist.vertebrates.reptile;

import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.vertebrates.ReptileVenomId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The {@link ReptileVenomRepositoryTest} contract against real Postgres, on the seeded standing database; each test rolls back. */
class ReptileVenomEntityRepositoryRdbmsIT implements ReptileVenomRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ReptileRepository.VenomRepository repository() {
        return new ReptileVenomEntityRepositoryRdbms(rdbms.mapper(ReptileVenomMapper.class));
    }

    /** One fact of a kind per rank, whatever its id: the store refuses a second. */
    @Test
    void aSecondFactForTheSameRankIsRefused() {
        ReptileVenom first = source().entityStream().findFirst().orElseThrow();
        ReptileVenom second = new ReptileVenom(ReptileVenomId.create(), first.subject(), first.status(), first.advice());

        assertThatThrownBy(() -> repository().insert(second)).isInstanceOf(PrimaryKeyConstraintException.class);
    }
}
