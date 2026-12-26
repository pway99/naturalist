package com.naturalist.clades;

import com.naturalist.clades.CladeEntityCollections.InfoCollection;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CladeFactoryTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    CladeQuery query;

    @Test
    void assemble_infoWithAMalformedName_isCountedAndKeptWithoutReferences_theOthersHaveTheirs() {
        CladeInfo fabids = query.infos().getByName(TestCladesIdentifiers.Clades.Fabids.name).orElseThrow();
        CladeInfo malformed = new CladeInfo(CladeName.of("Not A Slug"), fabids.displayName(), fabids.description(),
                fabids.placement());

        List<Clade> clades = new CladeFactory(query.references()).assemble(InfoCollection.of(List.of(malformed, fabids)));

        assertThat(clades).extracting(Clade::info).containsExactly(malformed, fabids);
        assertThat(clades.getFirst().references()).isEmpty();
        assertThat(clades.getLast().references()).isNotEmpty();
        assertThat(nte.counts().violations("CladeFactory.assemble.info.name")).hasSize(1);
    }

    @Test
    void assemble_missingInfos_isEmptyAndCounted() {
        assertThat(new CladeFactory(query.references()).assemble(null)).isEmpty();

        assertThat(nte.counts().violations("CladeFactory.assemble.infos")).hasSize(1);
    }
}
