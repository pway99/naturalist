package com.naturalist.library;

import com.naturalist.RandomValue;
import com.naturalist.authority.AuthorityReference;
import com.naturalist.authority.AuthoritySource;
import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.authority.OnlineSource;
import com.naturalist.ddd.WebAddress;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

/**
 * The {@link CitationEntityRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the sealed {@code kind} discriminator round-trip, the flattened {@code AuthorityReference}, and the
 * nullable {@code Instant} {@code lastModified} column. Requires the seeded standing DB; each test
 * rolls back.
 */
class CitationEntityRepositoryRdbmsIT implements CitationEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public CitationRepository repository() {
        return new CitationEntityRepositoryRdbms(rdbms.mapper(CitationMapper.class));
    }

    /**
     * The {@code citation.authority_source_*} columns hold an {@link AuthoritySource} at its maximum id
     * and display-name lengths: the DDL widths are at least the widths it publishes. Runs in the
     * extension's rolled-back transaction.
     */
    @Test
    void insert_authoritySourceAtTheMaximumLength_readsBack() {
        Citation widest = new OnlineSource(
                CitationName.of(RandomValue.string()),
                new AuthorityReference(
                        new AuthoritySource(
                                atLength(AuthoritySource.MAX_ID_LENGTH),
                                atLength(AuthoritySource.MAX_DISPLAY_NAME_LENGTH)),
                        WebAddress.of("https://example.com/" + RandomValue.string())),
                RandomValue.string(),
                null,
                null,
                null);

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.key()).orElseThrow(), widest);
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
