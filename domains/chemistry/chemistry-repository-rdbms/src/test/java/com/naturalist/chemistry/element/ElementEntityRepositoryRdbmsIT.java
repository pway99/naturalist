package com.naturalist.chemistry.element;

import com.naturalist.RandomValue;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;

/**
 * The {@link ElementEntityRepositoryTest} behavioral contract re-run against real Postgres.
 * Requires the standing DB to be seeded (apps/test-db-seeder); each test rolls back. The
 * inherited {@code source()} is the in-memory JSON oracle.
 */
class ElementEntityRepositoryRdbmsIT implements ElementEntityRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ElementRepository repository() {
        return new ElementEntityRepositoryRdbms(rdbms.mapper(ElementMapper.class));
    }

    /**
     * Every sized free-text column holds a value at the entity's maximum length: the DDL width is at
     * least the width {@link Element} publishes. Runs in the extension's rolled-back transaction.
     */
    @Test
    void insert_valuesAtTheMaximumLength_readsBack() {
        Element widest = new Element(
                ElementName.of(RandomValue.string()),
                atLength(Element.MAX_SYMBOL_LENGTH),
                AtomicWeight.of(BigDecimal.ONE),
                atLength(Element.MAX_IONIC_FORM_LENGTH),
                1);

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
