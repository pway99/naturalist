package com.naturalist.zone;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * Pre-wired, in-memory surface for the zone bounded context, exposing the {@link ZoneQuery} and the
 * {@link ZoneCommand}. A facade over one {@link TestGraph} per {@link #create} call: the wiring lives once, in zone-core's
 * {@code ZoneTestContextInternal} plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes.
 *
 * <p>Test data goes into the supplied database through the zone {@code *TestEntitySource} classes; do not
 * grow write methods on this class.
 */
public class ZoneTestContext {

    private static final Observer observer = Observer.forClass(ZoneTestContext.class);

    private final TestGraph graph;

    private ZoneTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
    }

    public static ZoneTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new ZoneTestContext(db);
    }

    public ZoneQuery zoneQuery() {
        return graph.get(ZoneQuery.class);
    }

    public ZoneCommand zoneCommand() {
        return graph.get(ZoneCommand.class);
    }
}
