package com.naturalist.plants;

import com.naturalist.RandomValue;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicFamily;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PlantFamilyTest {

    private static final Observer observer = Observer.forClass(PlantFamilyTest.class);

    @Test
    void fullyPopulatedFamilyIsValid() {
        MethodObserver methodObserver = observer.forMethod("fullyPopulatedFamilyIsValid");
        PlantFamily family = new PlantFamily(
                PlantFamilyName.of("lamiaceae"),
                PlantOrderName.of("lamiales"),
                TaxonomicFamily.of("Lamiaceae"),
                description(),
                Set.of(CommonName.of("mint family")), null);

        InvariantObservation result = methodObserver.namedEntity(family, "family");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void emptyCommonNamesIsValid() {
        MethodObserver methodObserver = observer.forMethod("emptyCommonNamesIsValid");
        PlantFamily family = new PlantFamily(
                PlantFamilyName.of("aristolochiaceae"),
                PlantOrderName.of("piperales"),
                TaxonomicFamily.of("Aristolochiaceae"),
                description(),
                Set.of(), null);

        InvariantObservation result = methodObserver.namedEntity(family, "family");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void allNullComponentsReportEveryViolation() {
        MethodObserver methodObserver = observer.forMethod("allNullComponentsReportEveryViolation");
        PlantFamily family = new PlantFamily(null, null, null, null, null, null);

        InvariantObservation result = methodObserver.namedEntity(family, "family");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactlyInAnyOrder(
                        ".family.name",
                        ".family.orderName",
                        ".family.family",
                        ".family.description",
                        ".family.commonNames");
    }

    /** A common name past {@link CommonName#MAX_LABEL_LENGTH} is reported by the family's own invariants. */
    @Test
    void overLongCommonNameIsReported() {
        MethodObserver methodObserver = observer.forMethod("overLongCommonNameIsReported");
        PlantFamily family = new PlantFamily(
                PlantFamilyName.of("lamiaceae"),
                PlantOrderName.of("lamiales"),
                TaxonomicFamily.of("Lamiaceae"),
                description(),
                Set.of(CommonName.of("x".repeat(CommonName.MAX_LABEL_LENGTH + 1))), null);

        InvariantObservation result = methodObserver.namedEntity(family, "family");

        assertThat(result.violationNamesRemovingPrefix(methodObserver.observationPoint()))
                .containsExactly(".family.commonNames.[0].label");
    }

    @Test
    void withDescriptionReplacesOnlyTheDescription() {
        PlantFamily family = new PlantFamily(PlantFamilyName.of("lamiaceae"), PlantOrderName.of("lamiales"),
                TaxonomicFamily.of("Lamiaceae"), description(), Set.of(CommonName.of("mint family")), null);
        Description replacement = description();

        PlantFamily updated = family.withDescription(replacement);

        assertThat(updated).isEqualTo(new PlantFamily(family.name(), family.orderName(), family.family(), replacement,
                family.commonNames(), null));
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }
}
