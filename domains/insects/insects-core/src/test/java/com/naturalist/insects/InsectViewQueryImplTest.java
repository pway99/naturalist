package com.naturalist.insects;

import com.naturalist.catalog.DisplayName;
import com.naturalist.clades.CladeName;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.observation.OrganismImage;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.extension.RegisterExtension;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InsectViewQueryImplTest {

    private static final NaturalistName FLORA = NaturalistName.of("flora-mendez");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectViewQuery views;
    @Wired
    InsectQuery insectQuery;
    @Wired
    InsectCommand insectCommand;

    InsectRankName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

    @Test
    void rankPage_noViewer_carriesTheSameInsectAsGetByName() {
        InsectViews.RankPage page = views.rankPage(species, null).orElseThrow();

        assertThat(page.insect()).isEqualTo(insectQuery.getByName(species).orElseThrow());
        assertThat(page.viewer()).isEqualTo(InsectViews.Viewer.anonymous());
    }

    @Test
    void rankPage_viewerWithoutObservations() {
        InsectViews.RankPage page = views.rankPage(species, FLORA).orElseThrow();

        assertThat(page.viewer().collected()).isFalse();
        assertThat(page.viewer().ownImages().stream().toList()).isEmpty();
        assertThat(page.viewer().ownObservationByImage()).isEmpty();
        assertThat(page.insect().observations().stream().toList())
                .isEqualTo(insectQuery.getByName(species).orElseThrow().observations().stream().toList());
    }

    @Test
    void rankPage_viewerWithPhotoObservation() {
        InsectObservationId observationId = observed(species, "on the pipevine");
        insectCommand.images().insert(new OrganismImage<>(InsectImageId.create(), species, Instant.now(),
                PhotoId.create(), observationId));

        InsectViews.RankPage page = views.rankPage(species, FLORA).orElseThrow();

        InsectViews.Viewer viewer = page.viewer();
        assertThat(viewer.collected()).isTrue();
        assertThat(viewer.ownImages().stream().toList()).hasSize(1);
        OrganismImage<InsectImageId, InsectObservationId, InsectRankName> image = viewer.ownImages().stream().findFirst().orElseThrow();
        assertThat(viewer.ownObservationByImage()).containsOnlyKeys(image.id());
        assertThat(viewer.ownObservationByImage().get(image.id()).observedBy()).isEqualTo(FLORA);
        assertThat(viewer.ownObservationByImage().get(image.id()).id()).isEqualTo(image.observationId());
        assertThat(page.insect().observations().stream().toList()).contains(image);
        assertThatThrownBy(() -> viewer.ownObservationByImage().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThat(views.rankPage(species, NaturalistName.of("someone-else")).orElseThrow().viewer().collected()).isFalse();
    }

    @Test
    void rankPage_unknownName_isEmpty() {
        assertThat(views.rankPage(TestInsectsIdentifiers.InsectSpecies.NotFound.name, FLORA)).isEmpty();
    }

    @Test
    void rankPage_rejectsNullName() {
        assertThatThrownBy(() -> views.rankPage(null, FLORA)).isInstanceOf(InvariantViolationException.class);
    }

    private void sighting(InsectSpeciesName name) {
        observed(name, null);
    }

    /** Flora's observation of {@code subject}, as an identification or the old species page wrote one. */
    private InsectObservationId observed(InsectRankName subject, String notes) {
        InsectObservationId id = InsectObservationId.create();
        insectCommand.observations().insert(new OrganismObservation<>(id, FLORA, subject, Instant.now(), notes, null,
                null, null));
        return id;
    }

    @Test
    void speciesView_anonymous_wordsTheSpeciesForTheCard() {
        InsectSpeciesView view = views.speciesView(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name, null)
                .orElseThrow();

        assertThat(view.id()).isEqualTo("insects/battus-philenor");
        assertThat(view.trees().ranks()).extracting(InsectRankStep::rank)
                .endsWith("Class", "Order", "Family", "Genus", "Species");
        assertThat(view.trees().ranks().getLast().label()).isEqualTo("Battus philenor");
        assertThat(view.trees().ranks().getLast().slug()).isEqualTo("battus-philenor");
        assertThat(view.trees().ranks()).filteredOn(InsectRankStep::catalogueRoot)
                .extracting(InsectRankStep::label).containsExactly("Insecta");
        assertThat(view.trees().ranks()).filteredOn(InsectRankStep::genusOrBelow)
                .extracting(InsectRankStep::label).containsExactly("Battus", "Battus philenor");
        assertThat(view.scientificName()).isEqualTo(ScientificName.of("Battus philenor"));
        assertThat(view.kindLabel()).isEqualTo("Insect");
        assertThat(view.guilds()).containsExactly("Keystone");
        assertThat(view.beneficial()).isTrue();
        assertThat(view.stages()).extracting(InsectCardStage::kind).containsExactly("egg", "larva", "pupa", "adult");
        assertThat(view.nectarSources()).extracting(InsectCardLink::id).contains("plants/raphanus-sativus");
        assertThat(view.broods()).isNotNull();
        assertThat(view.broods().pattern()).isEqualTo("Indeterminate");
        assertThat(view.photoCount()).isEqualTo(view.photos().size());
        assertThat(view.photos()).noneMatch(InsectCardPhoto::yours);
        assertThat(view.viewer()).isEqualTo(new InsectCardViewer(false, null));
    }

    @Test
    void speciesView_signedInWithoutObservations_saysNotCollected() {
        InsectSpeciesView view = views.speciesView(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name, FLORA)
                .orElseThrow();

        assertThat(view.viewer()).isEqualTo(new InsectCardViewer(true, false));
    }

    @Test
    void speciesView_viewersOwnPhoto_comesFirstAndIsMarked() {
        InsectObservationId observationId = observed(species, "on the pipevine");
        PhotoId photo = PhotoId.create();
        insectCommand.images().insert(new OrganismImage<>(InsectImageId.create(), species, Instant.parse("2020-01-01T00:00:00Z"),
                photo, observationId));

        InsectSpeciesView view = views.speciesView(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name, FLORA)
                .orElseThrow();

        assertThat(view.photos().getFirst().photo()).isEqualTo(photo);
        assertThat(view.photos().getFirst().yours()).isTrue();
        assertThat(view.photos().getFirst().observedOn()).isNotNull();
        assertThat(view.photos()).filteredOn(InsectCardPhoto::yours).hasSize(1);
        assertThat(view.viewer()).isEqualTo(new InsectCardViewer(true, true));
        assertThat(views.speciesView(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name, null).orElseThrow()
                .photos()).noneMatch(InsectCardPhoto::yours);
    }

    @Test
    void speciesView_unknownSpecies_isEmpty() {
        assertThat(views.speciesView(InsectSpeciesName.of("no-such-insect"), null)).isEmpty();
    }

    @Test
    void speciesView_nullSpecies_isRefused() {
        assertThatThrownBy(() -> views.speciesView(null, FLORA)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void speciesCards_firstPage_carriesLabelsRoleAndImages() {
        InsectViews.SpeciesCard card = views.speciesCards(PageRequest.first(100), null).content().stream()
                .filter(c -> c.species().name().equals(species)).findFirst().orElseThrow();

        assertThat(card.collected()).isFalse();
        assertThat(card.genus()).isNotNull();
        assertThat(card.binomial()).isEqualTo(card.species().binomial(card.genus()));
        assertThat(card.displayName()).isEqualTo(card.species().displayName(card.genus()));
        assertThat(card.genusLabel()).isEqualTo(NamedValues.value(card.genus().genus()));
        assertThat(card.familyLabel()).isNotEqualTo("\u2014");
        assertThat(card.role()).isNotNull();
        assertThat(card.images().stream().toList()).isNotEmpty();
    }

    @Test
    void speciesCards_withoutCommonName_displaysTheBinomialNotTheSlug() {
        InsectViews.SpeciesCard card = views.speciesCards(PageRequest.first(100), null).content().stream()
                .filter(c -> c.species().name().equals(TestInsectsIdentifiers.InsectSpecies.DrosophilaFunebris.name))
                .findFirst().orElseThrow();

        assertThat(card.species().commonNames()).isEmpty();
        assertThat(card.genus()).isNotNull();
        assertThat(card.displayName()).isEqualTo(card.binomial()).isNotEqualTo(NamedValues.value(card.species().name()));
    }

    @Test
    void speciesCards_emptyPage_isEmpty() {
        assertThat(views.speciesCards(PageRequest.of(999, 25), FLORA).content()).isEmpty();
    }

    @Test
    void speciesCards_withViewer_marksCollected() {
        sighting(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        Page<InsectViews.SpeciesCard> page = views.speciesCards(PageRequest.first(100), FLORA);

        assertThat(page.content()).filteredOn(InsectViews.SpeciesCard::collected)
                .extracting(c -> c.species().name()).containsExactly(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);
        assertThat(page.content()).hasSizeGreaterThan(1);
    }

    @Test
    void collectedBy_returnsOnlyObservedSpecies() {
        sighting(TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name);
        sighting(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        Page<InsectViews.SpeciesCard> page = views.collectedBy(FLORA, Set.of(), PageRequest.first(10));

        assertThat(page.content()).extracting(c -> c.species().name())
                .containsExactly(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name, TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name);
        assertThat(page.content()).allMatch(InsectViews.SpeciesCard::collected);
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    void collectedBy_countsSpeciesRecordedElsewhere_onceEach() {
        sighting(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        // one species only in the journal, one in both: each is one card
        Page<InsectViews.SpeciesCard> page = views.collectedBy(FLORA, Set.of(
                TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name,
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name), PageRequest.first(10));

        assertThat(page.content()).extracting(c -> c.species().name())
                .containsExactly(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name, TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name);
        assertThat(page.content()).allMatch(InsectViews.SpeciesCard::collected);
    }

    @Test
    void collectedBy_rejectsNullRecordedElsewhere() {
        assertThatThrownBy(() -> views.collectedBy(FLORA, null, PageRequest.first(10)))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void collectedBy_pagesOverTheCollection() {
        sighting(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);
        sighting(TestInsectsIdentifiers.InsectSpecies.ColiasEurytheme.name);
        sighting(TestInsectsIdentifiers.InsectSpecies.HippodamiaConvergens.name);

        Page<InsectViews.SpeciesCard> first = views.collectedBy(FLORA, Set.of(), PageRequest.of(0, 2, 2));
        Page<InsectViews.SpeciesCard> second = views.collectedBy(FLORA, Set.of(), PageRequest.of(1, 2, 2));

        assertThat(first.content()).hasSize(2);
        assertThat(first.pagesAheadKnown()).isEqualTo(1);
        assertThat(first.moreBeyondLookahead()).isFalse();
        assertThat(second.content()).hasSize(1);
        assertThat(second.hasNext()).isFalse();
        assertThat(second.pageNumber()).isEqualTo(1);
    }

    @Test
    void collectedBy_viewerWithNoObservations_isAnEmptyLastPage() {
        Page<InsectViews.SpeciesCard> page = views.collectedBy(FLORA, Set.of(), PageRequest.first(10));

        assertThat(page.content()).isEmpty();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    void collectedBy_hugePageNumber_isEmptyNotAnOverflow() {
        sighting(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        Page<InsectViews.SpeciesCard> page = views.collectedBy(FLORA, Set.of(), PageRequest.of(100_000_000, 25));

        assertThat(page.content()).isEmpty();
        assertThat(page.hasNext()).isFalse();
    }

    @Test
    void speciesCards_rejectsNullRequest() {
        assertThatThrownBy(() -> views.speciesCards(null, FLORA)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void orderCards_rejectsNullRequest() {
        assertThatThrownBy(() -> views.orderCards(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void familyCards_carryOrderLabelAndSubtreeImages() {
        Page<InsectViews.RankCard> page = views.familyCards(PageRequest.first(100));
        assertThat(page.content()).isNotEmpty();
        Map<InsectFamilyName, InsectFamilyInfo> families = insectQuery.families()
                .findByNameSet(page.content().stream().map(c -> (InsectFamilyName) c.name()).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(InsectFamilyInfo::name, Function.identity()));
        Map<InsectOrderName, InsectOrderInfo> orders = insectQuery.orders()
                .findByNameSet(families.values().stream().map(InsectFamilyInfo::orderName).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(InsectOrderInfo::name, Function.identity()));
        for (InsectViews.RankCard card : page.content()) {
            InsectFamilyInfo family = families.get((InsectFamilyName) card.name());
            assertThat(card.displayName()).isEqualTo(DisplayName.of(family.displayName()));
            assertThat(card.scientificName()).isEqualTo(ScientificName.of(NamedValues.value(family.family())));
            assertThat(card.parentName()).isEqualTo(family.orderName());
            assertThat(card.parentLabel()).isEqualTo(NamedValues.value(orders.get(family.orderName()).order()));
        }
        assertThat(page.content()).anyMatch(c -> !c.images().stream().toList().isEmpty());
    }

    @Test
    void familyCards_emptyPage_isEmpty() {
        assertThat(views.familyCards(PageRequest.of(999, 25)).content()).isEmpty();
    }

    @Test
    void genusCards_carryFamilyLabel() {
        Page<InsectViews.RankCard> page = views.genusCards(PageRequest.first(100));
        assertThat(page.content()).isNotEmpty();
        Map<InsectGenusName, InsectGenusInfo> genera = insectQuery.genera()
                .findByNameSet(page.content().stream().map(c -> (InsectGenusName) c.name()).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(InsectGenusInfo::name, Function.identity()));
        Map<InsectFamilyName, InsectFamilyInfo> families = insectQuery.families()
                .findByNameSet(genera.values().stream().map(InsectGenusInfo::familyName).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(InsectFamilyInfo::name, Function.identity()));
        for (InsectViews.RankCard card : page.content()) {
            InsectGenusInfo genus = genera.get((InsectGenusName) card.name());
            assertThat(card.displayName()).isEqualTo(DisplayName.of(genus.displayName()));
            assertThat(card.scientificName()).isEqualTo(ScientificName.of(NamedValues.value(genus.genus())));
            assertThat(card.parentName()).isEqualTo(genus.familyName());
            assertThat(card.parentLabel()).isEqualTo(NamedValues.value(families.get(genus.familyName()).family()));
        }
    }

    @Test
    void orderCards_haveNoParent() {
        Page<InsectViews.RankCard> page = views.orderCards(PageRequest.first(100));
        assertThat(page.content()).isNotEmpty();
        Map<InsectOrderName, InsectOrderInfo> orders = insectQuery.orders()
                .findByNameSet(page.content().stream().map(c -> (InsectOrderName) c.name()).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(InsectOrderInfo::name, Function.identity()));
        for (InsectViews.RankCard card : page.content()) {
            InsectOrderInfo order = orders.get((InsectOrderName) card.name());
            assertThat(card.displayName()).isEqualTo(DisplayName.of(order.displayName()));
            assertThat(card.scientificName()).isEqualTo(ScientificName.of(NamedValues.value(order.order())));
            assertThat(card.parentName()).isNull();
            assertThat(card.parentLabel()).isNull();
        }
        assertThat(page.content()).anyMatch(c -> !c.images().stream().toList().isEmpty());
    }

    @Test
    void speciesView_treesAnchorOnTheSpeciesOwnClade() {
        InsectTrees trees = views.speciesView(TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name, null)
                .orElseThrow().trees();

        assertThat(trees.clades().getFirst().label()).isEqualTo("Eukaryota");
        assertThat(trees.clades().getLast().clade()).isEqualTo(CladeName.of("troidini"));
        assertThat(trees.clades()).extracting(InsectCladeStep::clade).contains(CladeName.of("insecta"));
        assertThat(trees.lineage().getFirst().label()).isEqualTo("Eukaryota");
        assertThat(trees.gap()).isNull();
    }

    @Test
    void ordersView_wordsEachOrderForTheScreen() {
        InsectOrdersView view = views.ordersView(PageRequest.first(100));

        assertThat(view.pageNumber()).isZero();
        assertThat(view.hasMore()).isFalse();
        assertThat(view.orders()).extracting(InsectOrderCard::slug).contains(InsectOrderName.of("lepidoptera"),
                InsectOrderName.of("hemiptera"), InsectOrderName.of("odonata"));
        InsectOrderCard lepidoptera = order(view, "lepidoptera");
        assertThat(lepidoptera.id()).isEqualTo("insects/lepidoptera");
        assertThat(lepidoptera.commonName()).isEqualTo(CommonName.of("butterflies and moths"));
        assertThat(lepidoptera.scientificName()).isEqualTo(ScientificName.of("Lepidoptera"));
        assertThat(lepidoptera.growth()).isEqualTo(new InsectOrderGrowth("complete", "Four stages",
                List.of("egg", "larva", "pupa", "adult")));
        assertThat(lepidoptera.photo()).isNotNull();
        assertThat(order(view, "hemiptera").growth().kind()).isEqualTo("gradual");
        assertThat(order(view, "hemiptera").growth().stages()).containsExactly("egg", "nymph", "adult");
        InsectOrderCard odonata = order(view, "odonata");
        assertThat(odonata.commonName()).isNull();
        assertThat(odonata.growth()).isNull();
    }

    @Test
    void ordersView_treesRunDownToInsecta() {
        InsectTrees trees = views.ordersView(PageRequest.first(100)).trees();

        assertThat(trees.lineage().getFirst().label()).isEqualTo("Eukaryota");
        assertThat(trees.lineage().getLast().clade()).isEqualTo(CladeName.of("insecta"));
        assertThat(trees.lineage()).anyMatch(step -> step.rank() == null);
        assertThat(trees.clades()).extracting(InsectCladeStep::label)
                .startsWith("Eukaryota").endsWith("Insecta");
        assertThat(trees.clades().getLast().narrower()).isNotEmpty();
        InsectRankStep insecta = trees.ranks().getLast();
        assertThat(insecta.rank()).isEqualTo("Class");
        assertThat(insecta.label()).isEqualTo("Insecta");
        assertThat(insecta.clade()).isEqualTo(CladeName.of("insecta"));
        assertThat(insecta.peers()).extracting(InsectRankPeer::catalogue).contains("arachnida");
        assertThat(trees.ranks()).extracting(InsectRankStep::slug).containsOnlyNulls();
        assertThat(trees.ranks()).filteredOn(InsectRankStep::catalogueRoot)
                .extracting(InsectRankStep::label).containsExactly("Insecta");
        assertThat(trees.ranks()).noneMatch(InsectRankStep::genusOrBelow);
        assertThat(trees.gap()).isNull();
    }

    @Test
    void ordersView_pages() {
        InsectOrdersView first = views.ordersView(PageRequest.first(2));
        InsectOrdersView second = views.ordersView(PageRequest.of(1, 2, PageRequest.DEFAULT_LOOKAHEAD));

        assertThat(first.orders()).hasSize(2);
        assertThat(first.hasMore()).isTrue();
        assertThat(second.pageNumber()).isEqualTo(1);
        assertThat(second.orders()).doesNotContainAnyElementsOf(first.orders());
    }

    @Test
    void ordersView_rejectsNullRequest() {
        assertThatThrownBy(() -> views.ordersView(null)).isInstanceOf(InvariantViolationException.class);
    }

    private static InsectOrderCard order(InsectOrdersView view, String slug) {
        return view.orders().stream().filter(card -> card.slug().equals(InsectOrderName.of(slug))).findFirst().orElseThrow();
    }
}
