package com.naturalist.arachnids;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArachnidQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ArachnidQuery query;

    @Test
    void huntingStrategyOf_speciesWithoutOwnStrategy_takesItsFamilys() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.Species.MisumessusOblongus.name))
                .isEqualTo(Optional.of(HuntingStrategy.AMBUSH));
    }

    @Test
    void huntingStrategyOf_genus_takesItsFamilys() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name))
                .isEqualTo(Optional.of(HuntingStrategy.AMBUSH));
    }

    @Test
    void huntingStrategyOf_family_isItsOwn() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.ArachnidFamilies.Araneidae.name))
                .isEqualTo(Optional.of(HuntingStrategy.WEB_BUILDER));
    }

    @Test
    void huntingStrategyOf_order_isEmpty() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name)).isEmpty();
    }

    @Test
    void huntingStrategyOf_unknownSpecies_isEmpty() {
        assertThat(query.huntingStrategyOf(TestArachnidsIdentifiers.Species.NotFound.name)).isEmpty();
    }

    @Test
    void huntingStrategyOf_rejectsNull() {
        assertThatThrownBy(() -> query.huntingStrategyOf(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("rankName");
    }

    @Test
    void families_forOrderName_returnsTheThreeSpiderFamilies() {
        assertThat(query.families().forOrderName(TestArachnidsIdentifiers.ArachnidOrders.Araneae.name).stream())
                .hasSize(3);
    }

    @Test
    void genera_forFamilyName_returnsMisumessusUnderThomisidae() {
        assertThat(query.genera().forFamilyName(TestArachnidsIdentifiers.ArachnidFamilies.Thomisidae.name).stream())
                .extracting(ArachnidGenus::name)
                .containsExactly(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name);
    }

    @Test
    void species_forGenusName_returnsTheGreenCrabSpider() {
        assertThat(query.species().forGenusName(TestArachnidsIdentifiers.ArachnidGenera.Misumessus.name).stream())
                .extracting(ArachnidSpecies::name)
                .containsExactly(TestArachnidsIdentifiers.Species.MisumessusOblongus.name);
    }

    @Test
    void images_forParentName_returnsTheSpeciesPhoto() {
        assertThat(query.images().forParentName(TestArachnidsIdentifiers.Species.MisumessusOblongus.name).stream())
                .hasSize(1);
    }

    @Test
    void observations_getByName_findsTheSeededSighting() {
        assertThat(query.observations().getByName(TestArachnidsIdentifiers.FieldObservations.PatrickCrabSpider))
                .isPresent();
    }
}
