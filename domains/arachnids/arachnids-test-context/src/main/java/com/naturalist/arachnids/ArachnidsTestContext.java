package com.naturalist.arachnids;

import com.naturalist.arachnids.catalog.ArachnidsCatalogContribution;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * Pre-wired, in-memory read surface for the arachnids domain, for other domains' tests. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives once, in arachnids-core's
 * {@code ArachnidsTestContextInternal} plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes.
 *
 * <p>Test data goes into the supplied database through the domain's {@code *TestEntitySource} classes.
 */
public final class ArachnidsTestContext {

    private static final Observer observer = Observer.forClass(ArachnidsTestContext.class);

    private final TestGraph graph;

    private ArachnidsTestContext(TestGraph graph) {
        this.graph = graph;
    }

    public static ArachnidsTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new ArachnidsTestContext(TestGraph.create(db));
    }

    public ArachnidQuery arachnidQuery() {
        return graph.get(ArachnidQuery.class);
    }

    /** What arachnids adds to the cross-domain catalog. */
    public CatalogContribution catalogContribution() {
        return graph.get(ArachnidsCatalogContribution.class);
    }
}
