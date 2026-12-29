package com.naturalist.insects;

import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.RandomValue;
import com.naturalist.clades.CladeName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicSpecies;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import java.util.Arrays;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectSpeciesInfoTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void withPlacedInReturnsNewInstanceWithUpdatedCladeName() {
        InsectSpeciesInfo species = speciesWithPlacedIn(null);

        InsectSpeciesInfo updated = species.withPlacedIn(CladeName.of("papilionidae"));

        assertThat(updated.placedIn()).isEqualTo(CladeName.of("papilionidae"));
        assertThat(species.placedIn()).isNull();
    }

    private static InsectSpeciesInfo speciesWithPlacedIn(CladeName placedIn) {
        return new InsectSpeciesInfo(
                InsectSpeciesName.of("battus-philenor"),
                InsectGenusName.of("battus"),
                TaxonomicSpecies.of("philenor"),
                description(),
                Set.of(),
                null,
                placedIn,
                null, null, null, null, null, null, null, null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    void displayName_prefersAlphabeticallyFirstCommonName() {
        InsectSpeciesInfo rank = speciesWith(Set.of(CommonName.of("Zebra Swallowtail"), CommonName.of("Pipevine Swallowtail")));

        assertThat(rank.displayName()).isEqualTo("Pipevine Swallowtail");
    }

    @Test
    void displayName_fallsBackToScientificName() {
        InsectSpeciesInfo rank = speciesWith(Set.of());

        assertThat(rank.displayName()).isEqualTo("battus-philenor");
    }

    private static Description displayNameDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    void displayName_breaksCaseOnlyTiesByNaturalOrder() {
        InsectSpeciesInfo species = speciesWith(Set.of(CommonName.of("monarch"), CommonName.of("Monarch")));

        assertThat(species.displayName()).isEqualTo("Monarch");
    }

    @Test
    void displayName_withGenusAndNoCommonName_fallsBackToTheBinomial() {
        InsectGenusInfo genus = new InsectGenusInfo(InsectGenusName.of("battus"), InsectFamilyName.of("papilionidae"),
                TaxonomicGenus.of("Battus"), displayNameDescription(), Set.of(), null, null);

        assertThat(speciesWith(Set.of()).displayName(genus)).isEqualTo("Battus philenor");
        assertThat(speciesWith(Set.of(CommonName.of("Pipevine Swallowtail"))).displayName(genus))
                .isEqualTo("Pipevine Swallowtail");
    }

    @Test
    void binomial_withoutGenus_isTheSlug() {
        InsectSpeciesInfo species = speciesWith(Set.of());

        assertThat(species.binomial(null)).isEqualTo("battus-philenor");
    }

    @Test
    void labels_withAGenusThatHasNoValidName_areTheSlug_andCounted() {
        InsectSpeciesInfo species = speciesWith(Set.of());

        for (TaxonomicGenus unusable : Arrays.asList(null, TaxonomicGenus.of(""))) {
            InsectGenusInfo genus = new InsectGenusInfo(InsectGenusName.of("battus"),
                    InsectFamilyName.of("papilionidae"), unusable, displayNameDescription(), Set.of(), null, null);

            assertThat(species.binomial(genus)).isEqualTo("battus-philenor");
            assertThat(species.displayName(genus)).isEqualTo("battus-philenor");
        }
        assertThat(counts.violationsUnder("InsectSpeciesInfo.binomial.genus")).hasSize(2);
        assertThat(counts.violationsUnder("InsectSpeciesInfo.displayName.genus")).hasSize(2);
    }

    @Test
    void binomial_withoutGenus_countsNothing() {
        speciesWith(Set.of()).displayName(null);

        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void binomial_withGenus_joinsGenusAndEpithet() {
        InsectSpeciesInfo species = speciesWith(Set.of());
        InsectGenusInfo genus = new InsectGenusInfo(InsectGenusName.of("battus"), InsectFamilyName.of("papilionidae"),
                TaxonomicGenus.of("Battus"), displayNameDescription(), Set.of(), null, null);

        assertThat(species.binomial(genus)).isEqualTo("Battus philenor");
    }

    private static InsectSpeciesInfo speciesWith(Set<CommonName> commonNames) {
        return new InsectSpeciesInfo(InsectSpeciesName.of("battus-philenor"), InsectGenusName.of("battus"),
                TaxonomicSpecies.of("philenor"), displayNameDescription(), commonNames,
                null, null, null, null, null, null, null, null, null, null);
    }

    // ----- nameIsGenusAndEpithet -----

    @Test
    void nameIsGenusAndEpithet_holdsWhenTheNameIsGenusDashEpithet() {
        assertThat(violationsOf(ruleSpecies("agraulis-vanillae", "agraulis", "vanillae"))).isEmpty();
    }

    @Test
    void nameIsGenusAndEpithet_isViolatedWhenTheEpithetDiffers() {
        assertThat(violationsOf(ruleSpecies("agraulis-vanillae", "agraulis", "incarnata")))
                .containsExactly(".entity.nameIsGenusAndEpithet");
    }

    @Test
    void nameIsGenusAndEpithet_isViolatedWhenTheGenusDiffers() {
        assertThat(violationsOf(ruleSpecies("agraulis-vanillae", "dione", "vanillae")))
                .containsExactly(".entity.nameIsGenusAndEpithet");
    }

    @Test
    void nameIsGenusAndEpithet_isNotReportedWhenAPartIsMissing() {
        assertThat(violationsOf(ruleSpecies(null, "agraulis", "vanillae"))).containsExactly(".entity.name");
        assertThat(violationsOf(ruleSpecies("agraulis-vanillae", null, "vanillae")))
                .containsExactly(".entity.genusName");
        assertThat(violationsOf(ruleSpecies("agraulis-vanillae", "agraulis", null)))
                .containsExactly(".entity.epithet");
    }

    private static InsectSpeciesInfo ruleSpecies(String name, String genus, String epithet) {
        return new InsectSpeciesInfo(
                name == null ? null : InsectSpeciesName.of(name),
                genus == null ? null : InsectGenusName.of(genus),
                epithet == null ? null : TaxonomicSpecies.of(epithet),
                description(),
                Set.of(),
                null,
                null,
                null, null, null, null, null, null, null, null);
    }

    /** The names of every violation the Observer finds walking {@code entity}, without the observation prefix. */
    private static Set<String> violationsOf(Observable entity) {
        MethodObserver methodObserver = Observer.forClass(InsectSpeciesInfoTest.class).forMethod("violationsOf");
        return methodObserver.observable(entity, "entity").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    @Test
    void placedIn_isViolatedWhenNotACladeSlug() {
        assertThat(violationsOf(ruleSpecies("agraulis-vanillae", "agraulis", "vanillae").withPlacedIn(CladeName.of("Not A Slug")))).containsExactly(".entity.placedIn");
    }

    @Test
    void placedIn_holdsWhenNull() {
        assertThat(violationsOf(ruleSpecies("agraulis-vanillae", "agraulis", "vanillae"))).doesNotContain(".entity.placedIn");
    }
}
