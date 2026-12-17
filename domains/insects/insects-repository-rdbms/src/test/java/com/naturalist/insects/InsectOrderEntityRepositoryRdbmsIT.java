package com.naturalist.insects;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link InsectOrderRepositoryTest} behavioral contract re-run against real Postgres — covers the
 * top-of-chain {@code insect_order} row, its four-column {@code Description}, the nullable
 * {@code placed_in} clade slug, and the {@code insect_order_common_name} child. Requires the seeded
 * standing DB; each test rolls back.
 */
class InsectOrderEntityRepositoryRdbmsIT implements InsectOrderRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public InsectRepository.OrderRepository repository() {
        return new InsectOrderEntityRepositoryRdbms(rdbms.mapper(InsectOrderMapper.class),
                new InsectOrderTransaction(rdbms.mapper(InsectOrderMapper.class)));
    }

    /**
     * The {@code insect_order_common_name} columns hold a {@link CommonName} at its maximum label and
     * locale lengths: the DDL widths are at least the widths it publishes. Runs in the extension's
     * rolled-back transaction.
     */
    @Test
    void insert_commonNameAtTheMaximumLength_readsBack() {
        InsectOrderInfo base = newEntity();
        InsectOrderInfo widest = new InsectOrderInfo(base.name(), base.order(), base.description(),
                Set.of(widestCommonName()), base.placedIn(), null);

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
