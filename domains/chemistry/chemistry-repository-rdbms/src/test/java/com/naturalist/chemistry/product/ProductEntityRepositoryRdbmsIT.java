package com.naturalist.chemistry.product;

import com.naturalist.RandomValue;
import com.naturalist.chemistry.TestChemistryIdentifiers;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Map;
import java.util.Set;

/**
 * The {@link ProductEntityRepositoryTest} behavioral contract re-run against real Postgres —
 * exercises the formulation join table, the properties map, and the reverse getByCompoundName
 * lookup. Requires the seeded standing DB; each test rolls back.
 */
class ProductEntityRepositoryRdbmsIT implements ProductEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ProductRepository repository() {
        return new ProductEntityRepositoryRdbms(rdbms.mapper(ProductMapper.class),
                new ProductTransaction(rdbms.mapper(ProductMapper.class)));
    }

    /**
     * Every sized free-text column holds a value at the entity's maximum length: the DDL width is at
     * least the width {@link Product} and {@link ProductName} publish. Runs in the extension's
     * rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        Product widest = new Product(
                ProductName.of(atLength(ProductName.MAX_LENGTH)),
                atLength(Product.MAX_DISPLAY_NAME_LENGTH),
                Set.of(TestChemistryIdentifiers.Compounds.Thymol.name),
                Map.of(atLength(Product.MAX_PROPERTY_KEY_LENGTH), RandomValue.string()));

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
