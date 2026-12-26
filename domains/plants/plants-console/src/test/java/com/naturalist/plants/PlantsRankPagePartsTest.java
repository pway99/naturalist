package com.naturalist.plants;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.taxonomy.TaxonomicSpecies;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A species or genus page whose lineage is broken renders without it and names the malformed ancestor, so that
 * someone reading the page can correct it; a page whose own record is invalid is still answered as not found.
 */
class PlantsRankPagePartsTest {

    private static final PlantSpeciesName PIPEVINE = PlantSpeciesName.of("aristolochia-californica");
    private static final PlantGenusName ARISTOLOCHIA = PlantGenusName.of("aristolochia");

    @RegisterExtension
    static final NaturalistTestExtension database = PlantsControllerTestConfig.DATABASE;

    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final ExtendedModelMap model = new ExtendedModelMap();

    @Test
    void species_ofAGenusWithAMalformedFamily_showsTheMalformedName() {
        String view = controller(PlantsRankPagePartsTest::withMalformedFamily)
                .detail(PIPEVINE, 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/detail");
        assertThat(model.getAttribute("unshownParts")).asList().containsExactly("lineage (Family \u2014 Not A Slug)");
    }

    @Test
    void genus_ofAFamilyWithAMalformedOrder_showsTheMalformedName() {
        String view = controller(plant -> {
            PlantFamily f = plant.family().family();
            return plant.withFamily(PlantTaxonView.FamilyView.of(new PlantFamily(f.name(), PlantOrderName.of("Not A Slug"),
                    f.family(), f.description(), f.commonNames(), f.eolPage()))).withOrder(null);
        }).genusDetail(ARISTOLOCHIA, null, 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/genera/detail");
        assertThat(model.getAttribute("unshownParts")).asList().containsExactly("lineage (Order \u2014 Not A Slug)");
    }

    @Test
    void species_withItsWholeLineage_hasNothingUnshown() {
        String view = controller(UnaryOperator.identity())
                .detail(PIPEVINE, 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/detail");
        assertThat(model.getAttribute("unshownParts")).asList().isEmpty();
    }

    /** The page checks only the rules it needs; an optional part a plant does not have is no reason to refuse it. */
    @Test
    void species_withoutAnEcologicalRole_isShownWhole() {
        String view = controller(plant -> plant.withRole(null))
                .detail(PIPEVINE, 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/detail");
        assertThat(model.getAttribute("unshownParts")).asList().isEmpty();
    }

    @Test
    void genus_whoseOwnFamilyIsMalformed_isNotFound() {
        String view = controller(PlantsRankPagePartsTest::withMalformedFamily)
                .genusDetail(ARISTOLOCHIA, null, 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/not-found");
        assertThat(response.getStatus()).isEqualTo(404);
    }

    /** What the factory answers for a malformed family: the genus as stored, and no rank above it. */
    private static Plant withMalformedFamily(Plant plant) {
        PlantGenus g = plant.genus().genus();
        return plant.withGenus(PlantTaxonView.GenusView.of(new PlantGenus(g.name(), PlantFamilyName.of("Not A Slug"),
                g.family(), g.genus(), g.description(), g.commonNames(), g.eolPage()))).withFamily(null).withOrder(null);
    }

    private static PlantsController controller(UnaryOperator<Plant> spoil) {
        PlantsTestContext plants = PlantsTestContext.create(database);
        PlantQuery real = plants.plantQuery();
        PlantQuery spoiled = (PlantQuery) Proxy.newProxyInstance(PlantQuery.class.getClassLoader(),
                new Class<?>[]{PlantQuery.class}, (proxy, method, args) -> {
                    Object answer;
                    try {
                        answer = method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                    return switch (method.getName()) {
                        case "getByName" -> ((Optional<?>) answer).map(Plant.class::cast).map(spoil);
                        case "findByName" -> ((Optional<?>) answer).map(PlantMatch.class::cast)
                                .map(m -> new PlantMatch(m.asked(), m.found(), spoil.apply(m.plant())));
                        default -> answer;
                    };
                });
        return new PlantsController(spoiled, plants.cultivarQuery(), plants.seedLineageQuery(),
                plants.plantProgramQuery(), plants.phytochemicalConstituentQuery(),
                CladesTestContext.create(database).treeOfLifeQuery(), PlantsControllerTestConfig.RECORDED_JOURNAL,
                PlantsControllerTestConfig.IDENTIFICATION.rankPhotoQuery());
    }

    @Test
    void order_withAnInvalidChild_leavesThatChildOut() {
        String view = controller(PlantsRankPagePartsTest::withAnUndescribedChild)
                .orderDetail(PlantOrderName.of("piperales"), 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/orders/detail");
        assertOnlyTheUndescribedChildIsMissing();
    }

    @Test
    void family_withAnInvalidChild_leavesThatChildOut() {
        String view = controller(PlantsRankPagePartsTest::withAnUndescribedChild)
                .familyDetail(PlantFamilyName.of("aristolochiaceae"), 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/families/detail");
        assertOnlyTheUndescribedChildIsMissing();
    }

    @Test
    void genus_withAnInvalidChild_leavesThatChildOut_andKeepsItsLineage() {
        String view = controller(PlantsRankPagePartsTest::withAnUndescribedChild)
                .genusDetail(ARISTOLOCHIA, null, 0, new MockHttpServletRequest(), response, model);

        assertThat(view).isEqualTo("plants/genera/detail");
        assertOnlyTheUndescribedChildIsMissing();
        assertThat(model.getAttribute("unshownParts")).asList().isEmpty();
    }

    private void assertOnlyTheUndescribedChildIsMissing() {
        assertThat(model.getAttribute("children")).asList().isNotEmpty()
                .noneMatch(child -> ((PlantTaxonView) child).name().equals(UNDESCRIBED));
    }

    private static final PlantSpeciesName UNDESCRIBED = PlantSpeciesName.of("aristolochia-undescribed");

    /** The plant with one more child, whose stored record has no description. */
    private static Plant withAnUndescribedChild(Plant plant) {
        List<PlantTaxonView> children = new ArrayList<>(plant.children());
        children.add(PlantTaxonView.SpeciesView.of(new PlantSpecies(UNDESCRIBED, ARISTOLOCHIA,
                TaxonomicSpecies.of("undescribed"), null, GrowthHabit.VINE, LifeCycle.PERENNIAL, Set.of(), Set.of(),
                null)));
        return plant.withChildren(children);
    }
}
