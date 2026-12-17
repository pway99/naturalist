package com.naturalist.authority.eol;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.authority.eol.traits.EolTraitQuery;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * Pre-wired, in-memory read surface for EOL: the Dynamic Hierarchy ({@link EolHierarchyQuery}) and TraitBank
 * ({@link EolTraitQuery}) over the seed slice. A facade over one {@link TestGraph} per {@link #create} call: the
 * wiring lives once, in eol-core's test contexts plus the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes. Each accessor returns what the graph builds, already traced.
 *
 * <p>Test data goes into the supplied database through the EOL {@code *TestEntitySource} classes; do not grow
 * write methods on this class.
 */
public class EolTestContext {

    private static final Observer observer = Observer.forClass(EolTestContext.class);

    private final TestGraph graph;

    private EolTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
    }

    public static EolTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new EolTestContext(db);
    }

    public EolHierarchyQuery hierarchy() {
        return graph.get(EolHierarchyQuery.class);
    }

    public EolTraitQuery traits() {
        return graph.get(EolTraitQuery.class);
    }

    public EolRankSource rankSource() {
        return graph.get(EolRankSource.class);
    }
}
