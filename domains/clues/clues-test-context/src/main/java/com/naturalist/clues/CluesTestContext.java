package com.naturalist.clues;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * The clues over the test catalogue and EOL's sample records, for other modules' tests. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives once, in clues-core's {@code CluesTestContextInternal}
 * plus the graph's reflection over the organism domains and EOL. {@link #clueQuery} returns what the graph builds,
 * already traced.
 *
 * <p>Test data goes into the supplied database through the {@code *TestEntitySource} classes of the domains the clues
 * are drawn from.
 */
public final class CluesTestContext {

    private static final Observer observer = Observer.forClass(CluesTestContext.class);

    private final TestGraph graph;

    private CluesTestContext(TestGraph graph) {
        this.graph = graph;
    }

    public static CluesTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new CluesTestContext(TestGraph.create(db));
    }

    public ClueQuery clueQuery() {
        return graph.get(ClueQuery.class);
    }
}
