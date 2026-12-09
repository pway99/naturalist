package com.naturalist.clades;

import com.naturalist.authority.CitationName;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The {@link CladeReferenceRepositoryTest} behavioral contract re-run against real Postgres: the
 * {@code clade_reference} row, its uuid key, and its {@code clade_id} resolved from the clade name. The tables live in
 * {@link CladesScratchSchema} until Part 2b.
 */
class CladeReferenceEntityRepositoryRdbmsIT implements CladeReferenceRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @BeforeAll
    static void buildAndSeedScratchSchema() throws Exception {
        CladesScratchSchema.buildAndSeed(db);
    }

    @AfterAll
    static void dropScratchSchema() throws Exception {
        CladesScratchSchema.drop();
    }

    @BeforeEach
    void useScratchSchema() throws Exception {
        CladesScratchSchema.use(rdbms.connection());
    }

    @Override
    public CladeRepository.ReferenceRepository repository() {
        return new CladeReferenceEntityRepositoryRdbms(rdbms.mapper(CladeReferenceMapper.class));
    }

    /** {@code citation_name} holds a value at {@link CitationName}'s 200. */
    @Test
    void insert_citationAtTheMaximumLength_readsBack() {
        CladeReference widest = CladeReference.of(
                TestCladesIdentifiers.Clades.Rosids.name, CitationName.of("r" + "a".repeat(199)));

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.id()).orElseThrow(), widest);
    }

    /** The table is unique on {@code (clade_id, citation_name)}: a clade names a citation once. */
    @Test
    void insert_secondReferenceToTheSameCitation_isRefused() {
        CladeReference again = CladeReference.of(TestCladesIdentifiers.Clades.Fabids.name, CitationName.of("apg-iv-2016"));

        assertThatThrownBy(() -> repository().insert(again))
                .isInstanceOf(PrimaryKeyConstraintException.class);
    }
}
