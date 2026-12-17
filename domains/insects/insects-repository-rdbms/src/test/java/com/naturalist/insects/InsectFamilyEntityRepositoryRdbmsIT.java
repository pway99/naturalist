package com.naturalist.insects;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link InsectFamilyRepositoryTest} behavioral contract re-run against real Postgres — covers the
 * {@code insect_family} row, its upward {@code order_id} FK (nested-selected from the order name on
 * write, JOIN-projected on read), the nullable {@code placed_in} clade slug, the {@code getByOrderName}
 * / {@code getByOrderNames} queries, and the {@code insect_family_common_name} child. Requires the
 * seeded standing DB; each test rolls back.
 */
class InsectFamilyEntityRepositoryRdbmsIT implements InsectFamilyRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public InsectRepository.FamilyRepository repository() {
        return new InsectFamilyEntityRepositoryRdbms(rdbms.mapper(InsectFamilyMapper.class),
                new InsectFamilyTransaction(rdbms.mapper(InsectFamilyMapper.class)));
    }

    /**
     * The {@code insect_family_common_name} columns hold a {@link CommonName} at its maximum label and
     * locale lengths: the DDL widths are at least the widths it publishes. Runs in the extension's
     * rolled-back transaction.
     */
    @Test
    void insert_commonNameAtTheMaximumLength_readsBack() {
        InsectFamilyInfo base = newEntity();
        InsectFamilyInfo widest = new InsectFamilyInfo(base.name(), base.orderName(), base.family(),
                base.description(), Set.of(widestCommonName()), base.placedIn(), null);

        repository().insert(widest);

        assertEntityEquals(repository().getByName(widest.name()).orElseThrow(), widest);
    }

    /**
     * A common name whose label and BCP-47 tag are both at {@link CommonName}'s maximum lengths; the
     * tag is English plus private-use subtags, so it round-trips through {@link Locale}.
     */
    private static CommonName widestCommonName() {
        return CommonName.of(
                atLength(CommonName.MAX_LABEL_LENGTH),
                Locale.forLanguageTag("en-x-aaaaaaaa-aaaaaaaa-aaaaaaaa-aaa"));
    }

    /** A unique value of exactly {@code length} characters. */
    private static String atLength(Integer length) {
        String unique = RandomValue.string();
        return unique.length() >= length
                ? unique.substring(0, length)
                : unique + "a".repeat(length - unique.length());
    }
}
