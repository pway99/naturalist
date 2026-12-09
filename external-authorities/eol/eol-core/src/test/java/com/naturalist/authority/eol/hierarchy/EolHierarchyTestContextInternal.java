package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolHierarchyPublicationsMock;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

import java.time.Clock;

/**
 * The test context of {@code com.naturalist.authority.eol.hierarchy}. The graph builds the package's
 * {@code @DomainService} implementations and {@code @MockDomainService} repository mocks by reflection. This
 * context provides only what production takes from outside the package:
 *
 * <ul>
 *   <li>{@link EolHierarchyPublications}: the fixture feed {@link EolHierarchyPublicationsMock}, so no graph ever
 *       asks Zenodo. A test of the watch's verdicts builds {@code ReleaseWatch} with a feed of its own.</li>
 *   <li>{@link Clock}: an outside-world port, the UTC system clock.</li>
 * </ul>
 */
public class EolHierarchyTestContextInternal extends TestContext {
    public EolHierarchyTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(EolHierarchyPublications.class, g -> new EolHierarchyPublicationsMock());
        p.provide(Clock.class, g -> Clock.systemUTC());
    }
}
