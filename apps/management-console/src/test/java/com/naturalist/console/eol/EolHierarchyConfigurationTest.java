package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolHierarchyPublicationsMock;
import com.naturalist.authority.eol.ZenodoHierarchyPublications;
import com.naturalist.authority.eol.hierarchy.EolHierarchyPublications;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** The release feed is chosen by property; the fixture is a standing WARN violation. No Spring context. */
class EolHierarchyConfigurationTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final EolHierarchyConfiguration configuration = new EolHierarchyConfiguration();

    @Test
    void zenodo_wiresTheZenodoAdapter() {
        EolHierarchyPublications feed = configuration.eolHierarchyPublications(
                new EolReleaseFeedProperties("zenodo"), Resilience.noOp());

        assertThat(feed).isInstanceOf(ZenodoHierarchyPublications.class);
        assertThat(counts.violations("EolHierarchyConfiguration.eolHierarchyPublications.releaseFeed")).isEmpty();
    }

    @Test
    void fixture_wiresTheFixtureFeed_andIsObservedAsAStandingViolation() {
        EolHierarchyPublications feed = configuration.eolHierarchyPublications(
                new EolReleaseFeedProperties("fixture"), Resilience.noOp());

        assertThat(feed).isInstanceOf(EolHierarchyPublicationsMock.class);
        assertThat(counts.violations("EolHierarchyConfiguration.eolHierarchyPublications.releaseFeed")).hasSize(1);
    }
}
