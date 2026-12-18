package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.taxonomy.OrganismFeatureView;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class InsectFeatureQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    InsectFeatureRepositoryMock featureRepository;
    @Wired
    InsectFeatureAssignmentRepositoryMock assignmentRepository;
    @Wired
    InsectFeatureQueryImpl featureQuery;

    @Test
    void findByRankName_groupsAncestorFirst_familyGroupLast() {
        // battus-philenor: species → ... → papilionidae (family) → lepidoptera (order).
        // JSON seeds order-rank (lepidoptera) assignments; add a family-rank one.
        InsectFeature tailed = InsectFeature.of(InsectFeatureId.create(), "tailed hindwings");
        featureRepository.insert(tailed);
        assignmentRepository.insert(OrganismFeatureAssignment.of(
                InsectFeatureAssignmentId.create(), tailed.id(),
                InsectFamilyName.of("papilionidae"), 0));

        OrganismFeatureView<InsectRankName, InsectFeature> view = featureQuery.findByRankName(
                TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name);

        // Ancestor-first: the ORDER group precedes the FAMILY group.
        assertThat(view.groups()).isNotEmpty();
        assertThat(view.groups().getFirst().rank().rank()).isEqualTo(LinealRank.ORDER);
        OrganismFeatureView.RankGroup<InsectRankName, InsectFeature> last = view.groups().getLast();
        assertThat(last.rank()).isEqualTo(InsectFamilyName.of("papilionidae"));
        assertThat(last.features()).extracting(InsectFeature::value)
                .containsExactly("tailed hindwings");
    }

    @Test
    void findByRankName_ordersFeaturesWithinRankByOrdinal() {
        OrganismFeatureView<InsectRankName, InsectFeature> view = featureQuery.findByRankName(InsectOrderName.of("lepidoptera"));
        // Single ORDER group; its features are ordinal-ordered (seeded: ordinal 1
        // "complete metamorphosis", ordinal 2 "scaled wings").
        assertThat(view.groups()).hasSize(1);
        assertThat(view.groups().getFirst().rank()).isEqualTo(InsectOrderName.of("lepidoptera"));
        assertThat(view.groups().getFirst().features())
                .extracting(InsectFeature::value)
                .containsExactly("complete metamorphosis", "scaled wings");
    }

    @Test
    void findByRankName_rejectsNull() {
        assertThat(catchThrowable(() -> featureQuery.findByRankName(null)))
                .isInstanceOf(com.naturalist.exception.InvariantViolationException.class);
    }

    @Test
    void findAssignedTo_holdsEachRanksOwnFeatures_noneInherited() {
        // papilionidae's order, lepidoptera, carries the seeded "complete metamorphosis" and "scaled wings".
        InsectFeature tailed = InsectFeature.of(InsectFeatureId.create(), "tailed hindwings");
        featureRepository.insert(tailed);
        assignmentRepository.insert(OrganismFeatureAssignment.of(
                InsectFeatureAssignmentId.create(), tailed.id(),
                InsectFamilyName.of("papilionidae"), 0));
        InsectSpeciesName battus = TestInsectsIdentifiers.InsectSpecies.BattusPhilenor.name;

        InsectEntityCollections.AssignedFeatureCollection assigned = featureQuery.findAssignedTo(Set.of(
                InsectFamilyName.of("papilionidae"), InsectOrderName.of("lepidoptera"), battus));

        assertThat(assigned.carries(InsectFamilyName.of("papilionidae"), tailed.id())).isTrue();
        assertThat(assigned.carries(InsectOrderName.of("lepidoptera"),
                TestInsectsIdentifiers.InsectFeature.ScaledWings.id)).isTrue();
        assertThat(assigned.carries(battus, TestInsectsIdentifiers.InsectFeature.ScaledWings.id))
                .as("a species does not carry what its order carries").isFalse();
        assertThat(assigned.toAssign(InsectOrderName.of("lepidoptera"),
                List.of(" Scaled Wings", "", "proboscis", "proboscis")))
                .containsExactly("proboscis");
        assertThat(assigned.toAssign(battus, List.of("scaled wings"))).containsExactly("scaled wings");
    }

    @Test
    void findAssignedTo_noRanks_isEmpty() {
        assertThat(featureQuery.findAssignedTo(Set.of()).isEmpty()).isTrue();
    }

    @Test
    void findAssignedTo_rejectsNull() {
        assertThat(catchThrowable(() -> featureQuery.findAssignedTo(null)))
                .isInstanceOf(com.naturalist.exception.InvariantViolationException.class);
    }

    /**
     * {@code corpus()} feeds the search-corpus assembly (Task 3 of the reuse-aware
     * identification effort) -- a single paged stream over the whole feature catalog,
     * not a per-rank fetch. Proves the mock's inherited {@code getPage} paging works
     * and the gate-safe {@code Pages.stream} plumbing returns every catalogued feature.
     */
    @Test
    void corpus_streamsEveryCataloguedFeature() {
        InsectFeature extra = InsectFeature.of(InsectFeatureId.create(), "compound eyes");
        featureRepository.insert(extra);

        List<InsectFeature> corpus = featureQuery.corpus().toList();

        assertThat(corpus).extracting(InsectFeature::value)
                .contains("complete metamorphosis", "scaled wings", "compound eyes");
    }
}
