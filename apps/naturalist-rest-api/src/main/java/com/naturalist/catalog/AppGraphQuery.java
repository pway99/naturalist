package com.naturalist.catalog;

import com.naturalist.observability.Observer;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * The relationship graph as the naturalist app reads it: the same {@link GraphQuery} as the console's, except that an
 * entry the app has a page for links there and every other entry links to the console page ({@link AppLinks}). So
 * the app opens what it can show itself, and nothing else changes for the console's own graph.
 */
@Component
class AppGraphQuery {

    private static final Observer observer = Observer.forClass(AppGraphQuery.class);

    private final GraphQuery graphQuery;

    AppGraphQuery(RelationshipGraph graph, EntityRefLinker consoleLinker, List<AppRefLinker> appLinkers,
                  SightingLinker sightings) {
        this.graphQuery = new GraphQuery(graph, new AppLinks(consoleLinker, appLinkers)::linkFor, sightings);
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
