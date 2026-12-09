package com.naturalist.console.eol;

import com.naturalist.authority.eol.EolHierarchyPublicationsMock;
import com.naturalist.authority.eol.ZenodoHierarchyPublications;
import com.naturalist.authority.eol.hierarchy.EolHierarchyPublications;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Resilience;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Selects the DH release watch's feed by {@code naturalist.eol.release-feed}, as {@code VisionConfiguration} selects
 * the vision adapter. {@code zenodo} wires {@link ZenodoHierarchyPublications} under the
 * {@value ZenodoHierarchyPublications#STRATEGY} strategy registered in {@code ResilienceConfiguration};
 * {@code fixture} wires {@link EolHierarchyPublicationsMock}, which never leaves the process, and is observed as a
 * standing {@code releaseFeed} violation so it shows on the dashboard. A missing or unknown value refuses boot
 * ({@link EolReleaseFeedProperties}). The main {@code application.yml} sets {@code zenodo}; the app tests set
 * {@code fixture}, so no test asks Zenodo.
 */
@Configuration
@EnableConfigurationProperties(EolReleaseFeedProperties.class)
class EolHierarchyConfiguration {

    private static final Observer observer = Observer.forClass(EolHierarchyConfiguration.class);

    @Bean
    EolHierarchyPublications eolHierarchyPublications(EolReleaseFeedProperties properties, Resilience resilience) {
        boolean zenodo = EolReleaseFeedProperties.ZENODO.equals(properties.releaseFeed());
        observer.state("eolHierarchyPublications", i -> i.isTrue(zenodo, "releaseFeed")).observe(Level.WARN);
        return zenodo
                ? new ZenodoHierarchyPublications(ZenodoHierarchyPublications.ZENODO, resilience)
                : new EolHierarchyPublicationsMock();
    }
}
