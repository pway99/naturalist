package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.ReleaseCollection;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.test.context.Wired;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** {@link EolTaxonQueryImpl#place} with no release imported: counted at ERROR, then refused. */
class EolPlacementWithoutReleaseTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    EolHierarchyRepository.TaxonRepository taxa;

    @Wired
    EolHierarchyRepository.SynonymRepository synonyms;

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void place_withoutCurrentRelease_warnsThenThrows() {
        EolProposedLineage proposed = new EolProposedLineage(null, null, null, null, "Danaus", null);

        // The graph builds the real release query, which never fakes; the query under test is built over none.
        EolTaxonQueryImpl query = new EolTaxonQueryImpl(taxa, synonyms, new NoReleases());

        assertThatThrownBy(() -> query.place(proposed))
                .isInstanceOf(IllegalStateException.class);

        Counter refused = meters.find("naturalist.invariant.check")
                .tag("name", "EolTaxonQueryImpl.place.currentRelease")
                .tag("outcome", "violated")
                .tag("kind", "state")
                .tag("level", "error")
                .counter();
        assertThat(refused).isNotNull();
        assertThat(refused.count()).isEqualTo(1.0);
    }

    @Test
    void placeAll_withoutCurrentRelease_throws() {
        EolProposedLineage proposed = new EolProposedLineage(null, null, null, null, "Danaus", null);
        EolTaxonQueryImpl query = new EolTaxonQueryImpl(taxa, synonyms, new NoReleases());

        assertThatThrownBy(() -> query.placeAll(Set.of(proposed)))
                .isInstanceOf(IllegalStateException.class);
    }

    /** A release query over an empty hierarchy: nothing imported yet. */
    private static final class NoReleases implements EolHierarchyQuery.ReleaseQuery {

        @Override
        public Optional<EolHierarchyRelease> current() {
            return Optional.empty();
        }

        @Override
        public Optional<EolHierarchyRelease> getByName(EolReleaseName name) {
            return Optional.empty();
        }

        @Override
        public ReleaseCollection findByNameSet(Set<EolReleaseName> nameSet) {
            return ReleaseCollection.of(List.of());
        }

        @Override
        public Page<EolHierarchyRelease> findPage(PageRequest pageRequest) {
            return new Page<>(List.of(), pageRequest.pageNumber(), pageRequest.pageSize(), 0, false);
        }
    }
}
