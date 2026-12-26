package com.naturalist.authority.eol;

import java.util.Arrays;
import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolRankEntityCollections.RankFactsCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.EolLineage;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import com.naturalist.authority.eol.traits.EolInheritedTrait;
import com.naturalist.authority.eol.traits.EolInheritedTraitName;
import com.naturalist.authority.eol.traits.EolInheritedTraitTestEntitySource;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolTrait;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.authority.eol.traits.EolTraitTestEntitySource;
import com.naturalist.authority.eol.traits.EolTraitValue;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Traits;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolRankSourceImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    EolRankSourceImpl source;

    @Wired
    EolHierarchyQuery hierarchy;

    @Wired
    EolTraitQuery traits;

    @Test
    void factsFor_apisMellifera_namesItsLineageChildCountAndFacts() {
        EolRankFacts facts = source.factsFor(PageIds.ApisMellifera).orElseThrow();

        assertThat(facts.text())
                .startsWith("Apis mellifera is a species in the Encyclopedia of Life's Dynamic Hierarchy (EOL page 1045608).")
                .contains("Its lineage, from Life down: ")
                .contains("It has " + hierarchy.taxa().childCounts(Set.of(PageIds.ApisMellifera)).get(PageIds.ApisMellifera)
                        + " direct child taxa in the hierarchy.")
                .contains("Facts from EOL TraitBank:");
    }

    @Test
    void factsFor_apisMellifera_citesEveryFactItGives() {
        EolRankFacts facts = source.factsFor(PageIds.ApisMellifera).orElseThrow();
        EolPageTraits pageTraits = traits.pageTraits().forPage(PageIds.ApisMellifera).orElseThrow();
        List<OnlineSource> expected = pageTraits.groups().stream()
                .filter(group -> !EolRankSourceImpl.BOOKKEEPING.contains(group.predicate().uri()))
                .flatMap(group -> group.first().stream())
                .map(entry -> entry.attribution().citation())
                .distinct()
                .toList();

        assertThat(expected).isNotEmpty();
        assertThat(facts.citations()).containsExactlyElementsOf(expected);
    }

    @Test
    void distinct_twoFactsFromOneResource_citeItOnce_inTheOrderFirstMet() {
        List<OnlineSource> seeded = source.factsFor(PageIds.ApisMellifera).orElseThrow().citations();
        assertThat(seeded).hasSizeGreaterThan(1);
        OnlineSource first = seeded.get(0);
        OnlineSource second = seeded.get(1);

        assertThat(EolRankSourceImpl.distinct(List.of(first, second, first, second, first)))
                .containsExactly(first, second);
    }

    @Test
    void factsFor_neverGivesABookkeepingPredicate() {
        Set<EolPageId> seeded = Set.of(PageIds.ApisMellifera, PageIds.Metazoa, PageIds.Araneae,
                PageIds.DanausPlexippus, PageIds.StagmomantisCalifornica);
        int checked = 0;
        RankFactsCollection together = source.factsFor(seeded);
        for (EolPageId page : seeded) {
            Optional<EolPageTraits> pageTraits = traits.pageTraits().forPage(page);
            if (pageTraits.isEmpty()) {
                continue;
            }
            String text = together.forPage(page).orElseThrow().text();
            for (EolPageTraits.Group group : pageTraits.get().groups()) {
                if (EolRankSourceImpl.BOOKKEEPING.contains(group.predicate().uri())) {
                    String label = group.predicate().label() != null
                            ? group.predicate().label()
                            : String.valueOf(NamedValues.value(group.predicate().uri()));
                    assertThat(text).doesNotContain("- " + label + ":");
                    checked++;
                }
            }
        }
        assertThat(together.stream().map(EolRankFacts::page).toList()).containsExactlyInAnyOrderElementsOf(seeded);
        assertThat(checked).as("bookkeeping groups the seed holds").isPositive();
    }

    @Test
    void factsFor_aPageWithNoTraits_isLineageAndChildCountOnly() {
        EolPageId page = PageIds.Insecta;
        assertThat(traits.pageTraits().forPage(page)).isEmpty();

        EolRankFacts facts = source.factsFor(page).orElseThrow();

        assertThat(facts.text()).doesNotContain("Facts from EOL TraitBank");
        assertThat(facts.citations()).isEmpty();
    }

    @Test
    void factsFor_inheritedFacts_sayWhichTaxonTheyComeFrom() {
        // Insecta is in the hierarchy and has no records of its own; give it one inherited from Endopterygota
        EolTraitName trait = Traits.EndopterygotaDevelopmentalMode.name;
        nte.get(NaturalistDatabase.class).getNamed(EolInheritedTraitTestEntitySource.class)
                .insert(new EolInheritedTrait(EolInheritedTraitName.of(PageIds.Insecta, trait), PageIds.Insecta, trait));

        assertThat(source.factsFor(PageIds.Insecta).orElseThrow().text()).contains("(inherited from ");
    }

    @Test
    void factsFor_valuesOfOneDataset_nameItOnce_afterTheLastOfThem() {
        assertThat(source.factsFor(PageIds.ApisMellifera).orElseThrow().text().lines())
                .contains("- body length: 12 mm; 15.5 mm [AmericanInsects]");
    }

    @Test
    void factsFor_valuesOfSeveralDatasets_eachNameTheirOwn() {
        assertThat(source.factsFor(PageIds.StagmomantisCalifornica).orElseThrow().text().lines())
                .contains("- geographic distribution: North Pacific [North Pacific Species List]; "
                        + "Mexico [Mexico Species List]; United States [United States Species List]");
    }

    @Test
    void factsFor_datasetsThatAlternate_areGathered_andTheirCitationsFollowTheText() {
        EolTrait northPacific = distributionOfStagmomantis("r101-pk131293564");
        insertLike(northPacific, "r900-pk1", "Baja California");

        EolRankFacts facts = source.factsFor(PageIds.StagmomantisCalifornica).orElseThrow();

        assertThat(facts.text().lines())
                .contains("- geographic distribution: North Pacific; Baja California [North Pacific Species List]; "
                        + "Mexico [Mexico Species List]; United States [United States Species List]");
        assertThat(facts.citations().stream()
                .map(OnlineSource::title)
                .filter(title -> title.contains(" Species List ")))
                .containsExactly(
                        "North Pacific Species List (EOL TraitBank record R101-PK131293564)",
                        "North Pacific Species List (EOL TraitBank record R900-PK1)",
                        "Mexico Species List (EOL TraitBank record R253-PK125367207)",
                        "United States Species List (EOL TraitBank record R344-PK220729191)");
    }

    @Test
    void factsFor_aListCutShort_saysHowManyOfThePredicatesRecordsItShows_ownAndInherited() {
        EolTrait northPacific = distributionOfStagmomantis("r101-pk131293564");
        insertLike(northPacific, "r900-pk1", "Baja California");
        insertLike(northPacific, "r900-pk2", "Sonora");
        insertLike(northPacific, "r900-pk3", "Sinaloa");
        // Araneae's distribution in Aruba, inherited: the seventh record of the predicate, and not shown
        EolTraitName aruba = EolTraitName.of("r159-pk218021175");
        nte.get(NaturalistDatabase.class).getNamed(EolInheritedTraitTestEntitySource.class)
                .insert(new EolInheritedTrait(EolInheritedTraitName.of(PageIds.StagmomantisCalifornica, aruba),
                        PageIds.StagmomantisCalifornica, aruba));

        assertThat(source.factsFor(PageIds.StagmomantisCalifornica).orElseThrow().text().lines())
                .contains("- geographic distribution (5 of 7 records): "
                        + "North Pacific; Baja California; Sonora [North Pacific Species List]; "
                        + "Mexico [Mexico Species List]; United States [United States Species List]");
    }

    private EolTrait distributionOfStagmomantis(String name) {
        return nte.get(NaturalistDatabase.class).getNamed(EolTraitTestEntitySource.class)
                .getByName(EolTraitName.of(name)).orElseThrow();
    }

    /** Stores a record like {@code trait}, from the same dataset about the same page, stating {@code place}. */
    private void insertLike(EolTrait trait, String name, String place) {
        nte.get(NaturalistDatabase.class).getNamed(EolTraitTestEntitySource.class)
                .insert(new EolTrait(EolTraitName.of(name), trait.page(), trait.resource(), trait.predicate(),
                        new EolTraitValue.Literal(place), trait.scientificName(), trait.source(), trait.citation(),
                        trait.method(), trait.remarks(), trait.sampleSize(), trait.sex(), trait.lifeStage(),
                        trait.statisticalMethod(), trait.compilers(), trait.contributors(), trait.determinedBy(),
                        trait.metadata()));
    }

    @Test
    void factsFor_severalPages_areAnsweredTogether_andThoseNotInTheHierarchyAreLeftOut() {
        Set<EolPageId> asked = Set.of(PageIds.ApisMellifera, PageIds.Araneae, PageIds.Insecta, PageIds.NotFound);

        RankFactsCollection together = source.factsFor(asked);

        assertThat(together.stream().map(EolRankFacts::page).toList())
                .containsExactlyInAnyOrder(PageIds.ApisMellifera, PageIds.Araneae, PageIds.Insecta);
        assertThat(together.forPage(PageIds.ApisMellifera).orElseThrow().text()).startsWith("Apis mellifera is a species");
        assertThat(together.forPage(PageIds.Araneae).orElseThrow().text()).startsWith("Araneae is a ");
        assertThat(together.forPage(PageIds.Insecta).orElseThrow().citations()).isEmpty();
        assertThat(together.forPage(PageIds.NotFound)).as("a page the collection holds no facts for").isEmpty();
        List<OnlineSource> expected = traits.pageTraits().forPage(PageIds.ApisMellifera).orElseThrow().groups().stream()
                .filter(group -> !EolRankSourceImpl.BOOKKEEPING.contains(group.predicate().uri()))
                .flatMap(group -> group.first().stream())
                .map(entry -> entry.attribution().citation())
                .distinct()
                .toList();
        assertThat(together.forPage(PageIds.ApisMellifera).orElseThrow().citations()).containsExactlyElementsOf(expected);
    }

    @Test
    void factsFor_onALineageAlreadyRead_answersWhatTheSetFormDoes_forThePagesOnIt() {
        EolLineage lineage = hierarchy.taxa().lineage(PageIds.ApisMellifera).orElseThrow();
        Set<EolPageId> asked = Set.of(PageIds.ApisMellifera, PageIds.Insecta, PageIds.Araneae);

        RankFactsCollection onLineage = source.factsFor(lineage, asked);

        assertThat(onLineage.stream().map(EolRankFacts::page).toList()).as("Araneae is not on the bee's lineage")
                .containsExactlyInAnyOrder(PageIds.ApisMellifera, PageIds.Insecta);
        RankFactsCollection read = source.factsFor(Set.of(PageIds.ApisMellifera, PageIds.Insecta));
        assertThat(onLineage.forPage(PageIds.ApisMellifera)).isEqualTo(read.forPage(PageIds.ApisMellifera));
        assertThat(onLineage.forPage(PageIds.Insecta)).isEqualTo(read.forPage(PageIds.Insecta));
        assertThat(onLineage.forPage(PageIds.Araneae)).isEmpty();
    }

    @Test
    void factsFor_aNullLineage_isRefused() {
        assertThatThrownBy(() -> source.factsFor(null, Set.of(PageIds.Insecta)))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void factsFor_aNullSet_isRefused() {
        assertThatThrownBy(() -> source.factsFor((Set<EolPageId>) null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void factsFor_noPages_isEmpty() {
        assertThat(source.factsFor(Set.<EolPageId>of()).isEmpty()).isTrue();
    }

    @Test
    void factsFor_aPageNotInTheHierarchy_isEmpty() {
        assertThat(source.factsFor(EolPageId.of("999999999"))).isEmpty();
    }

    @Test
    void factsFor_null_isRefused() {
        assertThatThrownBy(() -> source.factsFor((EolPageId) null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void distinct_aBadOrMissingCitation_isLeftOut() {
        OnlineSource sound = source.factsFor(PageIds.ApisMellifera).orElseThrow().citations().get(0);
        OnlineSource untitled = new OnlineSource(sound.name(), sound.authorityReference(), " ", null, null, null);

        assertThat(EolRankSourceImpl.distinct(Arrays.asList(untitled, sound, null))).containsExactly(sound);
    }
}
