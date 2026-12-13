package com.naturalist.console.graph;

import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.RelationshipGraph;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.regex.Pattern;

/** Reads a {@code ?focus=<domain>/<slug>} parameter, as {@code /graph} and the home page both take it. */
public final class GraphFocus {

    private static final Observer observer = Observer.forClass(GraphFocus.class);

    /** Where the home page starts when no focus, or no resolvable one, is asked for. */
    public static final String DEFAULT = "insects/battus-philenor";

    /** The longest {@code focus} either edge reads; anything longer is refused as given. */
    public static final int MAX_LENGTH = 200;

    private static final Pattern SHAPE = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*/[a-z0-9]+(-[a-z0-9]+)*$");

    private GraphFocus() {
    }

    /** Whether {@code focus} has the {@code <domain>/<slug>} shape, both parts kebab-case; the edges check it as given. */
    public static boolean wellFormed(@Nullable String focus) {
        return focus != null && SHAPE.matcher(focus).matches();
    }

    /**
     * The entry a well-formed {@code focus} names, empty when no focusable entry has that name. The edges check
     * the focus as given (its length and {@link #wellFormed shape}) before they ask.
     */
    public static Optional<EntityRef> resolve(RelationshipGraph graph, String focus) {
        observer.arguments("resolve", i -> i
                .notNull(graph, "graph")
                .notNull(focus, "focus")
                .isTrue(focus, GraphFocus::wellFormed, "focusShape"))
                .throwWhenInvalid();
        int slash = focus.indexOf('/');
        return graph.resolve(focus.substring(0, slash), focus.substring(slash + 1));
    }
}
