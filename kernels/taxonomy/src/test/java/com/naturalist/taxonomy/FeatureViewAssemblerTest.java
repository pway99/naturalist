package com.naturalist.taxonomy;

import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.EntityName;
import com.naturalist.taxonomy.OrganismFeatureView.RankGroup;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class FeatureViewAssemblerTest {

    static final class Rank extends EntityName implements RankName {
        Rank(String value) {
            super(value);
        }

        @Override
        public LinealRank rank() {
            return LinealRank.GENUS;
        }

        @Override
        protected int maxLength() {
            return 64;
        }
    }

    static final class Id extends EntityId {
        Id(UUID value) {
            super(value);
        }
    }

    private static final Rank FAMILY = new Rank("papilionidae");
    private static final Rank GENUS = new Rank("battus");
    private static final Id TAILS = new Id(EntityId.newUUID());
    private static final Id SHEEN = new Id(EntityId.newUUID());
    private static final Map<Id, String> FEATURES = Map.of(TAILS, "Tailed hindwings", SHEEN, "Blue sheen");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private static OrganismFeatureAssignment<Id, Id, Rank> assign(Id feature, Rank rank, Integer ordinal) {
        return OrganismFeatureAssignment.of(new Id(EntityId.newUUID()), feature, rank, ordinal);
    }

    private static Set<Rank> ancestry(Rank... ranks) {
        return new LinkedHashSet<>(Arrays.asList(ranks));
    }

    @Test
    void assemble_groupsByRankAncestorFirstAndSortsByOrdinal() {
        OrganismFeatureView<Rank, String> view = FeatureViewAssembler.assemble(GENUS, ancestry(FAMILY, GENUS),
                List.of(assign(SHEEN, GENUS, 1), assign(TAILS, GENUS, 0), assign(TAILS, FAMILY, 0)), FEATURES);

        assertThat(view.groups()).containsExactly(
                new RankGroup<>(FAMILY, List.of("Tailed hindwings")),
                new RankGroup<>(GENUS, List.of("Tailed hindwings", "Blue sheen")));
        assertThat(counts.violations()).isEmpty();
    }

    @Test
    void assemble_invalidAssignmentOrRank_isCountedAndLeftOut() {
        OrganismFeatureView<Rank, String> view = FeatureViewAssembler.assemble(GENUS, ancestry(null, GENUS),
                Arrays.asList(null, assign(TAILS, GENUS, null), assign(SHEEN, GENUS, 1)), FEATURES);

        assertThat(view.groups()).containsExactly(new RankGroup<>(GENUS, List.of("Blue sheen")));
        assertThat(counts.violationsUnder("FeatureViewAssembler.assemble.assignment")).hasSize(2);
        assertThat(counts.violationsUnder("FeatureViewAssembler.assemble.rank")).hasSize(1);
    }

    @Test
    void assemble_malformedRank_keepsItsFeaturesForThePageToShow() {
        Rank malformed = new Rank("Not A Slug");

        OrganismFeatureView<Rank, String> view = FeatureViewAssembler.assemble(GENUS, ancestry(malformed, GENUS),
                List.of(assign(TAILS, malformed, 0), assign(SHEEN, GENUS, 0)), FEATURES);

        assertThat(view.groups()).containsExactly(
                new RankGroup<>(malformed, List.of("Tailed hindwings")),
                new RankGroup<>(GENUS, List.of("Blue sheen")));
        assertThat(counts.violations()).as("whoever read the stored rank counts it").isEmpty();
    }

    @Test
    void assemble_assignmentWithoutARank_isCountedAndLeftOut() {
        OrganismFeatureView<Rank, String> view = FeatureViewAssembler.assemble(GENUS, ancestry(GENUS),
                List.of(assign(TAILS, null, 0), assign(SHEEN, GENUS, 1)), FEATURES);

        assertThat(view.groups()).containsExactly(new RankGroup<>(GENUS, List.of("Blue sheen")));
        assertThat(counts.violationsUnder("FeatureViewAssembler.assemble")).hasSize(1);
    }

    @Test
    void assemble_missingArgument_answersAViewWithoutGroups() {
        OrganismFeatureView<Rank, String> view = FeatureViewAssembler.assemble(GENUS, ancestry(GENUS),
                List.of(assign(TAILS, GENUS, 0)), null);

        assertThat(view).isEqualTo(new OrganismFeatureView<>(GENUS, List.of()));
        assertThat(counts.violationsUnder("FeatureViewAssembler.assemble.resolved")).hasSize(1);
    }
}
