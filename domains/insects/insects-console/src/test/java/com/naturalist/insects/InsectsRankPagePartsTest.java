package com.naturalist.insects;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.insects.lifestage.InsectLifeStageEntityCollections;
import com.naturalist.ddd.NamedValues;
import com.naturalist.library.LibraryTestContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A rank page degrades part by part: the real page from the test graph with one part spoiled renders without that
 * part, and only an entry rank that is missing or invalid is answered as not found.
 */
class InsectsRankPagePartsTest {

    @RegisterExtension
    static final NaturalistTestExtension database = InsectsControllerTestConfig.DATABASE;

    private static final String CURRENT_NATURALIST = "naturalist.currentNaturalistName";

    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final ExtendedModelMap model = new ExtendedModelMap();

    @Test
    void family_withAnAncestorOfAnotherLineage_rendersWithoutTheLineage() {
        InsectFamilyInfo family = database.getNamed(InsectFamilyTestEntitySource.class).entityStream().findFirst().orElseThrow();
        InsectOrderInfo otherOrder = database.getNamed(InsectOrderTestEntitySource.class).entityStream()
                .filter(o -> !o.name().equals(family.orderName())).findFirst().orElseThrow();

        String view = controller(page -> new InsectViews.RankPage(page.insect().withOrder(InsectOrder.of(otherOrder)), page.viewer()))
                .familyDetail(family.name(), null, 0, request(), response, model);

        assertThat(view).isEqualTo("insects/family");
        assertThat(unshown()).containsExactly("lineage");
        assertThat(model.getAttribute("breadcrumb").toString()).doesNotContain(NamedValues.value(otherOrder.name()));
    }

    /** The name is on the page, so that someone reading it can correct it. */
    @Test
    void species_ofAGenusWithAMalformedFamily_showsTheMalformedName() {
        InsectSpeciesName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

        String view = controller(page -> {
            InsectGenusInfo g = page.insect().genus().info();
            InsectGenusInfo spoiled = new InsectGenusInfo(g.name(), InsectFamilyName.of("Not A Slug"), g.genus(),
                    g.description(), g.commonNames(), g.placedIn(), g.eolPage());
            return new InsectViews.RankPage(page.insect().withGenus(InsectGenus.of(spoiled))
                    .withFamily(null).withOrder(null), page.viewer());
        }).detail(species, null, 0, request(), response, model);

        assertThat(view).isEqualTo("insects/detail");
        assertThat(unshown()).containsExactly("lineage (Family \u2014 Not A Slug)");
    }

    @Test
    void order_withChildrenThatCannotBeRead_rendersWithoutThem() {
        InsectOrderInfo order = database.getNamed(InsectOrderTestEntitySource.class).entityStream().findFirst().orElseThrow();

        String view = controller(page -> new InsectViews.RankPage(page.insect().withChildren(null), page.viewer()))
                .orderDetail(order.name(), null, 0, request(), response, model);

        assertThat(view).isEqualTo("insects/order");
        assertThat(unshown()).containsExactly("families");
        assertThat(shownPage().insect().children()).isEmpty();
    }

    @Test
    void species_withAnInvalidViewer_rendersAnUnansweredViewer() {
        InsectSpeciesName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

        String view = controller(page -> new InsectViews.RankPage(page.insect(),
                new InsectViews.Viewer(true, InsectEntityCollections.ImageCollection.empty(), Map.of(), null)))
                .detail(species, null, 0, request(), response, model);

        assertThat(view).isEqualTo("insects/detail");
        assertThat(unshown()).isEmpty();
        assertThat(shownPage().viewer()).isEqualTo(InsectViews.Viewer.unanswered());
    }

    /** Battus philenor's defence protects all four stages, so life stages without their chemistry roles break the rule. */
    @Test
    void species_withStagesThatDisagreeWithItsDefence_rendersWithoutTheLifeStages() {
        InsectSpeciesName species = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

        String view = controller(page -> new InsectViews.RankPage(
                page.insect().withLifeStages(InsectLifeStageEntityCollections.LifeStageCollection.empty()), page.viewer()))
                .detail(species, null, 0, request(), response, model);

        assertThat(view).isEqualTo("insects/detail");
        assertThat(unshown()).containsExactly("life stages");
        assertThat(shownPage().insect().lifeStages().stream()).isEmpty();
    }

    @Test
    void genus_withoutItsGenus_isNotFound() {
        InsectGenusInfo genus = database.getNamed(InsectGenusTestEntitySource.class).entityStream().findFirst().orElseThrow();

        String view = controller(page -> new InsectViews.RankPage(page.insect().withGenus(null), page.viewer()))
                .genusDetail(genus.name(), null, 0, request(), response, model);

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(view).isNotEqualTo("insects/genus");
        assertThat(database.counts().violations("InsectsController.genusPage.hasGenus")).hasSize(1);
    }

    @SuppressWarnings("unchecked")
    private List<String> unshown() {
        return (List<String>) model.getAttribute("unshownParts");
    }

    private InsectViews.RankPage shownPage() {
        return (InsectViews.RankPage) model.getAttribute("page");
    }

    private static MockHttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setAttribute(CURRENT_NATURALIST, "patrick-way");
        return request;
    }

    /** The controller over the test graph, with every rank page passed through {@code spoil} on its way out. */
    @SuppressWarnings("unchecked")
    private static InsectsController controller(UnaryOperator<InsectViews.RankPage> spoil) {
        InsectViewQuery real = InsectsControllerTestConfig.INSECTS.insectViewQuery();
        InsectViewQuery spoiled = (InsectViewQuery) Proxy.newProxyInstance(InsectViewQuery.class.getClassLoader(),
                new Class<?>[]{InsectViewQuery.class}, (proxy, method, args) -> {
                    Object answer;
                    try {
                        answer = method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                    if (method.getName().equals("rankPage")) {
                        return ((Optional<InsectViews.RankPage>) answer).map(spoil);
                    }
                    return answer;
                });
        LibraryTestContext library = LibraryTestContext.create(database);
        CladesTestContext clades = CladesTestContext.create(database);
        return new InsectsController(InsectsControllerTestConfig.INSECTS.insectQuery(), spoiled,
                InsectsControllerTestConfig.INSECTS.insectCommand(), clades.treeOfLifeQuery(), library.glossaryTermQuery(),
                InsectsControllerTestConfig.RECORDED_JOURNAL,
                InsectsControllerTestConfig.IDENTIFICATION.rankPhotoQuery());
    }

    @Test
    void genus_thatBreaksItsRules_isNotFoundAndCounted() {
        InsectGenusInfo genus = database.getNamed(InsectGenusTestEntitySource.class).entityStream().findFirst().orElseThrow();

        String view = controller(page -> new InsectViews.RankPage(
                page.insect().withGenus(InsectGenus.of(genus.withDescription(null))), page.viewer()))
                .genusDetail(genus.name(), null, 0, request(), response, model);

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(view).isEqualTo("insects/not-found");
        assertThat(database.counts().violations("InsectsController.genusPage.insect.genus.info.description")).hasSize(1);
    }

    @Test
    void order_ofAPageWithoutItsInsect_isNotFoundAndCounted() {
        InsectOrderInfo order = database.getNamed(InsectOrderTestEntitySource.class).entityStream().findFirst().orElseThrow();

        String view = controller(page -> new InsectViews.RankPage(null, page.viewer()))
                .orderDetail(order.name(), null, 0, request(), response, model);

        assertThat(response.getStatus()).isEqualTo(404);
        assertThat(view).isEqualTo("insects/not-found");
        assertThat(database.counts().violations("InsectsController.orderPage.insect")).hasSize(1);
    }
}
