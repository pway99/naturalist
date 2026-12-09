package com.naturalist.authority.eol.traits;

import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The {@link EolTermRepositoryTest} behavioral contract re-run against real Postgres, in schema {@code eol_traits},
 * plus what only the table shape can get wrong: a term's several parents. Requires the standing DB seeded with
 * {@code --only eol}; each test rolls back.
 */
class EolTermEntityRepositoryRdbmsIT implements EolTermRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolTraitRepository.TermRepository repository() {
        return new EolTermEntityRepositoryRdbms(rdbms.mapper(EolTermMapper.class));
    }

    @Test
    void severalParents_roundTripAsASet() {
        EolTermUri uri = EolTermUri.of("http://example.org/terms/test-term-two-parents");
        EolTerm term = new EolTerm(EolTermName.forUri(uri), uri, "two parents", null,
                Set.of(TestEolTraitIdentifiers.Terms.Habitat.uri, TestEolTraitIdentifiers.Terms.FirstAppearance.uri));

        repository().insert(term);

        assertThat(repository().getByName(term.name())).hasValueSatisfying(read -> assertEntityEquals(read, term));
    }

    @Test
    void insert_unknownParent_isAForeignKeyViolation() {
        EolTermUri uri = EolTermUri.of("http://example.org/terms/test-term-orphan");
        EolTerm term = new EolTerm(EolTermName.forUri(uri), uri, "orphan", null,
                Set.of(TestEolTraitIdentifiers.Terms.NotFound.uri));

        assertThatThrownBy(() -> repository().insert(term)).isInstanceOf(ForeignKeyConstraintException.class);
    }
}
