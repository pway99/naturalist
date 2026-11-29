package com.naturalist.insects;

import com.naturalist.fieldnotes.CommonName;
import com.naturalist.RandomValue;
import com.naturalist.clades.Clade;
import com.naturalist.clades.Papilionidae;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicFamily;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectFamilyInfoTest {

    @Test
    void withPlacedInReturnsNewInstanceWithUpdatedClade() {
        InsectFamilyInfo family = familyWithPlacedIn(null);

        InsectFamilyInfo updated = family.withPlacedIn(new Papilionidae());

        assertThat(updated.placedIn()).isEqualTo(new Papilionidae());
        assertThat(family.placedIn()).isNull();
    }

    private static InsectFamilyInfo familyWithPlacedIn(Clade placedIn) {
        return new InsectFamilyInfo(
                InsectFamilyName.of("papilionidae"),
                InsectOrderName.of("lepidoptera"),
                TaxonomicFamily.of("Papilionidae"),
                description(),
                Set.of(),
                placedIn);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    void displayName_prefersAlphabeticallyFirstCommonName() {
        InsectFamilyInfo rank = familyWith(Set.of(CommonName.of("Zebra Swallowtail"), CommonName.of("Pipevine Swallowtail")));

        assertThat(rank.displayName()).isEqualTo("Pipevine Swallowtail");
    }

    @Test
    void displayName_fallsBackToScientificName() {
        InsectFamilyInfo rank = familyWith(Set.of());

        assertThat(rank.displayName()).isEqualTo("Papilionidae");
    }

    private static Description displayNameDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    private static InsectFamilyInfo familyWith(Set<CommonName> commonNames) {
        return new InsectFamilyInfo(InsectFamilyName.of("papilionidae"), InsectOrderName.of("lepidoptera"),
                TaxonomicFamily.of("Papilionidae"), displayNameDescription(), commonNames, null);
    }

    // ----- nameIsSlugOfFamily -----

    @Test
    void nameIsSlugOfFamily_holdsWhenTheNameIsTheScientificNameSlugged() {
        assertThat(violationsOf(new InsectFamilyInfo(InsectFamilyName.of("papilionidae"), InsectOrderName.of("lepidoptera"), TaxonomicFamily.of("Papilionidae"), ruleDescription(), Set.of(), null))).isEmpty();
    }

    @Test
    void nameIsSlugOfFamily_countsAnInvalidFamilyInsteadOfThrowing() {
        assertThat(violationsOf(new InsectFamilyInfo(InsectFamilyName.of("papilionidae"), InsectOrderName.of("lepidoptera"), TaxonomicFamily.of("papilionidae"), ruleDescription(), Set.of(), null))).containsExactly(".entity.family");
    }

    @Test
    void nameIsSlugOfFamily_isViolatedWhenTheNameSpellsAnotherTaxon() {
        assertThat(violationsOf(new InsectFamilyInfo(InsectFamilyName.of("papilionidae"), InsectOrderName.of("lepidoptera"), TaxonomicFamily.of("Nymphalidae"), ruleDescription(), Set.of(), null))).containsExactly(".entity.nameIsSlugOfFamily");
    }

    @Test
    void nameIsSlugOfFamily_isNotReportedWhenAPartIsMissing() {
        assertThat(violationsOf(new InsectFamilyInfo(null, InsectOrderName.of("lepidoptera"), TaxonomicFamily.of("Papilionidae"), ruleDescription(), Set.of(), null))).containsExactly(".entity.name");
        assertThat(violationsOf(new InsectFamilyInfo(InsectFamilyName.of("papilionidae"), InsectOrderName.of("lepidoptera"), null, ruleDescription(), Set.of(), null))).containsExactly(".entity.family");
    }

    private static Description ruleDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    /** The names of every violation the Observer finds walking {@code entity}, without the observation prefix. */
    private static Set<String> violationsOf(Observable entity) {
        MethodObserver methodObserver = Observer.forClass(InsectFamilyInfoTest.class).forMethod("violationsOf");
        return methodObserver.observable(entity, "entity").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }
}
