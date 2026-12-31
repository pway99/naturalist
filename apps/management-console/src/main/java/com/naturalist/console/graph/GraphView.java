package com.naturalist.console.graph;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityKind;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.Neighbourhood;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.RelationshipNode;
import com.naturalist.catalog.RelationshipView;
import com.naturalist.catalog.SightingLinker;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.List;

import static com.naturalist.observability.Rules.only;

/**
 * The JSON shape of a {@link Neighbourhood}: what {@code GET /graph} answers and what the home page
 * embeds, so the page and the endpoint draw from one shape. Jackson writes it; nothing is hand-built.
 *
 * <p>Scoped to one of the viewer's zones ({@link ZoneOverlay}), it also carries the zone and the viewer's own sighting
 * counts there. Unscoped, those are null and left out of the JSON, so an unscoped answer is the public graph
 * alone.
 *
 * @param zone the zone the counts are from, or null when the graph is not scoped to one
 */
public record GraphView(String focus, List<Node> nodes, List<Link> links,
                        @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Zone zone) {

    private static final Observer observer = Observer.forClass(GraphView.class);

    /**
     * @param id           {@code domain/slug}
     * @param url          the detail page, or null when no domain describes or links the entry
     * @param scientificName null when the entry has none
     * @param description  null when the entry is unknown or carries none
     * @param photo        a photo of the entry, its tile served at {@code /photos/{photo}/tile}; null, and left out of the
     *                     JSON, when it has none
     * @param sightingUrl  where a naturalist records seeing the entry; null, and left out of the JSON, when it cannot be
     *                     recorded
     * @param seenHere     the viewer's sightings in the zone it took part in, 0 when none; null when not scoped
     */
    public record Node(String id, @Nullable EntityKind kind, DisplayName label, @Nullable ScientificName scientificName,
                       @Nullable Description description, boolean known, boolean focusable,
                       @Nullable String url, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable PhotoId photo,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable String sightingUrl,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Integer seenHere) {

        /** This node with the viewer's sightings of it in the zone. */
        public Node withSeenHere(Integer seenHere) {
            return new Node(id, kind, label, scientificName, description, known, focusable, url, photo,
                    sightingUrl, seenHere);
        }
    }

    /**
     * @param inherited the label of the genus or family that owns the link when it was re-sourced to a
     *                  species, else null
     * @param seen      the viewer's sightings in the zone with any interaction between the two ends, 0 when none;
     *                  null when not scoped
     */
    public record Link(String from, String to, String label, @Nullable Description why,
                       @Nullable DisplayName inherited,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Integer seen) {

        /** This link with the viewer's sightings of its pair in the zone. */
        public Link withSeen(Integer seen) {
            return new Link(from, to, label, why, inherited, seen);
        }
    }

    /**
     * The zone a scoped graph counts in.
     *
     * @param id   the zone's id, as {@code ?zone=} takes it
     * @param name the zone's name, as its owner wrote it
     */
    public record Zone(String id, String name) {
    }

    /**
     * The kernel's view in the console's JSON shape, unscoped: the same nodes and links, without the kind words. The
     * kernel left out what was broken, so its nodes and links are valid. Whether the focus comes first is not asked: a
     * broken focus node is left out too, and the rest still draws.
     */
    public static GraphView of(RelationshipView view) {
        observer.arguments("of", i -> i
                .readModel(view, "view", only(RelationshipView::focus, RelationshipView::nodes, RelationshipView::links)))
                .throwWhenInvalid();
        List<Node> nodes = view.nodes().stream().map(GraphView::nodeOf).toList();
        List<Link> links = view.links().stream()
                .map(link -> new Link(link.from(), link.to(), link.label(), link.why(), link.inherited(), null))
                .toList();
        return new GraphView(view.focus(), nodes, links, null);
    }

    /** The node with this id, or null when the graph has none; the home page's link list reads labels here. */
    public @Nullable Node node(String id) {
        if (observer.arguments("node", i -> i.notNull(id, "id")).observe(Level.WARN).isNotValid()) {
            return null;
        }
        for (Node node : nodes) {
            if (node.id().equals(id)) return node;
        }
        return null;
    }

    /** The node for {@code ref}: as its domain describes it, or read from its slug when no domain does. */
    static Node nodeOf(EntityRef ref, @Nullable NodeSummary summary, EntityRefLinker linker,
                       SightingLinker sightings) {
        observer.arguments("nodeOf", i -> i
                .valueObject(ref, "ref")
                .valueObjectOrNull(summary, "summary")
                .notNull(linker, "linker")
                .notNull(sightings, "sightings"))
                .throwWhenInvalid();
        return nodeOf(RelationshipNode.of(ref, summary, linker, sightings));
    }

    private static Node nodeOf(RelationshipNode node) {
        return new Node(node.id(), node.kind(), node.label(), node.scientificName(), node.description(), node.known(),
                node.focusable(), node.url(), node.photo(), node.sightingUrl(), null);
    }
}
