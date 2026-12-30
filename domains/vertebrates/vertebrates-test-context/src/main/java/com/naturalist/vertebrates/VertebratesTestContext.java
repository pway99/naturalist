package com.naturalist.vertebrates;

import com.naturalist.catalog.CatalogContribution;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;
import com.naturalist.vertebrates.catalog.VertebratesCatalogContribution;

/**
 * Pre-wired, in-memory read surface for the vertebrates domain, for other domains' tests. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives once, in vertebrates-core's
 * {@code VertebratesTestContextInternal} plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes.
 *
 * <p>Test data goes into the supplied database through the domain's {@code *TestEntitySource} classes.
 */
public final class VertebratesTestContext {

    private static final Observer observer = Observer.forClass(VertebratesTestContext.class);

    private final TestGraph graph;

    private VertebratesTestContext(TestGraph graph) {
        this.graph = graph;
    }

    public static VertebratesTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new VertebratesTestContext(TestGraph.create(db));
    }

    public VertebrateQuery vertebrateQuery() {
        return graph.get(VertebrateQuery.class);
    }

    /** What vertebrates adds to the cross-domain catalog. */
    public CatalogContribution catalogContribution() {
        return graph.get(VertebratesCatalogContribution.class);
    }
}
