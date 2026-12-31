package com.naturalist.catalog;

import com.naturalist.ddd.EntityName;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RelationshipGraphTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private record Domain(String value) implements DomainId {
    }

    private static final class Slug extends EntityName {
        private Slug(String v) {
            super(v);
        }

        protected int maxLength() {
            return 96;
        }
    }

    private static final DomainId INSECTS = new Domain("insects");
    private static final DomainId PLANTS = new Domain("plants");
    private static final DomainId CHEMISTRY = new Domain("chemistry");

    private static EntityRef ref(DomainId d, String slug) {
        return new EntityRef(d, new Slug(slug));
    }

    private static Relation link(EntityRef from, LinkKind kind, EntityRef to) {
        return new Relation(from, kind, to, null, null);
    }

    private static NodeSummary summary(EntityRef ref, EntityKind kind) {
        return new NodeSummary(ref, kind, DisplayName.of(ref.displayLabel()), null, null, true, null);
    }

    private static final class Fake implements EntityRelations {
        private final DomainId domain;
        private final List<Relation> owned;
        private final List<NodeSummary> summaries;
        private final boolean throwing;

        Fake(DomainId domain, List<Relation> owned, List<NodeSummary> summaries, boolean throwing) {
            this.domain = domain;
            this.owned = owned;
            this.summaries = summaries;
            this.throwing = throwing;
        }

        public DomainId domain() {
            return domain;
        }

        public Optional<EntityRef> resolve(String slug) {
            return slug.equals("known") ? Optional.of(ref(domain, "known")) : Optional.empty();
        }

        public Optional<EntityRef> named(String slug) {
            return Optional.of(ref(domain, slug));
        }

        public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
            if (throwing) throw new IllegalStateException("provider down");
            return owned.stream().filter(r -> refs.contains(r.from()) || refs.contains(r.to()));
        }

        public Stream<NodeSummary> describe(Set<EntityRef> refs) {
            if (throwing) throw new IllegalStateException("provider down");
            return summaries.stream().filter(s -> refs.contains(s.ref()));
        }
    }

    /** Breaks the contract: answers resolve with a null Optional. */
    private record NullResolve(DomainId domain) implements EntityRelations {
        public Optional<EntityRef> resolve(String slug) {
            return null;
        }

        public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
            return Stream.empty();
        }

        public Stream<NodeSummary> describe(Set<EntityRef> refs) {
            return Stream.empty();
        }
    }

    /** Answers for its links, and fails when asked what its entries are. */
    private record NotDescribing(DomainId domain) implements EntityRelations {
        public Optional<EntityRef> resolve(String slug) {
            return Optional.empty();
        }

        public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
            return Stream.empty();
        }

        public Stream<NodeSummary> describe(Set<EntityRef> refs) {
            throw new IllegalStateException("provider down");
        }
    }

    /** Describes every summary it holds, asked or not. */
    private record Overdescribing(DomainId domain, List<NodeSummary> summaries) implements EntityRelations {
        public Optional<EntityRef> resolve(String slug) {
            return Optional.empty();
        }

        public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
            return Stream.empty();
        }

        public Stream<NodeSummary> describe(Set<EntityRef> refs) {
            return summaries.stream();
        }
    }

    /** Counts every call it answers, so a test can see each provider is asked once. */
    private static final class Counting implements EntityRelations {
        private final Fake delegate;
        private int relationsCalls;
        private int describeCalls;

        Counting(Fake delegate) {
            this.delegate = delegate;
        }

        public DomainId domain() {
            return delegate.domain();
        }

        public Optional<EntityRef> resolve(String slug) {
            return delegate.resolve(slug);
        }

        public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
            relationsCalls++;
            return delegate.relationsTouching(refs);
        }

        public Stream<NodeSummary> describe(Set<EntityRef> refs) {
            describeCalls++;
            return delegate.describe(refs);
        }
    }

    private static RelationshipGraph graph(EntityRelations... providers) {
        return new RelationshipGraph(List.of(providers), Resilience.noOp());
    }

    private final EntityRef a = ref(INSECTS, "battus-philenor");
    private final EntityRef p = ref(PLANTS, "pipevine");
    private final EntityRef c = ref(CHEMISTRY, "aristolochic-acid");

    @Test
    void around_returnsFocusThenNeighbours_withLinksAmongNeighbours() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        Relation makes = link(p, LinkKind.MAKES, c);
        Relation armour = link(a, LinkKind.STORES_AS_ARMOUR, c);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(larvaEats, armour), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(makes), List.of(summary(p, EntityKind.PLANT)), false),
                new Fake(CHEMISTRY, List.of(), List.of(summary(c, EntityKind.COMPOUND)), false));

        Neighbourhood around = graph.around(a);

        assertThat(around.focus()).isEqualTo(a);
        assertThat(around.nodes().stream()).extracting(GraphNode::ref).containsExactly(a, p, c);
        assertThat(around.relations().stream()).containsExactlyInAnyOrder(larvaEats, makes, armour);
        assertThat(around.nodes().stream()).allMatch(GraphNode::known);
    }

    @Test
    void around_dropsInheritedLinks_unlessFromFocus() {
        EntityRef genus = ref(INSECTS, "battus");
        Relation fromFocus = new Relation(a, LinkKind.LARVA_EATS, p, null, genus);
        Relation fromNeighbour = new Relation(p, LinkKind.MAKES, c, null, ref(PLANTS, "aristolochia"));
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(fromFocus), List.of(), false),
                new Fake(PLANTS, List.of(fromNeighbour), List.of(), false));

        Neighbourhood around = graph.around(a);

        assertThat(around.relations().stream()).containsExactly(fromFocus);
        assertThat(around.nodes().stream()).extracting(GraphNode::ref).containsExactly(a, p);
    }

    @Test
    void around_keepsUndescribedNodes_asUnknown() {
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(link(a, LinkKind.DRINKS_NECTAR, p)), List.of(summary(a, EntityKind.INSECT)), false));

        Neighbourhood around = graph.around(a);

        GraphNode nectarPlant = around.nodes().stream().toList().get(1);
        assertThat(nectarPlant).isEqualTo(new GraphNode(p, null));
        assertThat(nectarPlant.known()).isFalse();
        assertThat(around.nodes().stream().toList().get(0).known()).isTrue();
    }

    @Test
    void around_aThrowingProviderIsLeftOut_andTheRestAnswer() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(larvaEats), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(link(p, LinkKind.MAKES, c)), List.of(summary(p, EntityKind.PLANT)), true));

        Neighbourhood around = graph.around(a);

        assertThat(around.relations().stream()).containsExactly(larvaEats);
        assertThat(around.nodes().stream()).extracting(GraphNode::ref).containsExactly(a, p);
        assertThat(around.nodes().stream().toList().get(1).known()).isFalse();
        assertThat(counts.checks("RelationshipGraph.invokeQuietly.relationsTouching"))
                .filteredOn(r -> "swallowed".equals(r.handling()) && "IllegalStateException".equals(r.exception()))
                .isNotEmpty();
    }

    @Test
    void around_everyDomainAnswered_isComplete() {
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(), List.of(), false));

        // the plant is a node nobody describes, which is an answer, not a missing one
        assertThat(graph.around(a).complete()).isTrue();
        assertThat(graph.around(p).complete()).isTrue();
    }

    /** With no link left to show, only this tells the entry apart from one the catalogue holds no link of. */
    @Test
    void around_aDomainThatCouldNotSayItsLinks_isNotComplete_andTheViewSaysSo() {
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(), true));

        Neighbourhood around = graph.around(a);

        assertThat(around.relations().stream()).isEmpty();
        assertThat(around.complete()).isFalse();
        assertThat(RelationshipView.of(around, ref -> null, (ref, label, known) -> null).complete()).isFalse();
    }

    @Test
    void around_aDomainThatCouldNotDescribeItsEntries_isNotComplete() {
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(summary(a, EntityKind.INSECT)), false),
                new NotDescribing(PLANTS));

        Neighbourhood around = graph.around(a);

        assertThat(around.relations().stream()).hasSize(1);
        assertThat(around.complete()).isFalse();
    }

    @Test
    void linksTouching_keepsWhatTouchingKeeps_andDescribesNothing() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        Relation inheritedElsewhere = new Relation(c, LinkKind.LARVA_EATS, a, null, ref(INSECTS, "a-genus"));
        RelationshipGraph graph = graph(
                new NotDescribing(PLANTS),
                new Fake(INSECTS, List.of(larvaEats, larvaEats, inheritedElsewhere), List.of(), false));

        EntityLinks links = graph.linksTouching(Set.of(a));

        assertThat(links.relations()).isEqualTo(graph.touching(Set.of(a)).relations());
        assertThat(links.relations().stream()).containsExactly(larvaEats);
        assertThat(links.complete()).isTrue();
        // one refused describe, touching's own: linksTouching asks nobody what its entries are
        assertThat(counts.checks("RelationshipGraph.invokeQuietly.describe")).hasSize(1);
    }

    @Test
    void linksTouching_aFailingProvider_isLeftOutAndNotComplete() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        RelationshipGraph graph = graph(
                new Fake(PLANTS, List.of(), List.of(), true),
                new Fake(INSECTS, List.of(larvaEats), List.of(), false));

        EntityLinks links = graph.linksTouching(Set.of(a));

        assertThat(links.relations().stream()).containsExactly(larvaEats);
        assertThat(links.complete()).isFalse();
    }

    @Test
    void linksTouching_noRefs_isEmptyAndComplete() {
        EntityLinks links = graph(new Fake(INSECTS, List.of(), List.of(), true)).linksTouching(Set.of());

        assertThat(links.relations().isEmpty()).isTrue();
        assertThat(links.complete()).isTrue();
    }

    @Test
    void linksTouching_aBrokenRef_isRefusedAndCounted() {
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(), List.of(), false));

        assertThatThrownBy(() -> graph.linksTouching(Set.of(new EntityRef(INSECTS, null))))
                .isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violationsUnder("RelationshipGraph.linksTouching")).isNotEmpty();
    }

    @Test
    void around_dedupesTheSameLinkFromBothRounds() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(larvaEats), List.of(), false));

        Neighbourhood around = graph.around(a);

        assertThat(around.relations().stream()).containsExactly(larvaEats);
    }

    @Test
    void around_aBrokenRelationOrSummaryIsCountedAndLeftOut() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        Relation unlabelled = link(a, null, c);
        NodeSummary unlabelledSummary = new NodeSummary(p, EntityKind.PLANT, null, null, null, true, null);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(larvaEats, unlabelled), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(), List.of(unlabelledSummary), false));

        Neighbourhood around = graph.around(a);

        assertThat(around.relations().stream()).containsExactly(larvaEats);
        assertThat(around.nodes().stream()).extracting(GraphNode::ref).containsExactly(a, p);
        assertThat(around.nodes().stream().toList().get(1).known()).isFalse();
        assertThat(counts.violationsUnder("RelationshipGraph.relationsFrom")).isNotEmpty();
        assertThat(counts.violationsUnder("RelationshipGraph.describeAll")).isNotEmpty();
    }

    @Test
    void resolve_aProviderAnsweringANullOptional_isCountedAndEmpty() {
        RelationshipGraph graph = graph(new NullResolve(INSECTS));

        assertThat(graph.resolve("insects", "known")).isEmpty();
        assertThat(counts.checks("RelationshipGraph.invokeQuietly.resolve"))
                .filteredOn(r -> "swallowed".equals(r.handling()) && "NullPointerException".equals(r.exception()))
                .isNotEmpty();
    }

    @Test
    void around_aSummaryOfARefNotAsked_isCountedAndLeftOut() {
        EntityRef stranger = ref(PLANTS, "not-in-this-graph");
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(summary(a, EntityKind.INSECT)), false),
                new Overdescribing(PLANTS, List.of(summary(p, EntityKind.PLANT), summary(stranger, EntityKind.PLANT))));

        Neighbourhood around = graph.around(a);

        assertThat(around.nodes().stream()).extracting(GraphNode::ref).containsExactly(a, p);
        assertThat(around.nodes().stream().toList().get(1).known()).isTrue();
        assertThat(counts.violations("RelationshipGraph.describeAll.summaryAsked")).hasSize(1);
    }

    @Test
    void resolve_nullOrBlankArguments_areCountedAndEmpty() {
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(), List.of(), false));

        assertThat(graph.resolve(null, "known")).isEmpty();
        assertThat(graph.resolve("insects", null)).isEmpty();

        assertThat(counts.violations("RelationshipGraph.resolve.domainSlug")).isNotEmpty();
        assertThat(counts.violations("RelationshipGraph.resolve.slug")).isNotEmpty();
    }

    @Test
    void neighbourhood_invariantsRequireTheFocusFirstAndLinkEndsAmongTheNodes() {
        Neighbourhood broken = new Neighbourhood(a, GraphNodeCollection.of(List.of(new GraphNode(p, null), new GraphNode(a, null))),
                RelationCollection.of(List.of(link(a, LinkKind.STORES_AS_ARMOUR, c))), true);

        assertThat(broken.focusFirst()).isFalse();
        assertThat(broken.relationEndsAreNodes()).isFalse();
        assertThat(graph(new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(), false)).around(a))
                .matches(Neighbourhood::focusFirst)
                .matches(Neighbourhood::relationEndsAreNodes);
    }

    @Test
    void hasItsParts_isFalseOnlyWhenTheNodesOrTheRelationsAreMissing() {
        GraphNodeCollection nodes = GraphNodeCollection.of(List.of(new GraphNode(a, null)));
        RelationCollection broken = RelationCollection.of(List.of(link(a, null, a)));

        assertThat(new Neighbourhood(a, nodes, broken, true).hasItsParts()).isTrue();
        assertThat(new Neighbourhood(a, null, broken, true).hasItsParts()).isFalse();
        assertThat(new Neighbourhood(a, nodes, null, true).hasItsParts()).isFalse();
        assertThat(new Surroundings(nodes, broken).hasItsParts()).isTrue();
        assertThat(new Surroundings(null, broken).hasItsParts()).isFalse();
        assertThat(new Surroundings(nodes, null).hasItsParts()).isFalse();
    }

    @Test
    void endsAreAmong_missingNodes_isFalseAndCounted() {
        assertThat(RelationCollection.of(List.of(link(a, LinkKind.LARVA_EATS, p))).endsAreAmong(null)).isFalse();

        assertThat(counts.violations("RelationCollection.endsAreAmong.nodes")).hasSize(1);
    }

    @Test
    void endsAreAmong_nodeWithoutAnEntry_holdsNoEndAndIsCounted() {
        GraphNodeCollection nodes = GraphNodeCollection.of(List.of(new GraphNode(a, null), new GraphNode(null, null)));

        assertThat(RelationCollection.of(List.of(link(a, LinkKind.LARVA_EATS, null))).endsAreAmong(nodes)).isFalse();

        assertThat(counts.violations("RelationCollection.endsAreAmong.node.ref")).hasSize(1);
    }

    @Test
    void endsAreAmong_nodeWithABrokenSummary_stillHoldsItsEnd() {
        GraphNodeCollection nodes = GraphNodeCollection.of(List.of(new GraphNode(a, null),
                new GraphNode(p, new NodeSummary(p, null, null, null, null, true, null))));

        assertThat(RelationCollection.of(List.of(link(a, LinkKind.LARVA_EATS, p))).endsAreAmong(nodes)).isTrue();

        assertThat(counts.violationsUnder("RelationCollection.endsAreAmong")).isEmpty();
    }

    @Test
    void relationshipView_ofANeighbourhoodMissingAPart_isRefusedAndCountedOnce() {
        Neighbourhood noRelations = new Neighbourhood(a, GraphNodeCollection.of(List.of(new GraphNode(a, null))), null, true);

        assertThatThrownBy(() -> RelationshipView.of(noRelations, ref -> null, (ref, label, known) -> null))
                .isInstanceOf(InvariantViolationException.class);

        assertThat(counts.violations("RelationshipView.of.hasItsParts")).hasSize(1);
    }

    @Test
    void relationshipView_leavesOutABrokenLinkAndANullNode_andDrawsTheRest() {
        Neighbourhood neighbourhood = new Neighbourhood(a,
                GraphNodeCollection.of(Arrays.asList(new GraphNode(a, null), new GraphNode(p, null), null)),
                RelationCollection.of(List.of(link(a, LinkKind.LARVA_EATS, p), link(a, null, p))), true);

        RelationshipView view = RelationshipView.of(neighbourhood, ref -> null, (ref, label, known) -> null);

        assertThat(view.nodes()).hasSize(2);
        assertThat(view.links()).hasSize(1);
        assertThat(counts.violationsUnder("GraphNodeCollection.constructor.containsNull")).hasSize(1);
        assertThat(counts.violationsUnder("RelationshipView.of.relation")).hasSize(1);
    }

    @Test
    void graphNode_summaryOfAnotherRef_breaksSummaryDescribesRef() {
        assertThat(new GraphNode(a, summary(p, EntityKind.PLANT)).summaryDescribesRef()).isFalse();
        assertThat(new GraphNode(a, summary(a, EntityKind.INSECT)).summaryDescribesRef()).isTrue();
        assertThat(new GraphNode(a, null).summaryDescribesRef()).isTrue();
    }

    @Test
    void resolve_unknownDomainOrBlankSlug_isEmpty() {
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(), List.of(), false));

        assertThat(graph.resolve("nope", "known")).isEmpty();
        assertThat(graph.resolve("insects", " ")).isEmpty();
        assertThat(graph.resolve("insects", "missing")).isEmpty();
        assertThat(graph.resolve("insects", "known")).contains(ref(INSECTS, "known"));
    }

    @Test
    void touching_returnsRelationsAndBothEndsDescribed() {
        EntityRef bee = ref(INSECTS, "bombus-impatiens");
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        Relation visits = link(bee, LinkKind.DRINKS_NECTAR, p);
        Relation makes = link(p, LinkKind.MAKES, c);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(larvaEats, visits), List.of(summary(a, EntityKind.INSECT), summary(bee, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(makes), List.of(summary(p, EntityKind.PLANT)), false));

        Surroundings surroundings = graph.touching(Set.of(a, bee));

        assertThat(surroundings.relations().stream()).containsExactly(larvaEats, visits);
        assertThat(surroundings.nodes().stream()).extracting(GraphNode::ref).containsExactly(a, p, bee);
        assertThat(surroundings.nodes().stream()).allMatch(GraphNode::known);
        assertThat(surroundings.relationEndsAreNodes()).isTrue();
    }

    @Test
    void touching_keepsAnUndescribedEnd_asUnknown() {
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(summary(a, EntityKind.INSECT)), false));

        Surroundings surroundings = graph.touching(Set.of(a));

        assertThat(surroundings.nodes().stream()).containsExactly(new GraphNode(a, summary(a, EntityKind.INSECT)), new GraphNode(p, null));
    }

    @Test
    void touching_dropsInheritedRelationsNotStartingInTheSet() {
        EntityRef genus = ref(INSECTS, "battus");
        Relation fromTheSet = new Relation(a, LinkKind.LARVA_EATS, p, null, genus);
        Relation intoTheSet = new Relation(ref(INSECTS, "battus-polydamas"), LinkKind.LARVA_EATS, p, null, genus);
        Relation owned = link(c, LinkKind.CONTAINS, p);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(fromTheSet, intoTheSet), List.of(), false),
                new Fake(CHEMISTRY, List.of(owned), List.of(), false));

        Surroundings surroundings = graph.touching(Set.of(a, p));

        assertThat(surroundings.relations().stream()).containsExactly(fromTheSet, owned);
    }

    @Test
    void touching_dedupesTheSameRelationFromTwoProviders() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(larvaEats), List.of(), false),
                new Fake(PLANTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(), false));

        assertThat(graph.touching(Set.of(a, p)).relations().stream()).containsExactly(larvaEats);
    }

    @Test
    void touching_callsEachProviderOnce() {
        Counting insects = new Counting(new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(summary(a, EntityKind.INSECT)), false));
        Counting plants = new Counting(new Fake(PLANTS, List.of(link(p, LinkKind.MAKES, c)), List.of(summary(p, EntityKind.PLANT)), false));
        Counting chemistry = new Counting(new Fake(CHEMISTRY, List.of(), List.of(summary(c, EntityKind.COMPOUND)), false));
        RelationshipGraph graph = graph(insects, plants, chemistry);

        graph.touching(Set.of(a, p));

        assertThat(List.of(insects.relationsCalls, plants.relationsCalls, chemistry.relationsCalls)).containsOnly(1);
        assertThat(List.of(insects.describeCalls, plants.describeCalls, chemistry.describeCalls)).containsOnly(1);
    }

    @Test
    void touching_throwingProviderIsLeftOutAndCounted() {
        Relation larvaEats = link(a, LinkKind.LARVA_EATS, p);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(larvaEats), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(link(p, LinkKind.MAKES, c)), List.of(summary(p, EntityKind.PLANT)), true));

        Surroundings surroundings = graph.touching(Set.of(a, p));

        assertThat(surroundings.relations().stream()).containsExactly(larvaEats);
        assertThat(surroundings.nodes().stream()).extracting(GraphNode::ref).containsExactly(a, p);
        assertThat(surroundings.nodes().stream().toList().get(1).known()).isFalse();
        assertThat(counts.checks("RelationshipGraph.invokeQuietly.relationsTouching"))
                .filteredOn(r -> "swallowed".equals(r.handling()) && "IllegalStateException".equals(r.exception()))
                .isNotEmpty();
    }

    @Test
    void touching_anEmptySetIsEmpty_withoutAskingAnyProvider() {
        Counting insects = new Counting(new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(), false));

        Surroundings surroundings = graph(insects).touching(Set.of());

        assertThat(surroundings.nodes().stream()).isEmpty();
        assertThat(surroundings.relations().stream()).isEmpty();
        assertThat(insects.relationsCalls).isZero();
        assertThat(insects.describeCalls).isZero();
    }

    @Test
    void touching_aNullSetIsRefusedAndCounted() {
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(), List.of(), false));

        assertThatThrownBy(() -> graph.touching(null)).isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("RelationshipGraph.touching.refs")).isNotEmpty();
    }

    @Test
    void describe_summarisesEachRef_withOneCallPerDomain() {
        EntityRef bee = ref(INSECTS, "bombus-impatiens");
        Counting insects = new Counting(new Fake(INSECTS, List.of(), List.of(summary(a, EntityKind.INSECT), summary(bee, EntityKind.INSECT)), false));
        Counting plants = new Counting(new Fake(PLANTS, List.of(), List.of(summary(p, EntityKind.PLANT)), false));

        Map<EntityRef, NodeSummary> described = graph(insects, plants).describe(Set.of(a, bee, p));

        assertThat(described).containsOnlyKeys(a, bee, p);
        assertThat(described.get(p)).isEqualTo(summary(p, EntityKind.PLANT));
        assertThat(insects.describeCalls).isEqualTo(1);
        assertThat(plants.describeCalls).isEqualTo(1);
        assertThat(insects.relationsCalls).isZero();
    }

    @Test
    void describe_unknownRefIsAbsent() {
        EntityRef stranger = ref(CHEMISTRY, "not-catalogued");
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(), List.of(summary(a, EntityKind.INSECT)), false));

        Map<EntityRef, NodeSummary> described = graph.describe(Set.of(a, ref(INSECTS, "missing"), stranger));

        assertThat(described).containsOnlyKeys(a);
    }

    @Test
    void describe_anEmptySetIsEmpty_andANullSetIsRefused() {
        RelationshipGraph graph = graph(new Fake(INSECTS, List.of(), List.of(summary(a, EntityKind.INSECT)), false));

        assertThat(graph.describe(Set.of())).isEmpty();
        assertThatThrownBy(() -> graph.describe(null)).isInstanceOf(InvariantViolationException.class);
        assertThat(counts.violations("RelationshipGraph.describe.refs")).isNotEmpty();
    }

    @Test
    void surroundings_invariantsRequireLinkEndsAmongTheNodes() {
        Surroundings broken = new Surroundings(GraphNodeCollection.of(List.of(new GraphNode(a, null))), RelationCollection.of(List.of(link(a, LinkKind.LARVA_EATS, p))));

        assertThat(broken.relationEndsAreNodes()).isFalse();
    }

    @Test
    void resolve_uncataloguedSlugALinkTouches_isTheNamedRef() {
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(), List.of(), false));

        assertThat(graph.resolve("plants", "pipevine")).contains(p);
    }

    @Test
    void resolve_uncataloguedSlugNoLinkTouches_isEmpty() {
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(link(a, LinkKind.LARVA_EATS, p)), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(), List.of(), false));

        assertThat(graph.resolve("plants", "nowhere")).isEmpty();
    }

    @Test
    void resolve_onlyAnInheritedLinkTouches_isEmpty() {
        EntityRef genus = ref(INSECTS, "battus");
        Relation inherited = new Relation(a, LinkKind.LARVA_EATS, p, null, genus);
        RelationshipGraph graph = graph(
                new Fake(INSECTS, List.of(inherited), List.of(summary(a, EntityKind.INSECT)), false),
                new Fake(PLANTS, List.of(), List.of(), false));

        assertThat(graph.resolve("plants", "pipevine")).isEmpty();
    }
}
