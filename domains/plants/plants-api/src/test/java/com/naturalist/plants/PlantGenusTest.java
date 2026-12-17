package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.taxonomy.TaxonomicGenus;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PlantGenusTest {

    private static final Observer observer = Observer.forClass(PlantGenusTest.class);

    @Test
    void fullyPopulatedGenusIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedGenusIsValid");

        InvariantObservation result = methodObserver.namedEntity(thymus(), "genus");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void familyNameIsRequired() {
        // The upward typed FK is what makes a genus record navigable — a genus
        // with no parent family is not a partial record, it is an invalid one.
        MethodObserver methodObserver = observer.forMethod("familyNameIsRequired");
        PlantGenus genus = new PlantGenus(
                PlantGenusName.of("thymus"),
                null,
                TaxonomicFamily.of("Lamiaceae"),
                TaxonomicGenus.of("Thymus"),
                description(),
                Set.of(), null);

        InvariantObservation result = methodObserver.namedEntity(genus, "genus");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".genus.familyName");
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");
        PlantGenus genus = new PlantGenus(null, null, null, null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(genus, "genus");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".genus.name",
                        ".genus.familyName",
                        ".genus.family",
                        ".genus.genus",
                        ".genus.description",
                        ".genus.commonNames");
    }

    private static PlantGenus thymus() {
        return new PlantGenus(
                PlantGenusName.of("thymus"),
                PlantFamilyName.of("lamiaceae"),
                TaxonomicFamily.of("Lamiaceae"),
                TaxonomicGenus.of("Thymus"),
                description(),
                Set.of(CommonName.of("thyme")), null);
    }

    /** A common name past {@link CommonName#MAX_LABEL_LENGTH} is reported by the genus's own invariants. */
    @Test
    void overLongCommonNameIsReported() {
        MethodObserver methodObserver = observer.forMethod("overLongCommonNameIsReported");
        PlantGenus genus = new PlantGenus(
                PlantGenusName.of("thymus"),
                PlantFamilyName.of("lamiaceae"),
                TaxonomicFamily.of("Lamiaceae"),
                TaxonomicGenus.of("Thymus"),
                description(),
                Set.of(CommonName.of("x".repeat(CommonName.MAX_LABEL_LENGTH + 1))), null);

        InvariantObservation result = methodObserver.namedEntity(genus, "genus");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".genus.commonNames.[0].label");
    }

    @Test
    void withDescriptionReplacesOnlyTheDescription() {
        PlantGenus genus = new PlantGenus(PlantGenusName.of("thymus"), PlantFamilyName.of("lamiaceae"),
                TaxonomicFamily.of("Lamiaceae"), TaxonomicGenus.of("Thymus"), description(),
                Set.of(CommonName.of("thyme")), null);
        Description replacement = description();

        PlantGenus updated = genus.withDescription(replacement);

        assertThat(updated).isEqualTo(new PlantGenus(genus.name(), genus.familyName(), genus.family(), genus.genus(),
                replacement, genus.commonNames(), null));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
