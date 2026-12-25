package com.naturalist.catalog;

import com.naturalist.chemistry.TestChemistryIdentifiers.Compounds;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Observer;
import com.naturalist.plants.TestPlantsIdentifiers;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UnresolvedReferenceTest {

    private record Plants() implements DomainId {
        @Override
        public String value() {
            return "plants";
        }
    }

    private static final Observer observer = Observer.forClass(UnresolvedReferenceTest.class);

    private static final EntityRef SOURCE = new EntityRef(
            new Plants(), TestPlantsIdentifiers.Plants.CaliforniaPipevine.name);
    private static final String UNKNOWN_SLUG = NamedValues.value(Compounds.NotFound.name);

    @Test
    void wellFormedObservationPassesInvariants() {
        UnresolvedReference reference = new UnresolvedReference(
                SOURCE,
                CompoundName.class,
                UNKNOWN_SLUG,
                "slug not present in domain catalogue"
        );

        InvariantObservation result = observer.forMethod("wellFormedObservationPassesInvariants")
                .observable(reference, "reference");

        assertThat(result.violations()).isEmpty();
    }

    @Test
    void nullSourceViolatesInvariants() {
        UnresolvedReference reference = new UnresolvedReference(
                null,
                CompoundName.class,
                UNKNOWN_SLUG,
                "slug not present in domain catalogue"
        );

        InvariantObservation result = observer.forMethod("nullSourceViolatesInvariants")
                .observable(reference, "reference");

        assertThat(result.violationNames())
                .anyMatch(n -> n.contains(".source"));
    }

    @Test
    void nullTargetTypeViolatesInvariants() {
        UnresolvedReference reference = new UnresolvedReference(
                SOURCE,
                null,
                UNKNOWN_SLUG,
                "slug not present in domain catalogue"
        );

        InvariantObservation result = observer.forMethod("nullTargetTypeViolatesInvariants")
                .observable(reference, "reference");

        assertThat(result.violationNames())
                .anyMatch(n -> n.endsWith(".targetType"));
    }

    @Test
    void blankTargetSlugViolatesInvariants() {
        UnresolvedReference reference = new UnresolvedReference(
                SOURCE,
                CompoundName.class,
                "   ",
                "slug not present in domain catalogue"
        );

        InvariantObservation result = observer.forMethod("blankTargetSlugViolatesInvariants")
                .observable(reference, "reference");

        assertThat(result.violationNames())
                .anyMatch(n -> n.endsWith(".targetSlug"));
    }

    @Test
    void blankReasonViolatesInvariants() {
        UnresolvedReference reference = new UnresolvedReference(
                SOURCE,
                CompoundName.class,
                UNKNOWN_SLUG,
                ""
        );

        InvariantObservation result = observer.forMethod("blankReasonViolatesInvariants")
                .observable(reference, "reference");

        assertThat(result.violationNames())
                .anyMatch(n -> n.endsWith(".reason"));
    }

    @Test
    void componentsAreReadable() {
        UnresolvedReference reference = new UnresolvedReference(
                SOURCE,
                CompoundName.class,
                UNKNOWN_SLUG,
                "slug not present in domain catalogue"
        );

        assertThat(reference.source()).isEqualTo(SOURCE);
        assertThat(reference.targetType()).isEqualTo(CompoundName.class);
        assertThat(reference.targetSlug()).isEqualTo(UNKNOWN_SLUG);
        assertThat(reference.reason()).isEqualTo("slug not present in domain catalogue");
    }
}
