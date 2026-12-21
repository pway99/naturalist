package com.naturalist.catalog;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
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
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.only;

/**
 * A {@link Neighbourhood} as a reader sees it: every entry named and kinded in words, every link in words. What the
 * console's home page draws and what the naturalist app's API answers, so both draw from one shape (ADR-030 D4).
 *
 * @param focus the id of the entry at the centre, {@code domain/slug}; its node comes first
 */
public record RelationshipView(String focus, List<RelationshipNode> nodes, List<RelationshipLink> links)
        implements ReadModel {

    private static final Observer observer = Observer.forClass(RelationshipView.class);

    /**
     * A broken node or link our own graph handed over is counted at WARN and left out, so the rest still draws; only
     * what the view cannot be built without (the neighbourhood, its focus and lists, the linker) throws.
     */
    public static RelationshipView of(Neighbourhood neighbourhood, EntityRefLinker linker) {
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
        List<RelationshipNode> nodes = new ArrayList<>();
        neighbourhood.nodes().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, node) -> s.valueObject(node, "node")))
                .forEach(node -> {
                    nodes.add(RelationshipNode.of(node.ref(), node.summary(), linker));
                    drawn.add(node.ref());
                    NodeSummary summary = node.summary();
                    if (summary != null) labels.put(node.ref(), summary.label());
                });
        List<RelationshipLink> links = new ArrayList<>();
        neighbourhood.relations().stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, relation) -> s.valueObject(relation, "relation")))
                .filter(methodObserver.validState(Level.WARN, (s, relation) -> s.isTrue(
                        drawn.contains(relation.from()) && drawn.contains(relation.to()), "relationEndsAreNodes")))
                .forEach(relation -> links.add(new RelationshipLink(RelationshipNode.idOf(relation.from()),
                        RelationshipNode.idOf(relation.to()), relation.label(), relation.why(),
                        inheritedLabel(relation.inheritedFrom(), labels))));
        return new RelationshipView(RelationshipNode.idOf(neighbourhood.focus()), List.copyOf(nodes),
                List.copyOf(links));
    }

    /** True when the first node is the focus; vacuously true while the nodes are missing (counted on their own). */
    public boolean focusFirst() {
        if (nodes == null || nodes.isEmpty()) return nodes == null;
        RelationshipNode first = nodes.getFirst();
        return first != null && first.id().equals(focus);
    }

    /** True when both ends of every link are nodes; vacuously true while either list is missing. */
    public boolean linkEndsAreNodes() {
        if (nodes == null || links == null) return true;
        Set<String> ids = new HashSet<>();
        for (RelationshipNode node : nodes) {
            if (node != null) ids.add(node.id());
        }
        for (RelationshipLink link : links) {
            if (link != null && !(ids.contains(link.from()) && ids.contains(link.to()))) return false;
        }
        return true;
    }

    /** The owner's label when it is a node, else its slug with the first letter capitalised. */
    private static @Nullable String inheritedLabel(@Nullable EntityRef owner, Map<EntityRef, String> labels) {
        if (owner == null) return null;
        String label = labels.get(owner);
        if (label != null) return label;
        String slug = owner.displayLabel();
        return slug.isEmpty() ? slug : slug.substring(0, 1).toUpperCase(Locale.ROOT) + slug.substring(1);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(focus, "focus")
                .valueObjectCollection(nodes, "nodes")
                .valueObjectCollection(links, "links")
                .isTrue(focusFirst(), "focusFirst")
                .isTrue(linkEndsAreNodes(), "linkEndsAreNodes");
    }
}
