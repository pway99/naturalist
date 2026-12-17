package com.naturalist.authority.eol;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.hierarchy.TestEolHierarchyIdentifiers.PageIds;
import com.naturalist.authority.eol.traits.EolInheritedTrait;
import com.naturalist.authority.eol.traits.EolInheritedTraitName;
import com.naturalist.authority.eol.traits.EolInheritedTraitTestEntitySource;
import com.naturalist.authority.eol.traits.EolPageTraits;
import com.naturalist.authority.eol.traits.EolTraitName;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Traits;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Map;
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
        Map<EolPageId, EolRankFacts> together = source.factsFor(seeded);
        for (EolPageId page : seeded) {
            Optional<EolPageTraits> pageTraits = traits.pageTraits().forPage(page);
            if (pageTraits.isEmpty()) {
                continue;
            }
            String text = together.get(page).text();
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
        assertThat(together).containsOnlyKeys(seeded);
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
    void factsFor_severalPages_areAnsweredTogether_andThoseNotInTheHierarchyAreLeftOut() {
        Set<EolPageId> asked = Set.of(PageIds.ApisMellifera, PageIds.Araneae, PageIds.Insecta, PageIds.NotFound);

        Map<EolPageId, EolRankFacts> together = source.factsFor(asked);

        assertThat(together).containsOnlyKeys(PageIds.ApisMellifera, PageIds.Araneae, PageIds.Insecta);
        assertThat(together.get(PageIds.ApisMellifera).text()).startsWith("Apis mellifera is a species");
        assertThat(together.get(PageIds.Araneae).text()).startsWith("Araneae is a ");
        assertThat(together.get(PageIds.Insecta).citations()).isEmpty();
        List<OnlineSource> expected = traits.pageTraits().forPage(PageIds.ApisMellifera).orElseThrow().groups().stream()
                .filter(group -> !EolRankSourceImpl.BOOKKEEPING.contains(group.predicate().uri()))
                .flatMap(group -> group.first().stream())
                .map(entry -> entry.attribution().citation())
                .distinct()
                .toList();
        assertThat(together.get(PageIds.ApisMellifera).citations()).containsExactlyElementsOf(expected);
    }

    @Test
    void factsFor_aNullSet_isRefused() {
        assertThatThrownBy(() -> source.factsFor((Set<EolPageId>) null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void factsFor_noPages_isEmpty() {
        assertThat(source.factsFor(Set.<EolPageId>of())).isEmpty();
    }

    @Test
    void factsFor_aPageNotInTheHierarchy_isEmpty() {
        assertThat(source.factsFor(EolPageId.of("999999999"))).isEmpty();
    }

    @Test
    void factsFor_null_isRefused() {
        assertThatThrownBy(() -> source.factsFor((EolPageId) null)).isInstanceOf(InvariantViolationException.class);
    }
}
