package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.TestEntitySourceTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class EolSynonymTestEntitySourceTest
        extends TestEntitySourceTest<EolSynonymName, EolSynonym, EolSynonymTestEntitySource> {

    @RegisterExtension
    private final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void animaliaPointsToMetazoa() {
        EolSynonymTestEntitySource source = nte.getNamed(EolSynonymTestEntitySource.class);
        EolSynonym animalia = source.getByName(TestEolHierarchyIdentifiers.Synonyms.Animalia.name).orElseThrow();
        assertThat(animalia.acceptedTaxon()).isEqualTo(TestEolHierarchyIdentifiers.Taxa.Metazoa.name);
    }
}
