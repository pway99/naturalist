package com.naturalist.sensors;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * Pre-wired, in-memory read surface for the sensors bounded context, exposing the {@link SensorsQuery}. A
 * facade over one {@link TestGraph} per {@link #create} call: the wiring lives once, in sensors-core's
 * {@code SensorsTestContextInternal} plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes.
 *
 * <p>Test data goes into the supplied database through the sensors {@code *TestEntitySource} classes; do not
 * grow write methods on this class.
 */
public class SensorsTestContext {

    private static final Observer observer = Observer.forClass(SensorsTestContext.class);

    private final TestGraph graph;

    private SensorsTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
    }

    public static SensorsTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new SensorsTestContext(db);
    }

    public SensorsQuery sensorsQuery() {
        return graph.get(SensorsQuery.class);
    }
}
