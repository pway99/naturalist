package com.naturalist.authority.eol.hierarchy;

import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The {@link EolSynonymRepositoryTest} behavioral contract re-run against real Postgres, in schema
 * {@code eol_hierarchy}. Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolSynonymEntityRepositoryRdbmsIT implements EolSynonymRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolHierarchyRepository.SynonymRepository repository() {
        return new EolSynonymEntityRepositoryRdbms(rdbms.mapper(EolSynonymMapper.class));
    }

    @Test
    void getBySearchName_invalidRank_isRefused() {
        assertThatThrownBy(() -> repository().getBySearchName(EolSearchName.of("Animalia"), EolRank.of(" ")))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("rank");
    }
}
