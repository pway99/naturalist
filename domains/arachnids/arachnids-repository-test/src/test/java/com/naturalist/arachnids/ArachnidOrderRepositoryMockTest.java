package com.naturalist.arachnids;

import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicOrder;
import org.junit.jupiter.api.BeforeEach;

import java.util.Set;

class ArachnidOrderRepositoryMockTest implements ArachnidOrderRepositoryTest {
    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test. It never appears in a seed file.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        db.getNamed(ArachnidOrderTestEntitySource.class).insert(new ArachnidOrder(TestArachnidsIdentifiers.TestOnly.order, TaxonomicOrder.of("TestOnlyOrder"), new Description("test-only", "test-only", "test-only", "test-only"), Set.of(), null));
    }

    @Override
    public ArachnidRepository.OrderRepository repository() {
        return new ArachnidOrderRepositoryMock(db);
    }
}
