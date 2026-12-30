package com.naturalist.vertebrates;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link VertebrateOrderRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the top-of-chain {@code vertebrate_order} row, its four-column {@code Description}, the nullable
 * {@code placed_in} clade slug, and the {@code vertebrate_order_common_name} child. Requires the seeded
 * standing DB; each test rolls back.
 */
class VertebrateOrderEntityRepositoryRdbmsIT implements VertebrateOrderRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public VertebrateRepository.OrderRepository repository() {
        return new VertebrateOrderEntityRepositoryRdbms(rdbms.mapper(VertebrateOrderMapper.class),
                new VertebrateOrderTransaction(rdbms.mapper(VertebrateOrderMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code taxonomic_order} at
     * {@link VertebrateOrder#MAX_ORDER_LENGTH}, and the {@code vertebrate_order_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        VertebrateOrder base = newEntity();
        VertebrateOrder widest = new VertebrateOrder(base.name(), base.group(),
                TaxonomicOrder.of("O" + atLength(VertebrateOrder.MAX_ORDER_LENGTH - 1)),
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
