package com.naturalist.clades;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.events.DomainEvents;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

import java.time.Clock;

/**
 * Pre-wired, in-memory clades and tree of life, for other domains' tests and external adapters. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives in clades-core's {@code CladesTestContextInternal},
 * EOL's and library's contexts, and the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes. {@link #treeOfLifeQuery()} is library's port, implemented in clades-core over
 * the clades seed and EOL's in-memory seed slice.
 *
 * <p>It chooses the graph's {@link Clock} and {@link DomainEvents}, the UTC system clock and delivery on the publishing
 * thread: on a classpath that holds ecology's context beside EOL's and clades', such as an organism console's, two
 * contexts provide each, and the graph refuses to pick between them.
 *
 * <p>Not a JUnit extension — consumers needing per-method reset wrap a {@code NaturalistTestExtension}
 * alongside this context.
 */
public class CladesTestContext {

    private static final Observer observer = Observer.forClass(CladesTestContext.class);

    private final TestGraph graph;

    private CladesTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
        graph.context(CladesTestContextInternal.class).fake(Clock.class, Clock.systemUTC());
        graph.context(CladesTestContextInternal.class).fake(DomainEvents.class, DomainEvents.immediate());
    }

    public static CladesTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i.notNull(db, "db")).throwWhenInvalid();
        return new CladesTestContext(db);
    }

    public CladeQuery cladeQuery() {
        return graph.get(CladeQuery.class);
    }

    public TreeOfLifeQuery treeOfLifeQuery() {
        return graph.get(TreeOfLifeQuery.class);
    }
}
