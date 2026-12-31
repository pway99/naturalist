package com.naturalist.catalog;

import com.naturalist.observability.Observer;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The relationship graph as the naturalist app reads it: the same {@link GraphQuery} as the console's, except that an
 * entry the app has a page for links there ({@link AppRefLinker}) and every other entry links to the console page. So
 * the app opens what it can show itself, and nothing else changes for the console's own graph.
 */
@Component
class AppGraphQuery {

    private static final Observer observer = Observer.forClass(AppGraphQuery.class);

    private final GraphQuery graphQuery;

    AppGraphQuery(RelationshipGraph graph, EntityRefLinker consoleLinker, List<AppRefLinker> appLinkers,
                  SightingLinker sightings) {
        List<AppRefLinker> linkers = List.copyOf(appLinkers);
        this.graphQuery = new GraphQuery(graph, ref -> linkers.stream()
                .map(linker -> linker.appLinkFor(ref))
                .filter(Objects::nonNull)
                .findFirst()
                .orElseGet(() -> consoleLinker.linkFor(ref)), sightings);
    }

    /** {@link GraphQuery#around}, with the app's links. */
    Optional<RelationshipView> around(String focus) {
        observer.arguments("around", i -> i
                .notNull(focus, "focus")
                .maxLength(focus, GraphFocus.MAX_LENGTH, "focus")
                .isTrue(focus, GraphFocus::wellFormed, "focusShape"))
                .throwWhenInvalid();
        return graphQuery.around(focus);
    }

    /** {@link GraphQuery#featured}, with the app's links. */
    Optional<RelationshipView> featured() {
        return graphQuery.featured();
    }
}
