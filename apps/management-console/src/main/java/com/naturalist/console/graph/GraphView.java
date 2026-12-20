package com.naturalist.console.graph;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRefLinker;
import com.naturalist.catalog.GraphNode;
import com.naturalist.catalog.Neighbourhood;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static com.naturalist.observability.Rules.only;

/**
 * The JSON shape of a {@link Neighbourhood}: what {@code GET /graph} answers and what the home page
 * embeds, so the page and the endpoint draw from one shape. Jackson writes it; nothing is hand-built.
 *
 * <p>Scoped to one of the viewer's zones ({@link ZoneOverlay}), it also carries the zone and the viewer's own sighting
 * counts there. Unscoped, those are null and left out of the JSON, so an unscoped answer is the public graph as it
 * always was.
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
     * @param seenHere     the viewer's sightings in the zone it took part in, 0 when none; null when not scoped
     */
    public record Node(String id, @Nullable String kind, String label, @Nullable String scientificName,
                       @Nullable Description description, boolean known, boolean focusable,
                       @Nullable String url, @JsonInclude(JsonInclude.Include.NON_NULL) @Nullable Integer seenHere) {

        /** This node with the viewer's sightings of it in the zone. */
        public Node withSeenHere(Integer seenHere) {
            return new Node(id, kind, label, scientificName, description, known, focusable, url, seenHere);
        }
    }

    /**
     * @param inherited the label of the genus or family that owns the link when it was re-sourced to a
     *                  species, else null
     * @param seen      the viewer's sightings in the zone with any interaction between the two ends, 0 when none;
     *                  null when not scoped
     */
    public record Link(String from, String to, String label, @Nullable Description why,
                       @Nullable String inherited,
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
     * A broken node or link our own graph handed over is counted at WARN and left out, so the rest still draws;
     * only what the view cannot be built without (the neighbourhood, its focus and lists, the linker) throws.
     */
    public static GraphView of(Neighbourhood neighbourhood, EntityRefLinker linker) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .notNull(linker, "linker")
                .readModel(neighbourhood, "neighbourhood", only(Neighbourhood::focus))
                .whenNotNull(neighbourhood, n -> n
                        .notNull(neighbourhood.nodes(), "nodes")
                        .notNull(neighbourhood.relations(), "relations")))
                .throwWhenInvalid();
        methodObserver.arguments(i -> i.isTrue(neighbourhood, Neighbourhood::focusFirst, "focusFirst"))
                .observe(Level.WARN);

        Map<EntityRef, String> labels = new HashMap<>();
        Set<EntityRef> drawn = new HashSet<>();
        List<Node> nodes = new ArrayList<>();
        neighbourhood.nodes().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, node) -> s.valueObject(node, "node")))
                .forEach(node -> {
                    nodes.add(nodeOf(node, linker));
                    drawn.add(node.ref());
                    NodeSummary summary = node.summary();
                    if (summary != null) labels.put(node.ref(), summary.label());
                });
        List<Link> links = new ArrayList<>();
        neighbourhood.relations().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, relation) -> s.valueObject(relation, "relation")))
                .filter(methodObserver.validState(Level.WARN, (s, relation) -> s.isTrue(
                        drawn.contains(relation.from()) && drawn.contains(relation.to()), "relationEndsAreNodes")))
                .forEach(relation -> links.add(new Link(idOf(relation.from()), idOf(relation.to()), relation.label(),
                        relation.why(), inheritedLabel(relation.inheritedFrom(), labels), null)));
        return new GraphView(idOf(neighbourhood.focus()), List.copyOf(nodes), List.copyOf(links), null);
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

    /** A node kind as the legend and the side panel name it. */
    public static String kindName(@Nullable String kind) {
        if (kind == null) return "Entry";
        return switch (kind) {
            case "insect" -> "Insect";
            case "plant" -> "Plant";
            case "compound" -> "Compound";
            case "garden-program" -> "Garden program";
            default -> "Entry";
        };
    }

    /** {@code domain/slug}, the id a node carries and {@code ?focus=} takes. */
    public static String idOf(EntityRef ref) {
        observer.arguments("idOf", i -> i.valueObject(ref, "ref")).throwWhenInvalid();
        return ref.domain().value() + "/" + NamedValues.value(ref.name());
    }

    private static Node nodeOf(GraphNode node, EntityRefLinker linker) {
        return nodeOf(node.ref(), node.summary(), linker);
    }

    /** The node for {@code ref}: as its domain describes it, or read from its slug when no domain does. */
    static Node nodeOf(EntityRef ref, @Nullable NodeSummary summary, EntityRefLinker linker) {
        observer.arguments("nodeOf", i -> i
                .valueObject(ref, "ref")
                .valueObjectOrNull(summary, "summary")
                .notNull(linker, "linker"))
                .throwWhenInvalid();
        if (summary == null) {
            // not catalogued yet, and still somewhere to go: an entry of a domain that names its uncatalogued species
            // or compounds can be the focus, drawn from the links that reach it
            String kind = naturalKind(ref);
            return new Node(idOf(ref), kind, readable(ref.displayLabel()), null, null, false, kind != null, null,
                    null);
        }
        return new Node(idOf(ref), summary.kind(), summary.label(), summary.scientificName(),
                summary.description(), true, Boolean.TRUE.equals(summary.focusable()), linker.linkFor(ref), null);
    }

    /**
     * An uncatalogued entry still colours by its domain, and can be the focus; null for a domain with no natural kind.
     */
    private static @Nullable String naturalKind(EntityRef ref) {
        return switch (ref.domain().value()) {
            case "plants" -> "plant";
            case "insects" -> "insect";
            case "chemistry" -> "compound";
            default -> null;
        };
    }

    /** A slug read as words for an entry no domain describes: hyphens as spaces, the first letter upper-cased. */
    private static String readable(String slug) {
        String words = slug.replace('-', ' ');
        return words.isEmpty() ? words : words.substring(0, 1).toUpperCase(Locale.ROOT) + words.substring(1);
    }

    /** The owner's label when it is a node, else its slug with the first letter capitalised. */
    private static @Nullable String inheritedLabel(@Nullable EntityRef owner, Map<EntityRef, String> labels) {
        if (owner == null) return null;
        String label = labels.get(owner);
        if (label != null) return label;
        String slug = owner.displayLabel();
        return slug.isEmpty() ? slug : slug.substring(0, 1).toUpperCase(Locale.ROOT) + slug.substring(1);
    }
}
