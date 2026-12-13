package com.naturalist.insects.lifestage;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.LifeStageName;
import com.naturalist.insects.TestInsectsIdentifiers;
import com.naturalist.insects.lifestage.InsectLifeStageEntityCollections.LifeStageCollection;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectLifeStageEntityQueryImplTest
        implements EntityQueryContractTest<LifeStageName, LifeStage, LifeStageCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectLifeStageQuery.LifeStageEntityQuery query;

    @Override
    public EntityQuery<LifeStageName, LifeStage, LifeStageCollection> query() {
        return query;
    }

    @Override
    public LifeStageName notFoundName() {
        return TestInsectsIdentifiers.InsectSpecies.NotFound.lifeStageName;
    }

    @Override
    public List<LifeStageName> knownEntityNames() {
        return List.of(
                TestInsectsIdentifiers.InsectFamily.Tachinidae.LifeStages.Egg,
                TestInsectsIdentifiers.InsectFamily.Braconidae.LifeStages.Larva);
    }

    @Test
    void forParentName_returnsAllLifeStagesForThatSpecies() {
        InsectSpeciesName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

        LifeStageCollection collection = query.forParentName(species);

        assertThat(collection.stream())
                .allMatch(stage -> stage.name().parentSlug().equals(NamedValues.value(species)));
        assertThat(collection.stream().map(LifeStage::name))
                .contains(
                        TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Egg,
                        TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Larva,
                        TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Pupa,
                        TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Adult);
    }

    @Test
    void forParentName_acceptsGenusName() {
        InsectGenusName genus = TestInsectsIdentifiers.InsectGenus.Chrysoperla.name;

        LifeStageCollection collection = query.forParentName(genus);

        assertThat(collection.size()).isGreaterThanOrEqualTo(4);
        assertThat(collection.stream())
                .allMatch(stage -> stage.name().parentSlug().equals(NamedValues.value(genus)));
    }

    @Test
    void forParentName_acceptsFamilyName() {
        InsectFamilyName family = TestInsectsIdentifiers.InsectFamily.Syrphidae.name;

        LifeStageCollection collection = query.forParentName(family);

        assertThat(collection.size()).isGreaterThanOrEqualTo(4);
        assertThat(collection.stream())
                .allMatch(stage -> stage.name().parentSlug().equals(NamedValues.value(family)));
    }

    @Test
    void forParentName_unknownSpecies_returnsEmpty() {
        LifeStageCollection collection =
                query.forParentName(TestInsectsIdentifiers.InsectSpecies.NotFound.name);

        assertThat(collection.isEmpty()).isTrue();
    }

    @Test
    void forParentName_rejectsNull() {
        assertThatThrownBy(() -> query.forParentName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("parentName");
    }

    @Test
    void forParentNames_returnsStagesOfEveryNamedParent() {
        InsectSpeciesName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;
        InsectFamilyName family = TestInsectsIdentifiers.InsectFamily.Tachinidae.name;

        LifeStageCollection collection = query.forParentNames(Set.<InsectRankName>of(species, family));

        assertThat(collection.stream().map(LifeStage::name)).contains(
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.LifeStages.Egg,
                TestInsectsIdentifiers.InsectFamily.Tachinidae.LifeStages.Egg);
    }

    @Test
    void forPlantsAndForCompounds_emptySetGivesEmptyCollection() {
        assertThat(query.forParentNames(Set.of()).isEmpty()).isTrue();
        assertThat(query.forPlants(Set.of()).isEmpty()).isTrue();
        assertThat(query.forCompounds(Set.of()).isEmpty()).isTrue();
    }

    @Test
    void forSets_rejectNull() {
        assertThatThrownBy(() -> query.forParentNames(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("parentNames");
        assertThatThrownBy(() -> query.forPlants(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("plants");
        assertThatThrownBy(() -> query.forCompounds(null))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("compounds");
    }
}
