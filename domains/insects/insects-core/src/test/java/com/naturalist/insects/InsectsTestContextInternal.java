package com.naturalist.insects;

import com.naturalist.featuresearch.FeatureCorpus;
import com.naturalist.featuresearch.FeatureSearch;
import com.naturalist.featuresearch.InMemoryFeatureSearch;
import com.naturalist.insects.lifestage.InsectLifeStageQuery;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.observation.ImageStore;
import com.naturalist.observation.filesystem.FilesystemImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.TestDirectories;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

import java.io.IOException;
import java.io.UncheckedIOException;

/**
 * The test context of {@code com.naturalist.insects}. The graph builds the package's
 * {@code @DomainService} implementations and {@code @MockDomainService} repository mocks by reflection;
 * this context provides the outside-world ports the photo path needs, a store over a temporary directory and
 * no-op resilience, plus the feature search the console composition root wires over {@link InsectQuery}.
 * It also provides {@link InsectFactory}, which is no {@code @DomainService} (production builds it
 * inside {@link InsectQueryImpl}), from the same queries the graph builds.
 * Library classes come from library's own context; life-stage classes from
 * {@link com.naturalist.insects.lifestage.InsectLifeStageTestContextInternal}.
 */
public class InsectsTestContextInternal extends TestContext {

    public InsectsTestContextInternal() {
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    protected void provisions(Provisions p) {
        p.provide(ImageStore.class, g -> tempImageStore());
        p.provide(Resilience.class, g -> Resilience.noOp());
        p.provide((Class) FeatureSearch.class, g -> new InMemoryFeatureSearch<>(() -> g.get(InsectQuery.class)
                .features().corpus().map(f -> new FeatureCorpus.Indexed<>(f.id(), f.value()))));
        p.provide(InsectFactory.class, g -> new InsectFactory(
                g.get(InsectQuery.SpeciesQuery.class), g.get(InsectQuery.ImageQuery.class),
                g.get(InsectQuery.GenusQuery.class), g.get(InsectQuery.FamilyQuery.class),
                g.get(InsectQuery.OrderQuery.class), g.get(InsectLifeStageQuery.class),
                g.get(InsectCitationQueryImpl.class), g.get(InsectFeatureQueryImpl.class),
                g.get(InsectQuery.FunctionalRoleQuery.class), g.get(InsectLifeStages.class)));
    }

    private static ImageStore tempImageStore() {
        try {
            return new FilesystemImageStore(TestDirectories.create("insects-images"), Resilience.noOp());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
