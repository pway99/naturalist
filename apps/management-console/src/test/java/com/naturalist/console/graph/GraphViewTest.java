package com.naturalist.console.graph;

import com.naturalist.catalog.RelationshipNode;
import com.naturalist.catalog.RelationshipView;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphNode;
import com.naturalist.catalog.GraphNodeCollection;
import com.naturalist.catalog.Neighbourhood;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.catalog.RelationCollection;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.fieldnotes.Description;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** {@link GraphView#of}: what it draws from a neighbourhood, and what it leaves out of a broken one. */
class GraphViewTest {

    private static final EntityRefLinker LINKER = ref -> "/somewhere";

    private final EntityRef swallowtail = new EntityRef(new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));
    private final EntityRef pipevine = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aristolochia-californica"));
    private final EntityRef buckeye = new EntityRef(new PlantsDomain(), PlantSpeciesName.of("aesculus-californica"));

    private final GraphNode focusNode = new GraphNode(swallowtail,
            new NodeSummary(swallowtail, "insect", "Pipevine swallowtail", null, null, true, null));

    @Test
    void of_anUncataloguedNode_readsItsSlugAsWords() {
        GraphView view = view(new Neighbourhood(swallowtail, GraphNodeCollection.of(List.of(focusNode, new GraphNode(buckeye, null))),
                RelationCollection.of(List.of(new Relation(swallowtail, "adult drinks nectar", buckeye, null, null)))), LINKER);

        GraphView.Node node = view.node("plants/aesculus-californica");
        assertThat(node).isNotNull();
        assertThat(node.label()).isEqualTo("Aesculus californica");
        assertThat(node.known()).isFalse();
        assertThat(node.url()).isNull();
    }

    @Test
    void nodeOf_aBrokenSummary_throws() {
        NodeSummary unlabelled = new NodeSummary(pipevine, "plant", null, null, null, true, null);

        assertThatThrownBy(() -> GraphView.nodeOf(pipevine, unlabelled, LINKER))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void of_anUncataloguedNodeOfANaturalKind_isFocusable() {
        EntityRef nowhere = new EntityRef(() -> "fungi", PlantSpeciesName.of("amanita-muscaria"));
        GraphView view = view(new Neighbourhood(swallowtail,
                GraphNodeCollection.of(List.of(focusNode, new GraphNode(buckeye, null), new GraphNode(nowhere, null))),
                RelationCollection.of(List.of(new Relation(swallowtail, "adult drinks nectar", buckeye, null, null),
                        new Relation(swallowtail, "meets", nowhere, null, null)))), LINKER);

        assertThat(view.node("plants/aesculus-californica").focusable()).isTrue();
        assertThat(view.node("fungi/amanita-muscaria").focusable()).isFalse();
    }

    @Test
    void of_aLinkToANodeThatIsNotDrawn_orABrokenLink_isLeftOut() {
        Relation drawn = new Relation(swallowtail, "larva eats", pipevine, null, null);
        Relation dangling = new Relation(swallowtail, "adult drinks nectar", buckeye, null, null);
        Relation unlabelled = new Relation(swallowtail, null, pipevine, null, null);

        GraphView view = view(new Neighbourhood(swallowtail,
                GraphNodeCollection.of(List.of(focusNode, new GraphNode(pipevine, null))), RelationCollection.of(List.of(drawn, dangling, unlabelled))), LINKER);

        assertThat(view.links()).extracting(GraphView.Link::label).containsExactly("larva eats");
        assertThat(view.nodes()).hasSize(2);
    }

    @Test
    void of_withoutAView_orIdOfABrokenRef_throws() {
        assertThatThrownBy(() -> GraphView.of(null)).isInstanceOf(InvariantViolationException.class);
        assertThatThrownBy(() -> RelationshipNode.idOf(new EntityRef(null, InsectSpeciesName.of("battus-philenor"))))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void node_null_isNoNode() {
        GraphView view = view(new Neighbourhood(swallowtail, GraphNodeCollection.of(List.of(focusNode)), RelationCollection.empty()), LINKER);

        assertThat(view.node(null)).isNull();
    }

    @Test
    void entryWithAPhoto_writesItsId() {
        PhotoId photo = PhotoId.create();
        GraphNode pictured = new GraphNode(swallowtail,
                new NodeSummary(swallowtail, "insect", "Pipevine swallowtail", null, null, true, photo));
        GraphView view = view(new Neighbourhood(swallowtail, GraphNodeCollection.of(List.of(pictured)), RelationCollection.empty()), LINKER);

        assertThat(view.nodes().getFirst().photo()).isEqualTo(photo);
        assertThat(view.nodes().getFirst().withSeenHere(2).photo()).isEqualTo(photo);
        assertThat(JsonMapper.builder().build().writeValueAsString(view))
                .contains("\"photo\":\"" + NamedValues.value(photo) + "\"");
    }

    @Test
    void graphView_withoutOverlay_jsonUnchanged() {
        Relation eats = new Relation(swallowtail, "larva eats", pipevine,
                new Description("p", "e", "s", "u"), null);
        Relation nectar = new Relation(swallowtail, "adult drinks nectar", buckeye, null, pipevine);
        GraphView view = view(new Neighbourhood(swallowtail, GraphNodeCollection.of(List.of(focusNode,
                new GraphNode(pipevine, new NodeSummary(pipevine, "plant", "Pipevine", "Aristolochia californica",
                        null, true, null)),
                new GraphNode(buckeye, null))), RelationCollection.of(List.of(eats, nectar))), LINKER);

        // the JSON as it was before a zone could scope the graph: an unscoped view writes not one byte more
        assertThat(JsonMapper.builder().build().writeValueAsString(view)).isEqualTo(SNAPSHOT);
    }

    /**
     * {@code GET /graph}'s JSON for this neighbourhood, recorded before the zone overlay existed; the uncatalogued
     * buckeye became focusable when a not-catalogued entry could be the focus (2026-12-17).
     */
    private static final String SNAPSHOT = "{\"focus\":\"insects/battus-philenor\",\"nodes\":["
            + "{\"id\":\"insects/battus-philenor\",\"kind\":\"insect\",\"label\":\"Pipevine swallowtail\","
            + "\"scientificName\":null,\"description\":null,\"known\":true,\"focusable\":true,\"url\":\"/somewhere\"},"
            + "{\"id\":\"plants/aristolochia-californica\",\"kind\":\"plant\",\"label\":\"Pipevine\","
            + "\"scientificName\":\"Aristolochia californica\",\"description\":null,\"known\":true,\"focusable\":true,"
            + "\"url\":\"/somewhere\"},"
            + "{\"id\":\"plants/aesculus-californica\",\"kind\":\"plant\",\"label\":\"Aesculus californica\","
            + "\"scientificName\":null,\"description\":null,\"known\":false,\"focusable\":true,\"url\":null}],"
            + "\"links\":[{\"from\":\"insects/battus-philenor\",\"to\":\"plants/aristolochia-californica\","
            + "\"label\":\"larva eats\",\"why\":{\"preschool\":\"p\",\"elementary\":\"e\",\"secondary\":\"s\","
            + "\"university\":\"u\"},\"inherited\":null},"
            + "{\"from\":\"insects/battus-philenor\",\"to\":\"plants/aesculus-californica\","
            + "\"label\":\"adult drinks nectar\",\"why\":null,\"inherited\":\"Pipevine\"}]}";

    @Test
    void of_aViewWhoseFocusNodeWasLeftOut_stillDrawsTheRest() {
        GraphNode brokenFocus = new GraphNode(swallowtail,
                new NodeSummary(swallowtail, "insect", null, null, null, true, null));

        GraphView view = view(new Neighbourhood(swallowtail,
                GraphNodeCollection.of(List.of(brokenFocus, new GraphNode(buckeye, null))), RelationCollection.empty()), LINKER);

        assertThat(view.focus()).isEqualTo("insects/battus-philenor");
        assertThat(view.nodes()).extracting(GraphView.Node::id).containsExactly("plants/aesculus-californica");
    }

    @Test
    void of_aViewWithoutItsLinks_isRefused() {
        assertThatThrownBy(() -> GraphView.of(new RelationshipView("insects/battus-philenor", List.of(), null)))
                .isInstanceOf(InvariantViolationException.class).hasMessageContaining("view.links");
    }

    private static GraphView view(Neighbourhood neighbourhood, EntityRefLinker linker) {
        return GraphView.of(RelationshipView.of(neighbourhood, linker));
    }
}
