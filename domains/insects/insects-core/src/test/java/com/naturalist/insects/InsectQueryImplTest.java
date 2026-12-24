package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.lifestage.InsectLifeStageQuery;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class InsectQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectQuery insectQuery;
    @Wired
    InsectQuery.SpeciesQuery speciesQuery;
    @Wired
    InsectQuery.ImageQuery imageQuery;
    @Wired
    InsectQuery.FamilyQuery familyQuery;
    @Wired
    InsectQuery.GenusQuery genusQuery;
    @Wired
    InsectQuery.FunctionalRoleQuery functionalRoleQuery;
    @Wired
    InsectQuery.OrderQuery orderQuery;
    @Wired
    InsectQuery.ObservationQuery observationQuery;
    @Wired
    InsectCitationQueryImpl citationQuery;
    @Wired
    InsectFeatureQueryImpl featureQuery;
    @Wired
    InsectLifeStageQuery insectLifeStageQuery;
    @Wired
    InsectLifeStages lifeStages;
    @Wired
    InsectQuery.EolPageQuery eolPageQuery;

    @Test
    void accessors_returnNonNullDelegates() {
        assertThat(insectQuery.species()).isSameAs(speciesQuery);
        assertThat(insectQuery.images()).isSameAs(imageQuery);
        assertThat(insectQuery.observations()).isSameAs(observationQuery);
        assertThat(insectQuery.families()).isSameAs(familyQuery);
        assertThat(insectQuery.genera()).isSameAs(genusQuery);
        assertThat(insectQuery.functionalRoles()).isSameAs(functionalRoleQuery);
        assertThat(insectQuery.orders()).isSameAs(orderQuery);
        assertThat(insectQuery.citations()).isNotNull();
        assertThat(insectQuery.features()).isNotNull();
        assertThat(insectQuery.eolPages()).isSameAs(eolPageQuery);
    }

    @Test
    void accessors_idempotent() {
        assertThat(insectQuery.species()).isSameAs(insectQuery.species());
        assertThat(insectQuery.images()).isSameAs(insectQuery.images());
        assertThat(insectQuery.observations()).isSameAs(insectQuery.observations());
        assertThat(insectQuery.families()).isSameAs(insectQuery.families());
        assertThat(insectQuery.genera()).isSameAs(insectQuery.genera());
        assertThat(insectQuery.functionalRoles()).isSameAs(insectQuery.functionalRoles());
        assertThat(insectQuery.orders()).isSameAs(insectQuery.orders());
        assertThat(insectQuery.citations()).isSameAs(insectQuery.citations());
        assertThat(insectQuery.features()).isSameAs(insectQuery.features());
    }

    @Test
    void getByName_delegatesToFactory() {
        Optional<Insect> result = insectQuery.getByName(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);
        assertThat(result).isPresent();
        Insect insect = result.get();
        assertThat(insect.speciesName()).hasValue(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);
        assertThat(insect.genusName()).isPresent();
        assertThat(insect.familyName()).isPresent();
        assertThat(insect.orderName()).isPresent();
    }
}
