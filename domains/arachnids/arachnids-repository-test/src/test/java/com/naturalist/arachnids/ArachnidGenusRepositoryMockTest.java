package com.naturalist.arachnids;

import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.junit.jupiter.api.BeforeEach;

import java.util.Set;

class ArachnidGenusRepositoryMockTest implements ArachnidGenusRepositoryTest {
    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test. It never appears in a seed file.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        db.getNamed(ArachnidGenusTestEntitySource.class).insert(new ArachnidGenus(TestArachnidsIdentifiers.TestOnly.genus, TestArachnidsIdentifiers.ArachnidFamilies.Lycosidae.name, TaxonomicFamily.of("Lycosidae"), TaxonomicGenus.of("TestOnlyGenus"), new Description("test-only", "test-only", "test-only", "test-only"), Set.of()));
    }

    @Override
    public ArachnidRepository.GenusRepository repository() {
        return new ArachnidGenusRepositoryMock(db);
    }
}
