package com.naturalist.authority.eol.traits;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PageTraitsCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.AttributionCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Pages;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Terms;
import com.naturalist.authority.eol.traits.TestEolTraitIdentifiers.Traits;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EolTraitQueryImplTest {

    /** Bombus: a page the sample gives no records of its own. */
    private static final EolPageId BOMBUS = EolPageId.of("1048035");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    EolTraitQuery query;

    private static EolPageTraits.Group group(EolPageTraits view, EolTermUri predicate) {
        return view.groups().stream()
                .filter(group -> group.predicate().uri().equals(predicate))
                .findFirst()
                .orElseThrow();
    }

    @Test
    void pageTraits_forPages_rejectsNull() {
        assertThatThrownBy(() -> query.pageTraits().forPages(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void pageTraits_forPages_empty_isEmpty() {
        assertThat(query.pageTraits().forPages(Set.of()).isEmpty()).isTrue();
    }

    @Test
    void pageTraits_forPages_giveEachPageWhatForPageGives_andLeaveOutThoseWithNoFacts() {
        Set<EolPageId> asked = Set.of(Pages.ApisMellifera, Pages.DanausPlexippus, Pages.Stagmomantis, BOMBUS,
                Pages.NotFound);

        PageTraitsCollection together = query.pageTraits().forPages(asked);

        assertThat(together.stream().map(EolPageTraits::page).toList())
                .containsExactlyInAnyOrder(Pages.ApisMellifera, Pages.DanausPlexippus, Pages.Stagmomantis);
        for (EolPageId page : List.of(Pages.ApisMellifera, Pages.DanausPlexippus, Pages.Stagmomantis)) {
            assertThat(together.forPage(page)).as("the page's facts, found by page")
                    .contains(query.pageTraits().forPage(page).orElseThrow());
        }
        assertThat(together.forPage(BOMBUS)).as("a page with no facts has none in the collection").isEmpty();
        assertThat(query.pageTraits().forPage(BOMBUS)).isEmpty();
    }

    @Test
    void pageTraits_apisMellifera_groupsOwnAndInherited() {
        EolPageTraits view = query.pageTraits().forPage(Pages.ApisMellifera).orElseThrow();

        assertThat(view.groups()).hasSize(15);
        assertThat(view.groups().getFirst().predicate().uri()).isEqualTo(Terms.BodyLength.uri);
        assertThat(view.groups().getFirst().ownCount()).isEqualTo(2);
        assertThat(view.groups().getFirst().first()).hasSize(2);

        EolPageTraits.Group developmentalMode = group(view, Terms.DevelopmentalMode.uri);
        assertThat(developmentalMode.ownCount()).isZero();
        assertThat(developmentalMode.inheritedCount()).isEqualTo(1);
        assertThat(developmentalMode.first()).singleElement().satisfies(entry -> {
            assertThat(entry.trait().name()).isEqualTo(Traits.EndopterygotaDevelopmentalMode.name);
            assertThat(entry.inheritedFrom()).isEqualTo(Pages.Endopterygota);
        });

        assertThat(view.groups()).allSatisfy(group -> assertThat(group.first()).allSatisfy(entry -> {
            assertThat(entry.attribution().trait()).isEqualTo(entry.trait().name());
            assertThat(entry.inheritedFrom() == null).isEqualTo(entry.trait().page().equals(Pages.ApisMellifera));
        }));
    }

    /** A page labels each value without another read: the view carries the terms its records use, and only those. */
    @Test
    void pageTraits_apisMellifera_carriesTheTermsItsValuesUse() {
        EolPageTraits view = query.pageTraits().forPage(Pages.ApisMellifera).orElseThrow();
        Set<EolTermUri> used = view.groups().stream()
                .flatMap(group -> group.first().stream())
                .flatMap(entry -> entry.trait().termsUsed().stream())
                .collect(Collectors.toSet());

        assertThat(view.terms()).isNotEmpty();
        assertThat(used).containsAll(view.terms().keySet());
        assertThat(view.terms()).allSatisfy((uri, term) -> assertThat(term.uri()).isEqualTo(uri));
    }

    @Test
    void pageTraits_danaus_sharedInheritedRecordAppearsOnce() {
        EolPageTraits view = query.pageTraits().forPage(Pages.DanausPlexippus).orElseThrow();

        EolPageTraits.Group cellularity = group(view, Terms.Cellularity.uri);
        assertThat(cellularity.first()).singleElement()
                .satisfies(entry -> assertThat(entry.inheritedFrom()).isEqualTo(Pages.Metazoa));
        EolPageTraits.Group feeding = group(view, Terms.FeedingStructure.uri);
        assertThat(feeding.ownCount()).isZero();
        assertThat(feeding.inheritedCount()).isEqualTo(2);
        assertThat(group(view, Terms.GeographicDistribution.uri).ownCount()).isEqualTo(1);
        // most facts first
        assertThat(view.groups().getFirst()).isEqualTo(feeding);
    }

    @Test
    void pageTraits_pageWithOnlyInheritedFacts_isPresent() {
        EolTraitName trait = Traits.EndopterygotaDevelopmentalMode.name;
        nte.get(NaturalistDatabase.class).getNamed(EolInheritedTraitTestEntitySource.class)
                .insert(new EolInheritedTrait(EolInheritedTraitName.of(BOMBUS, trait), BOMBUS, trait));

        EolPageTraits view = query.pageTraits().forPage(BOMBUS).orElseThrow();

        assertThat(view.groups()).singleElement().satisfies(group -> {
            assertThat(group.ownCount()).isZero();
            assertThat(group.inheritedCount()).isEqualTo(1);
            assertThat(group.first()).singleElement()
                    .satisfies(entry -> assertThat(entry.inheritedFrom()).isEqualTo(Pages.Endopterygota));
        });
    }

    @Test
    void pageTraits_pageWithNone_isEmpty() {
        assertThat(query.pageTraits().forPage(Pages.NotFound)).isEmpty();
    }

    @Test
    void pageTraits_everyResourceLicenceIsLabelled() {
        EolPageTraits view = query.pageTraits().forPage(Pages.ApisMellifera).orElseThrow();

        assertThat(view.groups()).flatMap(EolPageTraits.Group::first)
                .extracting(entry -> entry.attribution().licence().label())
                .doesNotContainNull()
                .contains("CC BY 4.0", "CC0 1.0");
    }

    @Test
    void pageTraits_rejectsNull() {
        assertThatThrownBy(() -> query.pageTraits().forPage(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("page");
    }

    @Test
    void traitsForPage_stagmomantisDistribution_pagesOwnRecords() {
        Page<EolTrait> first = query.traits().forPage(Pages.Stagmomantis, Terms.GeographicDistribution.uri,
                PageRequest.of(0, 2));
        Page<EolTrait> second = query.traits().forPage(Pages.Stagmomantis, Terms.GeographicDistribution.uri,
                PageRequest.of(1, 2));

        assertThat(first.content()).extracting(EolTrait::name)
                .containsExactly(EolTraitName.of("r101-pk131293564"), EolTraitName.of("r253-pk125367207"));
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(EolTrait::name).containsExactly(EolTraitName.of("r344-pk220729191"));
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    void traitsForPage_inheritedOnly_pagesThroughInheritedRecords() {
        Page<EolTrait> first = query.traits().forPage(Pages.DanausPlexippus, Terms.FeedingStructure.uri,
                PageRequest.of(0, 1));
        Page<EolTrait> second = query.traits().forPage(Pages.DanausPlexippus, Terms.FeedingStructure.uri,
                PageRequest.of(1, 1));

        assertThat(first.content()).extracting(EolTrait::name).containsExactly(EolTraitName.of("r1216-pk289515126"));
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(EolTrait::name).containsExactly(EolTraitName.of("r1216-pk289515805"));
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    void traitsForPage_pageStraddlingOwnAndInherited_fillsFromInherited() {
        // Danaus gets one own feeding-structure record beside the two it inherits, so page 0 of 2 straddles both
        NaturalistDatabase db = nte.get(NaturalistDatabase.class);
        EolTrait template = query.traits().getByName(EolTraitName.of("r1216-pk289515126")).orElseThrow();
        EolTraitName own = EolTraitName.fromTraitPk("R1216-PK900000001");
        db.getNamed(EolTraitTestEntitySource.class).insert(new EolTrait(own, Pages.DanausPlexippus,
                template.resource(), template.predicate(), template.value(), template.scientificName(),
                template.source(), template.citation(), template.method(), template.remarks(), template.sampleSize(),
                template.sex(), template.lifeStage(), template.statisticalMethod(), template.compilers(),
                template.contributors(), template.determinedBy(), template.metadata()));

        Page<EolTrait> first = query.traits().forPage(Pages.DanausPlexippus, Terms.FeedingStructure.uri,
                PageRequest.of(0, 2));
        Page<EolTrait> second = query.traits().forPage(Pages.DanausPlexippus, Terms.FeedingStructure.uri,
                PageRequest.of(1, 2));

        assertThat(first.content()).extracting(EolTrait::name)
                .containsExactly(own, EolTraitName.of("r1216-pk289515126"));
        assertThat(first.hasNext()).isTrue();
        assertThat(second.content()).extracting(EolTrait::name).containsExactly(EolTraitName.of("r1216-pk289515805"));
        assertThat(second.hasNext()).isFalse();
    }

    @Test
    void traitsForPage_rejectsNull() {
        assertThatThrownBy(() -> query.traits().forPage(Pages.ApisMellifera, null, PageRequest.of(0, 2)))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("predicate");
    }

    @Test
    void attributions_apisDistribution_hasReferencesAndCitation() {
        AttributionCollection found = query.traits().attributions(
                query.traits().findByNameSet(Set.of(Traits.ApisDistribution.name)));

        EolAttribution attribution = found.forTrait(Traits.ApisDistribution.name).orElseThrow();
        assertThat(attribution.references()).hasSize(2);
        assertThat(attribution.resourceTitle()).isEqualTo("North Pacific Species List");
        OnlineSource citation = attribution.citation();
        assertThat(citation.authorityReference().url()).isEqualTo(attribution.record());
    }

    @Test
    void attributions_eachRecordHasOne() {
        AttributionCollection found = query.traits().attributions(query.traits().findByNameSet(
                Set.of(Traits.ApisDistribution.name, Traits.ApisFirstAppearance.name)));

        assertThat(found.size()).isEqualTo(2);
        assertThat(found.forTrait(Traits.NotFound.name)).isEmpty();
    }

    @Test
    void attributions_rejectsNull() {
        assertThatThrownBy(() -> query.traits().attributions(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("traits");
    }

    @Test
    void terms_byUris_skipsUnknown() {
        assertThat(query.terms().byUris(Set.of(Terms.Habitat.uri, Terms.NotFound.uri)).stream())
                .extracting(EolTerm::name)
                .containsExactly(Terms.Habitat.name);
    }

    @Test
    void terms_byUris_rejectsNull() {
        assertThatThrownBy(() -> query.terms().byUris(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("uris");
    }

    @Test
    void resources_all_pagesInNameOrder() {
        Page<EolResource> page = query.resources().all(PageRequest.of(0, 5));

        assertThat(page.content()).hasSize(5);
        assertThat(page.hasNext()).isTrue();
    }

    @Test
    void resources_all_rejectsNull() {
        assertThatThrownBy(() -> query.resources().all(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("request");
    }

    @Test
    void releases_current_isSampleRelease() {
        Optional<EolTraitRelease> current = query.releases().current();

        assertThat(current).map(EolTraitRelease::name).contains(TestEolTraitIdentifiers.Releases.June2026.name);
    }

    @Test
    void releases_findByNameSet_skipsUnknown() {
        assertThat(query.releases().findByNameSet(Set.of(TestEolTraitIdentifiers.Releases.June2026.name)).size())
                .isEqualTo(1);
    }

    @Test
    void partners_answerWhoIsRecordedWithThePage() {
        PartnerCollection partners = query.traits().partners(new EolPartnerSearch(Pages.BattusPhilenor,
                Set.of(Terms.PreyOn.uri), Set.of()));

        assertThat(partners.stream()).containsExactly(new EolPartner(EolPartner.Side.OBJECT, Pages.ArgiopeAurantia,
                Terms.PreyOn.uri, 1, EolTraitName.of("r20-pk130045329"), 0, null));
    }

    @Test
    void partners_rejectsNull() {
        assertThatThrownBy(() -> query.traits().partners(null)).isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("search");
        assertThat(nte.counts().violations("EolTraitRecordQueryImpl.partners.search")).hasSize(1);
    }

    @Test
    void attributions_empty_isEmpty() {
        assertThat(query.traits().attributions(TraitCollection.empty()).isEmpty()).isTrue();
    }

    @Test
    void attributions_invalidRecord_isCountedAndLeftOut_theOthersStay() {
        EolTrait distribution = query.traits().findByNameSet(Set.of(Traits.ApisDistribution.name)).stream()
                .findFirst().orElseThrow();
        EolTrait nameless = new EolTrait(null, distribution.page(), distribution.resource(), distribution.predicate(),
                distribution.value(), null, null, null, null, null, null, null, null, null, Set.of(), Set.of(), Set.of(),
                List.of());

        AttributionCollection found = query.traits().attributions(TraitCollection.of(List.of(nameless, distribution)));

        assertThat(found.size()).isEqualTo(1);
        assertThat(found.forTrait(Traits.ApisDistribution.name)).isPresent();
        assertThat(nte.counts().violations("EolTraitRecordQueryImpl.attributions.trait.name")).hasSize(1);
    }
}
