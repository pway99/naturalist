package com.naturalist.plants;

import java.util.Set;
import java.util.List;
import java.util.stream.Stream;
import com.naturalist.taxonomy.OrganismFeatureAssignment;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.taxonomy.OrganismFeatureView;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

class PlantFeatureQueryImplTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    PlantFeatureQueryImpl featureQuery;

    @Test
    void findByRankName_composesAncestryFirst_ordinalOrderedWithinGroup() {
        // Seeded: ORDER asterales=[composite inflorescence]; FAMILY asteraceae=[ray florets(0),
        // composite inflorescence(1)]; GENUS helianthus=[ray florets]. Ancestor-first.
        OrganismFeatureView<PlantRankName, PlantFeature> view =
                featureQuery.findByRankName(PlantGenusName.of("helianthus"));

        assertThat(view.subject()).isEqualTo(PlantGenusName.of("helianthus"));
        assertThat(view.groups().stream().map(g -> g.rank()))
                .containsExactly(
                        PlantOrderName.of("asterales"),
                        PlantFamilyName.of("asteraceae"),
                        PlantGenusName.of("helianthus"));
        assertThat(view.groups().get(1).features().stream().map(PlantFeature::value))
                .containsExactly("ray florets", "composite inflorescence"); // ordinal 0 then 1
        assertThat(view.groups().get(2).features().stream().map(PlantFeature::value))
                .containsExactly("ray florets");
    }

    @Test
    void findByRankName_noAssignmentsInLineage_returnsEmptyGroups() {
        // piperales carries no feature assignments anywhere in its lineage.
        OrganismFeatureView<PlantRankName, PlantFeature> view =
                featureQuery.findByRankName(PlantOrderName.of("piperales"));
        assertThat(view.groups()).isEmpty();
    }

    @Test
    void findByRankName_rejectsNull() {
        assertThat(catchThrowable(() -> featureQuery.findByRankName(null)))
                .isInstanceOf(com.naturalist.exception.InvariantViolationException.class);
    }

    @Test
    void findByFeature_returnsRanksCarryingTheFeature() {
        // "ray florets" (026cc…0001) is assigned at FAMILY asteraceae and GENUS helianthus.
        assertThat(featureQuery.findByFeature(TestPlantsIdentifiers.PlantFeatures.RayFlorets))
                .containsExactlyInAnyOrder(
                        PlantFamilyName.of("asteraceae"),
                        PlantGenusName.of("helianthus"));
    }

    @Test
    void findByFeature_rejectsNull() {
        assertThat(catchThrowable(() -> featureQuery.findByFeature(null)))
                .isInstanceOf(com.naturalist.exception.InvariantViolationException.class);
    }

    /** One assignment that names no feature does not cost the page the rank's other features. */
    @Test
    void findByRankName_anAssignmentWithoutAFeature_isCountedAndLeftOut() {
        PlantOrderName asterales = PlantOrderName.of("asterales");
        PlantFeatureAssignmentRepositoryMock withoutFeature = new PlantFeatureAssignmentRepositoryMock(nte) {
            @Override
            public List<OrganismFeatureAssignment<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName>> getByRankNames(
                    Set<PlantRankName> rankNames) {
                return Stream.concat(super.getByRankNames(rankNames).stream(), Stream.of(OrganismFeatureAssignment
                        .<PlantFeatureAssignmentId, PlantFeatureId, PlantRankName>of(PlantFeatureAssignmentId.create(), null, asterales, 9)))
                        .toList();
            }
        };
        PlantFeatureQueryImpl query = new PlantFeatureQueryImpl(nte.get(PlantRepository.FeatureRepository.class), withoutFeature,
                nte.get(PlantAncestryResolver.class));

        assertThat(query.findByRankName(asterales).groups().getFirst().features())
                .extracting(PlantFeature::value)
                .containsExactly("composite inflorescence");
        assertThat(nte.counts().violations("PlantFeatureQueryImpl.findByAncestry.featureId")).hasSize(1);
    }
}
