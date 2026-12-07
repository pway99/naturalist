package com.naturalist.arachnids;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Locale;
import java.util.Set;

/**
 * The {@link ArachnidOrderRepositoryTest} behavioral contract re-run against real Postgres — covers
 * the top-of-chain {@code arachnid_order} row, its four-column {@code Description}, the nullable
 * {@code placed_in} clade slug, and the {@code arachnid_order_common_name} child. Requires the seeded
 * standing DB; each test rolls back.
 */
class ArachnidOrderEntityRepositoryRdbmsIT implements ArachnidOrderRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test — into the mock source the contract reads
     * its expectations from and into Postgres, inside the extension's rolled-back transaction. It
     * never appears in a seed file and is never committed.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        ArachnidOrder entity = new ArachnidOrder(TestArachnidsIdentifiers.TestOnly.order, TaxonomicOrder.of("TestOnlyOrder"), new Description("test-only", "test-only", "test-only", "test-only"), Set.of(), null);
        db.getNamed(ArachnidOrderTestEntitySource.class).insert(entity);
        repository().insert(entity);
    }

    @Override
    public ArachnidRepository.OrderRepository repository() {
        return new ArachnidOrderEntityRepositoryRdbms(rdbms.mapper(ArachnidOrderMapper.class),
                new ArachnidOrderTransaction(rdbms.mapper(ArachnidOrderMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at its published maximum: {@code taxonomic_order} at
     * {@link ArachnidOrder#MAX_ORDER_LENGTH}, and the {@code arachnid_order_common_name} columns at
     * {@link CommonName}'s. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        ArachnidOrder base = newEntity();
        ArachnidOrder widest = new ArachnidOrder(base.name(),
                TaxonomicOrder.of("O" + atLength(ArachnidOrder.MAX_ORDER_LENGTH - 1)),
                base.description(), Set.of(widestCommonName()), base.placedIn());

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
