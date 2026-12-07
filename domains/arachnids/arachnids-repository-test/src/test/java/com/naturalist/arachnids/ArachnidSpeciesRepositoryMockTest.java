package com.naturalist.arachnids;

import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.BeforeEach;

import java.util.Set;

class ArachnidSpeciesRepositoryMockTest implements ArachnidSpeciesRepositoryTest {
    /**
     * The seed holds one record for this rank and the contract needs two known entities, so a
     * clearly test-only second one is inserted per test. It never appears in a seed file.
     */
    @BeforeEach
    void insertTestOnlySecondEntity() {
        db.getNamed(ArachnidSpeciesTestEntitySource.class).insert(new ArachnidSpecies(TestArachnidsIdentifiers.TestOnly.species, TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name, TaxonomicSpecies.of("testonly"), new Description("test-only", "test-only", "test-only", "test-only"), Set.of(), null, null));
    }

    @Override
    public ArachnidRepository.SpeciesRepository repository() {
        return new ArachnidSpeciesRepositoryMock(db);
    }
}
