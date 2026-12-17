package com.naturalist.insects;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.taxonomy.TaxonomicOrder;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectTaxonTest {
    private static final Observer observer = Observer.forClass(InsectTaxonTest.class);

    @Test
    void speciesIsValid() {
        MethodObserver methodObserver = observer.forMethod("speciesIsValid");
        InsectSpecies taxon = InsectSpecies.of(validSpecies());

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violations()).isEmpty();
        assertThat(taxon.name()).isEqualTo(taxon.info().name());
    }

    @Test
    void speciesIsNotValid() {
        MethodObserver methodObserver = observer.forMethod("speciesIsNotValid");
        InsectSpecies taxon = new InsectSpecies(null, null);

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".agg.info", ".agg.images");
    }

    @Test
    void genusIsValid() {
        MethodObserver methodObserver = observer.forMethod("genusIsValid");
        InsectGenus taxon = InsectGenus.of(validGenus());

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violations()).isEmpty();
        assertThat(taxon.name()).isEqualTo(taxon.info().name());
    }

    @Test
    void genusIsNotValid() {
        MethodObserver methodObserver = observer.forMethod("genusIsNotValid");
        InsectGenus taxon = new InsectGenus(null, null);

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".agg.info", ".agg.images");
    }

    @Test
    void familyIsValid() {
        MethodObserver methodObserver = observer.forMethod("familyIsValid");
        InsectFamily taxon = InsectFamily.of(validFamily());

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violations()).isEmpty();
        assertThat(taxon.name()).isEqualTo(taxon.info().name());
    }

    @Test
    void familyIsNotValid() {
        MethodObserver methodObserver = observer.forMethod("familyIsNotValid");
        InsectFamily taxon = new InsectFamily(null, null);

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".agg.info", ".agg.images");
    }

    @Test
    void orderIsValid() {
        MethodObserver methodObserver = observer.forMethod("orderIsValid");
        InsectOrder taxon = InsectOrder.of(validOrder());

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void orderIsNotValid() {
        MethodObserver methodObserver = observer.forMethod("orderIsNotValid");
        InsectOrder taxon = new InsectOrder(null, null);

        InvariantObservation result = methodObserver.observable(taxon, "agg");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(".agg.info", ".agg.images");
    }

    @Test
    void switchOverEveryPermitCompilesWithoutDefault() {
        InsectTaxon taxon = InsectOrder.of(validOrder());
        String rank = switch (taxon) {
            case InsectSpecies s -> "species";
            case InsectGenus g -> "genus";
            case InsectFamily f -> "family";
            case InsectOrder o -> "order";
        };
        assertThat(rank).isEqualTo("order");
    }

    private static InsectSpeciesInfo validSpecies() {
        return new InsectSpeciesInfo(
                InsectSpeciesName.of("hippodamia-convergens"),
                InsectGenusName.of("hippodamia"),
                TaxonomicSpecies.of("convergens"),
                description(),
                Set.of(),
                null,
                null,
                null, null, null, null, null, null, null, null
        );
    }

    private static InsectGenusInfo validGenus() {
        return new InsectGenusInfo(
                InsectGenusName.of("battus"),
                InsectFamilyName.of("papilionidae"),
                TaxonomicGenus.of("Battus"),
                description(),
                Set.of(),
                null, null);
    }

    private static InsectFamilyInfo validFamily() {
        return new InsectFamilyInfo(
                InsectFamilyName.of("syrphidae"),
                InsectOrderName.of("diptera"),
                TaxonomicFamily.of("Syrphidae"),
                description(),
                Set.of(),
                null, null);
    }

    private static InsectOrderInfo validOrder() {
        return new InsectOrderInfo(
                InsectOrderName.of("diptera"),
                TaxonomicOrder.of("Diptera"),
                description(),
                Set.of(),
                null, null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(),
                RandomValue.string(),
                RandomValue.string(),
                RandomValue.string());
    }
}
