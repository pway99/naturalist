package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PlantTaxonViewTest {

    private final Observer observer = Observer.forClass(PlantTaxonViewTest.class);

    private static PlantFamily asteraceae() {
        return new PlantFamily(
                PlantFamilyName.of("asteraceae"),
                PlantOrderName.of("asterales"),
                com.naturalist.taxonomy.TaxonomicFamily.of("Asteraceae"),
                new com.naturalist.fieldnotes.Description("a", "b", "c", "d"),
                java.util.Set.of(), null);
    }

    @Test
    void familyView_of_exposesNameAndFk_andHasNoViolations() {
        PlantTaxonView.FamilyView view = PlantTaxonView.FamilyView.of(asteraceae());
        assertThat(view.name()).isEqualTo(PlantFamilyName.of("asteraceae"));
        assertThat(view.orderName()).isEqualTo(PlantOrderName.of("asterales"));
        assertThat(view.images().isEmpty()).isTrue();
        assertThat(observer.forMethod("familyView_of_exposesNameAndFk_andHasNoViolations").observable(view, "view").violations()).isEmpty();
    }

    @Test
    void familyView_belongsToOrder_matchesFk_andToleratesNull() {
        PlantTaxonView.FamilyView family = PlantTaxonView.FamilyView.of(asteraceae());
        PlantTaxonView.OrderView asterales = PlantTaxonView.OrderView.of(new PlantOrder(
                PlantOrderName.of("asterales"),
                com.naturalist.taxonomy.TaxonomicOrder.of("Asterales"),
                new com.naturalist.fieldnotes.Description("a", "b", "c", "d"),
                java.util.Set.of(),
                null, null));
        assertThat(family.belongsToOrder(asterales)).isTrue();
        assertThat(family.belongsToOrder(null)).isTrue();
    }

    @Test
    void dispatchesAcrossSealedPermits() {
        PlantTaxonView view = PlantTaxonView.FamilyView.of(asteraceae());
        String tag = switch (view) {
            case PlantTaxonView.OrderView v -> "order:" + NamedValues.value(v.order().name());
            case PlantTaxonView.FamilyView v -> "family:" + NamedValues.value(v.family().name());
            case PlantTaxonView.GenusView v -> "genus:" + NamedValues.value(v.genus().name());
            case PlantTaxonView.SpeciesView v -> "species:" + NamedValues.value(v.species().name());
        };
        assertThat(tag).isEqualTo("family:asteraceae");
    }
}
