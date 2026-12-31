package com.naturalist.catalog;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Optional;

/**
 * The relationship graph as a reader sees it: the {@link RelationshipView} around an entry named by
 * {@code <domain>/<slug>}. The one query behind the console's {@code /graph} and home page and the naturalist app's
 * {@code /api/v1/graph} (ADR-030 D4).
 */
public final class GraphQuery {

    private static final Observer observer = Observer.forClass(GraphQuery.class);

    private final RelationshipGraph graph;
    private final EntityRefLinker linker;
    private final SightingLinker sightings;

    public GraphQuery(RelationshipGraph graph, EntityRefLinker linker, SightingLinker sightings) {
        observer.arguments("constructor", i -> i
                .notNull(graph, "graph")
                .notNull(linker, "linker")
                .notNull(sightings, "sightings"))
                .throwWhenInvalid();
        this.graph = graph;
        this.linker = linker;
        this.sightings = sightings;
    }

    /**
     * The view around the entry {@code focus} names, empty when no focusable entry has that name. The edges check
     * the focus as given (its length and {@link GraphFocus#wellFormed shape}) before they ask; a focus that resolves
     * to a broken ref is ours to fix, counted at WARN, and answered empty.
     */
    public Optional<RelationshipView> around(String focus) {
        MethodObserver methodObserver = observer.forMethod("around");
        methodObserver.arguments(i -> i
                .notNull(focus, "focus")
                .maxLength(focus, GraphFocus.MAX_LENGTH, "focus")
                .isTrue(focus, GraphFocus::wellFormed, "focusShape"))
                .throwWhenInvalid();
        Optional<EntityRef> resolved = GraphFocus.resolve(graph, focus);
        // a stale link, or a slug no link touches: expected traffic
        if (methodObserver.state(s -> s.isPresent(resolved, "focusResolvable")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        if (methodObserver.state(s -> s.valueObject(resolved.get(), "resolvedFocus")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(RelationshipView.of(graph.around(resolved.get()), linker, sightings));
    }

    /**
     * The view the home page opens on when no focus is asked for ({@link GraphFocus#DEFAULT}). Empty only when the
     * catalog has lost that entry, which the caller counts.
     */
    public Optional<RelationshipView> featured() {
        return around(GraphFocus.DEFAULT);
    }
}
