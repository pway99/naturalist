package com.naturalist.arachnids;

import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The one rule for the strategy a taxon hunts by: its own where it states one, else its family's. */
class HuntingStrategyTest {

    @Test
    void nearest_ownStrategyWinsOverTheFamilys() {
        assertThat(HuntingStrategy.nearest(HuntingStrategy.WEB_BUILDER, family(HuntingStrategy.AMBUSH)))
                .contains(HuntingStrategy.WEB_BUILDER);
    }

    @Test
    void nearest_withoutAnOwnStrategy_isTheFamilys() {
        assertThat(HuntingStrategy.nearest(null, family(HuntingStrategy.AMBUSH)))
                .contains(HuntingStrategy.AMBUSH);
    }

    @Test
    void nearest_ownStrategyStandsWithoutAFamily() {
        assertThat(HuntingStrategy.nearest(HuntingStrategy.BURROW_AMBUSH, null))
                .contains(HuntingStrategy.BURROW_AMBUSH);
    }

    @Test
    void nearest_neitherIsEmpty() {
        assertThat(HuntingStrategy.nearest(null, null)).isEmpty();
    }

    private static ArachnidFamily family(HuntingStrategy huntingStrategy) {
        return new ArachnidFamily(
                ArachnidFamilyName.of("thomisidae"),
                ArachnidOrderName.of("araneae"),
                TaxonomicFamily.of("Thomisidae"),
                new Description("Crab spiders.", "Crab spiders.", "Crab spiders.", "Crab spiders."),
                Set.of(CommonName.of("crab spiders")),
                huntingStrategy,
                null);
    }
}
