package com.naturalist.plants;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlantTest {

    private final Observer observer = Observer.forClass(PlantTest.class);

    @Test
    void empty_hasNoRanks_andNoViolations() {
        Plant plant = Plant.empty();
        assertThat(plant.identifiedTo()).isEmpty();
        assertThat(observer.forMethod("empty_hasNoRanks_andNoViolations").observable(plant, "plant").violations()).isEmpty();
    }

    @Test
    void childRankWithoutAncestor_reportsAncestorPresenceViolation() {
        // A genus set with no family is a broken ancestry spine.
        PlantGenus thymus = new PlantGenus(
                PlantGenusName.of("thymus"), PlantFamilyName.of("lamiaceae"),
                com.naturalist.taxonomy.TaxonomicFamily.of("Lamiaceae"),
                com.naturalist.taxonomy.TaxonomicGenus.of("Thymus"),
                new com.naturalist.fieldnotes.Description("a", "b", "c", "d"),
                java.util.Set.of(), null);
        Plant plant = Plant.empty().withGenus(PlantTaxonView.GenusView.of(thymus));
        MethodObserver methodObserver = observer.forMethod("childRankWithoutAncestor_reportsAncestorPresenceViolation");
        assertThat(methodObserver.observable(plant, "plant").violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".plant.genus:family");
    }

    @Test
    void identifiedTo_returnsMostSpecificRank() {
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("lamiales"),
                com.naturalist.taxonomy.TaxonomicOrder.of("Lamiales"),
                new com.naturalist.fieldnotes.Description("a", "b", "c", "d"),
                java.util.Set.of(), null, null);
        Plant plant = Plant.empty().withOrder(PlantTaxonView.OrderView.of(order));
        assertThat(plant.identifiedTo()).contains(PlantOrderName.of("lamiales"));
    }

    @Test
    void hasRank_answersWhichRungsThePlantCarries() {
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("lamiales"),
                com.naturalist.taxonomy.TaxonomicOrder.of("Lamiales"),
                new com.naturalist.fieldnotes.Description("a", "b", "c", "d"),
                java.util.Set.of(), null, null);
        Plant plant = Plant.empty().withOrder(PlantTaxonView.OrderView.of(order));

        assertThat(plant.hasOrder()).isTrue();
        assertThat(plant.hasFamily()).isFalse();
        assertThat(plant.hasGenus()).isFalse();
        assertThat(plant.hasSpecies()).isFalse();
    }

    @Test
    void withFeatures_carriesFeatureView() {
        com.naturalist.taxonomy.OrganismFeatureView<PlantRankName, PlantFeature> fv =
                new com.naturalist.taxonomy.OrganismFeatureView<>(PlantOrderName.of("asterales"), java.util.List.of());
        Plant plant = Plant.empty().withFeatures(fv);
        assertThat(plant.features()).isEqualTo(fv);
    }

    @Test
    void emptyPlant_hasNullFeatures_andNoViolations() {
        Plant plant = Plant.empty();
        assertThat(plant.features()).isNull();
        assertThat(observer.forMethod("emptyPlant_hasNullFeatures_andNoViolations").observable(plant, "plant").violations()).isEmpty();
    }

    @Test
    void withChildren_carriesTheList() {
        PlantOrder order = new PlantOrder(
                PlantOrderName.of("asterales"),
                com.naturalist.taxonomy.TaxonomicOrder.of("Asterales"),
                new com.naturalist.fieldnotes.Description("a", "b", "c", "d"),
                java.util.Set.of(), null, null);
        Plant plant = Plant.empty().withChildren(java.util.List.of(PlantTaxonView.OrderView.of(order)));
        assertThat(plant.children()).hasSize(1);
    }

    @Test
    void emptyPlant_hasEmptyChildren_notNull_andNoViolations() {
        Plant plant = Plant.empty();
        assertThat(plant.children()).isEmpty();
        assertThat(observer.forMethod("emptyPlant_hasEmptyChildren_notNull_andNoViolations").observable(plant, "plant").violations()).isEmpty();
    }

    @Test
    void nullChildren_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullChildren_reportsViolation");
        Plant plant = Plant.empty().withChildren(null);
        assertThat(methodObserver.observable(plant, "plant").violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".plant.children");
    }

    @Test
    void withRole_and_withImages_carry() {
        PlantEcologicalRole role = new PlantEcologicalRole(
                PlantEcologicalRoleId.create(), PlantGenusName.of("helianthus"),
                java.util.Set.of(com.naturalist.plants.PlantRole.KEYSTONE_HOST));
        Plant plant = Plant.empty().withRole(role);
        assertThat(plant.role()).isEqualTo(role);
        assertThat(plant.images()).isNotNull();
        assertThat(plant.images().isEmpty()).isTrue();
    }

    @Test
    void emptyPlant_roleNull_imagesEmpty_noViolations() {
        Plant plant = Plant.empty();
        assertThat(plant.role()).isNull();
        assertThat(observer.forMethod("emptyPlant_roleNull_imagesEmpty_noViolations").observable(plant, "plant").violations()).isEmpty();
    }

    @Test
    void withCultivars_carries_andEmptyDefaultsAreNonNull() {
        Plant plant = Plant.empty();
        assertThat(plant.cultivars().isEmpty()).isTrue();
        assertThat(plant.programs().isEmpty()).isTrue();
        assertThat(plant.constituents().isEmpty()).isTrue();
        assertThat(observer.forMethod("withCultivars_carries_andEmptyDefaultsAreNonNull").observable(plant, "plant").violations()).isEmpty();
    }

    @Test
    void nullCultivars_reportsViolation() {
        MethodObserver methodObserver = observer.forMethod("nullCultivars_reportsViolation");
        Plant plant = Plant.empty().withCultivars(null);
        assertThat(methodObserver.observable(plant, "plant").violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .contains(".plant.cultivars");
    }

    @Test
    void anInvalidChild_reportsViolation() {
        PlantOrder undescribed = new PlantOrder(PlantOrderName.of("asterales"),
                com.naturalist.taxonomy.TaxonomicOrder.of("Asterales"), null, java.util.Set.of(), null, null);
        MethodObserver methodObserver = observer.forMethod("anInvalidChild_reportsViolation");
        Plant plant = Plant.empty().withChildren(java.util.List.of(PlantTaxonView.OrderView.of(undescribed)));
        assertThat(methodObserver.observable(plant, "plant").violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .isNotEmpty()
                .allSatisfy(name -> assertThat(name).startsWith(".plant.children."));
    }
}
