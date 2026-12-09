package com.naturalist.clades;

import com.naturalist.RandomValue;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

/**
 * The {@link CladeInfoRepositoryTest} behavioral contract re-run against real Postgres: the {@code clade} row with its
 * flattened placement and four-column {@code Description}, and the {@code clade_lower_boundary} children. The tables
 * live in {@link CladesScratchSchema} until Part 2b.
 */
class CladeInfoEntityRepositoryRdbmsIT implements CladeInfoRepositoryTest {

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
    public CladeRepository.InfoRepository repository() {
        return new CladeInfoEntityRepositoryRdbms(rdbms.mapper(CladeInfoMapper.class),
                new CladeInfoTransaction(rdbms.mapper(CladeInfoMapper.class)));
    }

    /** The most digits {@link EolPageId} accepts: it must fit a {@code long}. */
    private static final Integer WIDEST_PAGE_ID_DIGITS = 18;

    /**
     * Every sized free-text column holds a value at its published maximum: {@code display_name} at
     * {@link CladeInfo#MAX_DISPLAY_NAME_LENGTH}, and the {@code eol_node} columns hold the widest page id
     * {@link EolPageId} accepts (18 digits, within {@link CladeInfo#MAX_EOL_NODE_LENGTH}). Runs in the extension's
     * rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        CladeInfo base = newEntity();
        CladeInfo widest = CladeInfo.of(base.name(),
                atLength(CladeInfo.MAX_DISPLAY_NAME_LENGTH),
                base.description(),
                CladeInfo.BetweenRungs.of(
                        EolPageId.of("1" + "0".repeat(WIDEST_PAGE_ID_DIGITS - 1)),
                        Set.of(EolPageId.of("2" + "0".repeat(WIDEST_PAGE_ID_DIGITS - 1)))));

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.name()).orElseThrow(), widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
