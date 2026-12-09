package com.naturalist.clades;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * Pre-wired, in-memory clades and tree of life, for other domains' tests and external adapters. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives in clades-core's {@code CladesTestContextInternal},
 * EOL's and library's contexts, and the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes. {@link #treeOfLifeQuery()} is library's port, implemented in clades-core over
 * the clades seed and EOL's in-memory seed slice.
 *
 * <p>Not a JUnit extension — consumers needing per-method reset wrap a {@code NaturalistTestExtension}
 * alongside this context.
 */
public class CladesTestContext {

    private static final Observer observer = Observer.forClass(CladesTestContext.class);

    private final TestGraph graph;

    private CladesTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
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
