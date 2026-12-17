package com.naturalist.insects;

import com.naturalist.fieldnotes.CommonName;
import com.naturalist.RandomValue;
import com.naturalist.clades.CladeName;
import com.naturalist.fieldnotes.Description;
import com.naturalist.taxonomy.TaxonomicGenus;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class InsectGenusInfoTest {

    @Test
    void withPlacedInReturnsNewInstanceWithUpdatedCladeName() {
        InsectGenusInfo genus = genusWithPlacedIn(null);

        InsectGenusInfo updated = genus.withPlacedIn(CladeName.of("papilionidae"));

        assertThat(updated.placedIn()).isEqualTo(CladeName.of("papilionidae"));
        assertThat(genus.placedIn()).isNull();
    }

    private static InsectGenusInfo genusWithPlacedIn(CladeName placedIn) {
        return new InsectGenusInfo(
                InsectGenusName.of("battus"),
                InsectFamilyName.of("papilionidae"),
                TaxonomicGenus.of("Battus"),
                description(),
                Set.of(),
                placedIn, null);
    }

    private static Description description() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    @Test
    void displayName_prefersAlphabeticallyFirstCommonName() {
        InsectGenusInfo rank = genusWith(Set.of(CommonName.of("Zebra Swallowtail"), CommonName.of("Pipevine Swallowtail")));

        assertThat(rank.displayName()).isEqualTo("Pipevine Swallowtail");
    }

    @Test
    void displayName_fallsBackToScientificName() {
        InsectGenusInfo rank = genusWith(Set.of());

        assertThat(rank.displayName()).isEqualTo("Battus");
    }

    private static Description displayNameDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    private static InsectGenusInfo genusWith(Set<CommonName> commonNames) {
        return new InsectGenusInfo(InsectGenusName.of("battus"), InsectFamilyName.of("papilionidae"),
                TaxonomicGenus.of("Battus"), displayNameDescription(), commonNames, null, null);
    }

    // ----- nameIsSlugOfGenus -----

    @Test
    void nameIsSlugOfGenus_holdsWhenTheNameIsTheScientificNameSlugged() {
        assertThat(violationsOf(new InsectGenusInfo(InsectGenusName.of("battus"), InsectFamilyName.of("papilionidae"), TaxonomicGenus.of("Battus"), ruleDescription(), Set.of(), null, null))).isEmpty();
    }

    @Test
    void nameIsSlugOfGenus_isViolatedWhenTheNameSpellsAnotherTaxon() {
        assertThat(violationsOf(new InsectGenusInfo(InsectGenusName.of("battus"), InsectFamilyName.of("papilionidae"), TaxonomicGenus.of("Papilio"), ruleDescription(), Set.of(), null, null))).containsExactly(".entity.nameIsSlugOfGenus");
    }

    @Test
    void nameIsSlugOfGenus_isNotReportedWhenAPartIsMissing() {
        assertThat(violationsOf(new InsectGenusInfo(null, InsectFamilyName.of("papilionidae"), TaxonomicGenus.of("Battus"), ruleDescription(), Set.of(), null, null))).containsExactly(".entity.name");
        assertThat(violationsOf(new InsectGenusInfo(InsectGenusName.of("battus"), InsectFamilyName.of("papilionidae"), null, ruleDescription(), Set.of(), null, null))).containsExactly(".entity.genus");
    }

    private static Description ruleDescription() {
        return new Description(
                RandomValue.string(), RandomValue.string(),
                RandomValue.string(), RandomValue.string());
    }

    /** The names of every violation the Observer finds walking {@code entity}, without the observation prefix. */
    private static Set<String> violationsOf(Observable entity) {
        MethodObserver methodObserver = Observer.forClass(InsectGenusInfoTest.class).forMethod("violationsOf");
        return methodObserver.observable(entity, "entity").violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    @Test
    void placedIn_isViolatedWhenNotACladeSlug() {
        assertThat(violationsOf(genusWithPlacedIn(null).withPlacedIn(CladeName.of("Not A Slug")))).containsExactly(".entity.placedIn");
    }

    @Test
    void placedIn_holdsWhenNull() {
        assertThat(violationsOf(genusWithPlacedIn(null))).doesNotContain(".entity.placedIn");
    }
}
