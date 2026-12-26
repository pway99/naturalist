package com.naturalist.arachnids;

import com.naturalist.clades.CladesTestContext;
import com.naturalist.arachnids.ArachnidEntityCollections.ImageCollection;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.observation.OrganismImage;
import com.naturalist.test.context.TestGraph;
import com.naturalist.test.observability.ObserverCount;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.ui.ExtendedModelMap;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** A rank page shows the valid photos the store holds and leaves out an invalid one, counted to fix. */
class ArachnidsImagesOfTest {

    @RegisterExtension
    static final NaturalistTestExtension database = ArachnidsControllerTestConfig.DATABASE;

    @Test
    void speciesPage_leavesOutAnInvalidStoredImageAndCountsIt() {
        ArachnidQuery real = TestGraph.create(database).get(ArachnidQuery.class);
        ArachnidSpeciesName species = TestArachnidsIdentifiers.Species.MisumessusOblongus.name;
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> stored =
                real.images().forParentName(species).stream().toList();
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> valid = stored.getFirst();
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> invalid = new OrganismImage<>(
                valid.id(), valid.parentName(), valid.dateAdded(), null, valid.observationId());
        List<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>> withInvalid =
                new ArrayList<>(stored);
        withInvalid.add(invalid);
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller(real, ImageCollection.of(withInvalid))
                .speciesDetail(species, 0, new MockHttpServletRequest(), new MockHttpServletResponse(), model);

        assertThat(view).isEqualTo("arachnids/detail");
        assertThat(model.getAttribute("images")).isEqualTo(stored);
        assertThat(database.counts().violationsUnder("ArachnidsController.imagesOf.image"))
                .isNotEmpty()
                .extracting(ObserverCount::level)
                .containsOnly("warn");
    }

    /** The controller over the test graph, its image reads answering {@code images}. */
    private static ArachnidsController controller(ArachnidQuery real, ImageCollection images) {
        ArachnidQuery.ImageQuery imageQuery = (ArachnidQuery.ImageQuery) Proxy.newProxyInstance(
                ArachnidQuery.ImageQuery.class.getClassLoader(), new Class<?>[]{ArachnidQuery.ImageQuery.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("forParentName")) {
                        return images;
                    }
                    throw new UnsupportedOperationException(method.getName());
                });
        ArachnidQuery spoiled = (ArachnidQuery) Proxy.newProxyInstance(ArachnidQuery.class.getClassLoader(),
                new Class<?>[]{ArachnidQuery.class}, (proxy, method, args) -> {
                    if (method.getName().equals("images")) {
                        return imageQuery;
                    }
                    try {
                        return method.invoke(real, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        CladesTestContext clades = CladesTestContext.create(database);
        return new ArachnidsController(spoiled, clades.treeOfLifeQuery(),
                ArachnidsControllerTestConfig.RECORDED_JOURNAL,
                ArachnidsControllerTestConfig.IDENTIFICATION.rankPhotoQuery());
    }
}
