package com.naturalist.ecology.console;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityKind;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphNode;
import com.naturalist.catalog.GraphNodeCollection;
import com.naturalist.catalog.LinkKind;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.catalog.RelationCollection;
import com.naturalist.catalog.Surroundings;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.console.NetworkSides.NetworkSide;
import com.naturalist.ecology.console.ZoneNetwork.Line;
import com.naturalist.ecology.console.ZoneNetwork.Node;
import com.naturalist.ecology.console.ZoneNetwork.Source;
import com.naturalist.ecology.journal.InteractionKind;
import com.naturalist.ecology.journal.PairSeen;
import com.naturalist.ecology.journal.ParticipantSeen;
import com.naturalist.ecology.journal.ZoneSightings;
import com.naturalist.fieldnotes.Description;
import com.naturalist.zone.ZoneId;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class ZoneNetworkTest {

    private record Domain(String value) implements DomainId {
    }

    private static final class Slug extends EntityName {

        Slug(String value) {
            super(value);
        }

        @Override
        protected int maxLength() {
            return 100;
        }
    }

    private static final DomainId PLANTS = new Domain("plants");
    private static final DomainId INSECTS = new Domain("insects");
    private static final DomainId ARACHNIDS = new Domain("arachnids");
    private static final DomainId SOIL = new Domain("soil");

    private static final EntityRef BORAGE = plant("borage");
    private static final EntityRef BEE = insect("honey-bee");
    private static final EntityRef CRAB_SPIDER = new EntityRef(ARACHNIDS, new Slug("crab-spider"));
    private static final EntityRef LOAM = new EntityRef(SOIL, new Slug("loam"));

    private static final Description WHY = new Description("a", "b", "c", "d");

    private static final EntityRefLinker LINKER = ref -> "/" + ref.domain().value() + "/" + ref.displayLabel();

    private static final Surroundings NO_CATALOGUE = new Surroundings(GraphNodeCollection.empty(), RelationCollection.empty());

    private static EntityRef plant(String slug) {
        return new EntityRef(PLANTS, new Slug(slug));
    }

    private static EntityRef insect(String slug) {
        return new EntityRef(INSECTS, new Slug(slug));
    }

    private static ZoneSightings seen(List<ParticipantSeen> participants, List<PairSeen> pairs) {
        return new ZoneSightings(ZoneId.create(), participants, pairs);
    }

    private static NodeSummary summary(EntityRef ref, String label) {
        return new NodeSummary(ref, kindOf(ref), DisplayName.of(label), null, null, true, null);
    }

    /** The kind each test domain's provider gives an organism. */
    private static EntityKind kindOf(EntityRef ref) {
        return switch (ref.domain().value()) {
            case "plants" -> EntityKind.PLANT;
            case "arachnids" -> EntityKind.ARACHNID;
            default -> EntityKind.INSECT;
        };
    }

    private static Map<EntityRef, NodeSummary> summaries(EntityRef... refs) {
        Map<EntityRef, NodeSummary> summaries = new HashMap<>();
        for (EntityRef ref : refs) {
            summaries.put(ref, summary(ref, ref.displayLabel()));
        }
        return summaries;
    }

    private static List<String> ids(List<Node> nodes) {
        return nodes.stream().map(Node::id).toList();
    }

    private static List<String> labels(List<Node> nodes) {
        return nodes.stream().map(node -> NamedValues.value(node.label())).toList();
    }

    private static Relation relation(EntityRef from, EntityRef to, @Nullable Description why) {
        return new Relation(from, LinkKind.DRINKS_NECTAR, to, why, null);
    }

    /** Surroundings over these relations, every end a node with no summary. */
    private static Surroundings catalogue(List<Relation> relations) {
        return new Surroundings(GraphNodeCollection.of(ends(relations).stream().map(ref -> new GraphNode(ref, null)).toList()), RelationCollection.of(relations));
    }

    /** Surroundings over these relations, every end a node its domain describes as an organism of its kind. */
    private static Surroundings describedCatalogue(List<Relation> relations) {
        return new Surroundings(GraphNodeCollection.of(ends(relations).stream()
                .map(ref -> new GraphNode(ref, summary(ref, ref.displayLabel()))).toList()), RelationCollection.of(relations));
    }

    private static Set<EntityRef> ends(List<Relation> relations) {
        Set<EntityRef> refs = new LinkedHashSet<>();
        for (Relation relation : relations) {
            refs.add(relation.from());
            refs.add(relation.to());
        }
        return refs;
    }

    @Test
    void sidesSplitByDomain() {
        ZoneSightings seen = seen(List.of(new ParticipantSeen(BORAGE, 3), new ParticipantSeen(BEE, 2),
                new ParticipantSeen(CRAB_SPIDER, 1), new ParticipantSeen(LOAM, 1)), List.of());

        ZoneNetwork network = ZoneNetwork.of(seen, NO_CATALOGUE, Map.of(), LINKER, false);

        assertThat(ids(network.plants())).containsExactly("plants/borage");
        assertThat(ids(network.visitors())).containsExactly("insects/honey-bee", "arachnids/crab-spider");
        assertThat(ids(network.alsoRecorded())).containsExactly("soil/loam");
        assertThat(network.lines()).isEmpty();
        assertThat(network.plants()).extracting(Node::side).containsExactly(NetworkSide.PLANT);
        assertThat(network.visitors()).extracting(Node::side).containsOnly(NetworkSide.VISITOR);
        assertThat(network.alsoRecorded()).extracting(Node::side).containsOnly(NetworkSide.ALSO_RECORDED);
    }

    @Test
    void sideOf_namesEachListedDomain_andAnyOtherIsAlsoRecorded() {
        assertThat(NetworkSides.sideOf(PLANTS)).isEqualTo(NetworkSide.PLANT);
        assertThat(NetworkSides.sideOf(INSECTS)).isEqualTo(NetworkSide.VISITOR);
        assertThat(NetworkSides.sideOf(ARACHNIDS)).isEqualTo(NetworkSide.VISITOR);
        assertThat(NetworkSides.sideOf(new Domain("vertebrates"))).isEqualTo(NetworkSide.VISITOR);
        assertThat(NetworkSides.sideOf(new Domain("chemistry"))).isEqualTo(NetworkSide.ALSO_RECORDED);
        assertThat(NetworkSides.sideOf(SOIL)).isEqualTo(NetworkSide.ALSO_RECORDED);
        assertThat(NetworkSides.sideOf(new Domain("microbes"))).isEqualTo(NetworkSide.ALSO_RECORDED);
    }

    @Test
    void sortedBySightingsThenLabel() {
        EntityRef yarrow = plant("a-yarrow");
        EntityRef dill = plant("b-dill");
        EntityRef borage = plant("c-borage");
        ZoneSightings seen = seen(List.of(new ParticipantSeen(dill, 5), new ParticipantSeen(borage, 5),
                new ParticipantSeen(yarrow, 1)), List.of());
        Map<EntityRef, NodeSummary> summaries = Map.of(yarrow, summary(yarrow, "Yarrow"),
                dill, summary(dill, "Dill"), borage, summary(borage, "Borage"));

        ZoneNetwork network = ZoneNetwork.of(seen, NO_CATALOGUE, summaries, LINKER, false);

        assertThat(labels(network.plants())).containsExactly("Borage", "Dill", "Yarrow");
        assertThat(network.plants().get(0).sightings()).isEqualTo(5);
        assertThat(network.plants().get(0).url()).isEqualTo("/plants/c-borage");
    }

    @Test
    void topTwentyPerSide_restCountedHidden() {
        List<ParticipantSeen> participants = new ArrayList<>();
        for (int n = 1; n <= 25; n++) {
            participants.add(new ParticipantSeen(plant("plant-" + (100 + n)), 1));
        }
        ZoneSightings seen = seen(participants, List.of());

        ZoneNetwork board = ZoneNetwork.of(seen, NO_CATALOGUE, Map.of(), LINKER, false);
        ZoneNetwork all = ZoneNetwork.of(seen, NO_CATALOGUE, Map.of(), LINKER, true);

        assertThat(board.plants()).as("every plant is listed").hasSize(25);
        assertThat(board.plants().stream().filter(Node::onBoard).map(Node::id).toList())
                .hasSize(20).endsWith("plants/plant-120");
        assertThat(board.hiddenPlants()).isEqualTo(5);
        assertThat(board.hiddenVisitors()).isZero();
        assertThat(all.plants()).hasSize(25).allSatisfy(node -> assertThat(node.onBoard()).isTrue());
        assertThat(all.hiddenPlants()).isZero();
    }

    @Test
    void seenPairWithAnEndHiddenByTheCap_isListedNotDrawn() {
        List<ParticipantSeen> participants = new ArrayList<>();
        for (int n = 1; n <= 20; n++) {
            participants.add(new ParticipantSeen(plant("plant-" + (100 + n)), 2));
        }
        EntityRef rare = plant("rare-orchid");
        participants.add(new ParticipantSeen(rare, 1));
        participants.add(new ParticipantSeen(BEE, 1));
        ZoneSightings seen = seen(participants,
                List.of(new PairSeen(BEE, rare, Map.of(InteractionKind.VISITS, 1), 1)));

        ZoneNetwork network = ZoneNetwork.of(seen, NO_CATALOGUE, Map.of(), LINKER, false);

        assertThat(network.lines()).containsExactly(new Line("insects/honey-bee", "plants/rare-orchid", Source.SEEN,
                1, Map.of("visiting", 1), null, null, false, false, null));
        assertThat(network.plants()).contains(
                new Node("plants/rare-orchid", DisplayName.of("Rare orchid"), null, 1, false, null, NetworkSide.PLANT, false, false));
        assertThat(network.visitors()).containsExactly(
                new Node("insects/honey-bee", DisplayName.of("Honey bee"), null, 1, false, null, NetworkSide.VISITOR, true, false));
        assertThat(network.hiddenPlants()).isEqualTo(1);
    }

    @Test
    void seenPairBecomesOneSeenLine_withKinds() {
        ZoneSightings seen = seen(List.of(new ParticipantSeen(BORAGE, 3), new ParticipantSeen(BEE, 3)),
                List.of(new PairSeen(BEE, BORAGE,
                        Map.of(InteractionKind.NECTAR_FROM, 2, InteractionKind.POLLEN_FROM, 1), 3)));

        ZoneNetwork network = ZoneNetwork.of(seen, NO_CATALOGUE, Map.of(), LINKER, false);

        assertThat(network.lines()).containsExactly(new Line("insects/honey-bee", "plants/borage", Source.SEEN, 3,
                Map.of("collecting nectar from", 2, "collecting pollen from", 1), null, null, false, true, null));
        assertThat(network.lines().get(0).kinds().keySet())
                .as("most-recorded kind first")
                .containsExactly("collecting nectar from", "collecting pollen from");
    }

    @Test
    void visitorPreysOnVisitor_isAnArc() {
        ZoneSightings seen = seen(List.of(new ParticipantSeen(BEE, 1), new ParticipantSeen(CRAB_SPIDER, 1)),
                List.of(new PairSeen(CRAB_SPIDER, BEE, Map.of(InteractionKind.PREYS_ON, 1), 1)));

        ZoneNetwork network = ZoneNetwork.of(seen, NO_CATALOGUE, Map.of(), LINKER, false);

        assertThat(network.lines()).singleElement().satisfies(line -> {
            assertThat(line.arc()).isTrue();
            assertThat(line.kinds()).containsExactly(Map.entry("preying on", 1));
        });
    }

    @Test
    void catalogueLineBetweenBoardNodes_isCatalogue() {
        ZoneSightings seen = seen(List.of(new ParticipantSeen(BORAGE, 1), new ParticipantSeen(BEE, 1)), List.of());
        Surroundings catalogue = catalogue(List.of(relation(BEE, BORAGE, WHY)));

        ZoneNetwork network = ZoneNetwork.of(seen, catalogue, summaries(BORAGE, BEE), LINKER, false);

        assertThat(network.lines()).containsExactly(new Line("insects/honey-bee", "plants/borage", Source.CATALOGUE,
                0, Map.of(), WHY, null, false, true, "adult drinks nectar"));
        assertThat(network.notSeenHereYet()).isEmpty();
    }

    @Test
    void inheritedLine_isInherited_namesItsOwner() {
        EntityRef hoverFly = insect("marmalade-hoverfly");
        EntityRef syrphidae = insect("syrphidae");
        ZoneSightings seen = seen(List.of(new ParticipantSeen(BORAGE, 1), new ParticipantSeen(hoverFly, 1)),
                List.of());
        Surroundings catalogue = catalogue(List.of(new Relation(hoverFly, LinkKind.DRINKS_NECTAR, BORAGE, null, syrphidae)));

        ZoneNetwork network = ZoneNetwork.of(seen, catalogue, Map.of(), LINKER, false);

        assertThat(network.lines()).singleElement().satisfies(line -> {
            assertThat(line.source()).isEqualTo(Source.INHERITED);
            assertThat(line.inherited()).isEqualTo("Syrphidae");
            assertThat(line.label()).isEqualTo("adult drinks nectar");
        });
    }

    @Test
    void catalogueNeighbourOffTheBoard_isNotSeenHereYet_capped() {
        EntityRef dill = plant("dill");
        List<Relation> relations = new ArrayList<>();
        for (int n = 1; n <= 5; n++) {
            relations.add(relation(insect("visitor-" + n), dill, n >= 4 ? WHY : null));
        }
        ZoneSightings seen = seen(List.of(new ParticipantSeen(dill, 1)), List.of());

        ZoneNetwork network = ZoneNetwork.of(seen, describedCatalogue(relations), Map.of(), LINKER, false);

        assertThat(ids(network.notSeenHereYet()))
                .as("three per board node, those with a why first")
                .containsExactly("insects/visitor-4", "insects/visitor-5", "insects/visitor-1");
        assertThat(network.notSeenHereYet()).allSatisfy(node -> {
            assertThat(node.sightings()).isZero();
            assertThat(node.side()).isEqualTo(NetworkSide.VISITOR);
            assertThat(node.onBoard()).isTrue();
        });
        assertThat(network.alsoSuggested()).allSatisfy(node -> assertThat(node.onBoard()).isFalse());
        assertThat(ids(network.alsoSuggested())).containsExactly("insects/visitor-2", "insects/visitor-3");
        assertThat(network.lines()).extracting(Line::from)
                .as("a line only to a neighbour that made the cap")
                .containsExactlyInAnyOrder("insects/visitor-4", "insects/visitor-5", "insects/visitor-1");
        assertThat(network.visitors()).as("not seen here yet is never on the board itself").isEmpty();

        List<ParticipantSeen> sixPlants = new ArrayList<>();
        List<Relation> thirtyNeighbours = new ArrayList<>();
        for (int p = 1; p <= 6; p++) {
            EntityRef plant = plant("plant-" + p);
            sixPlants.add(new ParticipantSeen(plant, 1));
            for (int n = 1; n <= 5; n++) {
                thirtyNeighbours.add(relation(insect("visitor-" + p + "-" + n), plant, null));
            }
        }
        ZoneNetwork crowded = ZoneNetwork.of(seen(sixPlants, List.of()), describedCatalogue(thirtyNeighbours),
                Map.of(), LINKER, false);

        assertThat(crowded.notSeenHereYet()).hasSize(12);
        assertThat(crowded.alsoSuggested()).hasSize(18);
        assertThat(crowded.lines()).hasSize(12);
    }

    /**
     * The plants domain links a plant to its garden program ("protected by"); the program is a plants-domain entry but
     * no plant, so it is never one to watch for, and an entry no domain describes is not either. Neither takes a place
     * in the caps from a real organism, and neither gets a line.
     */
    @Test
    void onlyDescribedOrganisms_areNotSeenHereYet() {
        EntityRef program = plant("borage-volunteer-thinning");
        EntityRef undescribed = insect("mystery-visitor");
        EntityRef swallowtail = insect("pipevine-swallowtail");
        List<Relation> relations = List.of(
                new Relation(BORAGE, LinkKind.PROTECTED_BY, program, WHY, null),
                relation(undescribed, BORAGE, WHY),
                relation(swallowtail, BORAGE, null));
        List<GraphNode> nodes = List.of(new GraphNode(BORAGE, summary(BORAGE, "Borage")),
                new GraphNode(program, new NodeSummary(program, EntityKind.GARDEN_PROGRAM, DisplayName.of("Borage volunteer thinning"), null,
                        WHY, false, null)),
                new GraphNode(undescribed, null),
                new GraphNode(swallowtail, summary(swallowtail, "Pipevine swallowtail")));
        ZoneSightings seen = seen(List.of(new ParticipantSeen(BORAGE, 1)), List.of());

        ZoneNetwork network = ZoneNetwork.of(seen, new Surroundings(GraphNodeCollection.of(nodes), RelationCollection.of(relations)), Map.of(), LINKER, false);

        assertThat(ids(network.notSeenHereYet())).containsExactly("insects/pipevine-swallowtail");
        assertThat(network.notSeenHereYet()).singleElement().satisfies(node -> {
            assertThat(node.side()).isEqualTo(NetworkSide.VISITOR);
            assertThat(node.focusable()).isTrue();
        });
        assertThat(network.alsoSuggested()).isEmpty();
        assertThat(network.lines()).extracting(Line::from, Line::to)
                .containsExactly(tuple("insects/pipevine-swallowtail", "plants/borage"));
    }

    @Test
    void organismSideOf_onlyPlantsAndVisitors() {
        assertThat(NetworkSides.organismSideOf(EntityKind.PLANT)).contains(NetworkSide.PLANT);
        assertThat(NetworkSides.organismSideOf(EntityKind.INSECT)).contains(NetworkSide.VISITOR);
        assertThat(NetworkSides.organismSideOf(EntityKind.ARACHNID)).contains(NetworkSide.VISITOR);
        assertThat(NetworkSides.organismSideOf(EntityKind.VERTEBRATE)).contains(NetworkSide.VISITOR);
        assertThat(NetworkSides.organismSideOf(EntityKind.GARDEN_PROGRAM)).isEmpty();
        assertThat(NetworkSides.organismSideOf(EntityKind.COMPOUND)).isEmpty();
    }

    /** Only "also recorded" participants: the network lists them, and the board has nothing on it to draw. */
    @Test
    void onlyAlsoRecorded_isNotDrawable() {
        ZoneNetwork soilOnly = ZoneNetwork.of(seen(List.of(new ParticipantSeen(LOAM, 2)), List.of()), NO_CATALOGUE,
                Map.of(), LINKER, false);
        ZoneNetwork withPlant = ZoneNetwork.of(seen(List.of(new ParticipantSeen(LOAM, 2),
                new ParticipantSeen(BORAGE, 1)), List.of()), NO_CATALOGUE, Map.of(), LINKER, false);

        assertThat(ids(soilOnly.alsoRecorded())).containsExactly("soil/loam");
        assertThat(soilOnly.drawable()).isFalse();
        assertThat(withPlant.drawable()).isTrue();
    }

    @Test
    void soilEnd_noLine_otherEndAlsoRecorded() {
        ZoneSightings seen = seen(List.of(new ParticipantSeen(BORAGE, 1), new ParticipantSeen(LOAM, 1)),
                List.of(new PairSeen(BORAGE, LOAM, Map.of(InteractionKind.GROWS_IN, 1), 1)));

        ZoneNetwork network = ZoneNetwork.of(seen, NO_CATALOGUE, Map.of(), LINKER, false);

        assertThat(network.lines()).isEmpty();
        assertThat(ids(network.plants())).containsExactly("plants/borage");
        assertThat(ids(network.alsoRecorded())).containsExactly("soil/loam");
    }

    @Test
    void unknownParticipant_drawnDashedFromItsRef() {
        EntityRef apoidea = insect("apoidea");
        ZoneSightings seen = seen(List.of(new ParticipantSeen(apoidea, 2), new ParticipantSeen(BEE, 1)), List.of());

        ZoneNetwork network = ZoneNetwork.of(seen, NO_CATALOGUE, summaries(BEE), LINKER, false);

        assertThat(network.visitors()).containsExactly(
                new Node("insects/apoidea", DisplayName.of("Apoidea"), null, 2, false, null, NetworkSide.VISITOR, true, false),
                new Node("insects/honey-bee", DisplayName.of("honey-bee"), null, 1, true, "/insects/honey-bee", NetworkSide.VISITOR,
                        true, true));
    }

    @Test
    void emptyZone_emptyNetwork() {
        ZoneNetwork network = ZoneNetwork.of(seen(List.of(), List.of()), NO_CATALOGUE, Map.of(), LINKER, false);

        assertThat(network).isEqualTo(new ZoneNetwork(List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), 0, 0));
    }
}
