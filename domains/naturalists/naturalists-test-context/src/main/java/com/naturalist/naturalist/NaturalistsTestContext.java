package com.naturalist.naturalist;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * Pre-wired, in-memory surface for the naturalists domain, exposing the {@link NaturalistQuery} and the
 * {@link NaturalistCommand}. A facade over one {@link TestGraph} per {@link #create} call: the wiring lives once, in
 * naturalists-core's {@code NaturalistsTestContextInternal} plus the graph's reflection over the
 * {@code @DomainService} and {@code @MockDomainService} classes. The domain reaches no outside-world port, so there is
 * nothing for the caller to supply but the database.
 *
 * <p>Test data goes into the supplied database through {@code NaturalistTestEntitySource}; do not grow write methods
 * on this class.
 */
public class NaturalistsTestContext {

    private static final Observer observer = Observer.forClass(NaturalistsTestContext.class);

    private final TestGraph graph;

    private NaturalistsTestContext(TestGraph graph) {
        this.graph = graph;
    }

    public static NaturalistsTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new NaturalistsTestContext(TestGraph.create(db));
    }

    public NaturalistQuery naturalistQuery() {
        return graph.get(NaturalistQuery.class);
    }

    public NaturalistCommand naturalistCommand() {
        return graph.get(NaturalistCommand.class);
    }
}
