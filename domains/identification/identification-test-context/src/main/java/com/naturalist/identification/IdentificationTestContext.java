package com.naturalist.identification;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * The identification services other domains' tests use, over the shared language model mock. A facade over one
 * {@link TestGraph} per {@link #create} call: the wiring lives once, in identification-core's test context plus the
 * graph's reflection over the {@code @DomainService} classes.
 */
public class IdentificationTestContext {

    private static final Observer observer = Observer.forClass(IdentificationTestContext.class);

    private final TestGraph graph;

    private IdentificationTestContext(NaturalistDatabase db) {
        this.graph = TestGraph.create(db);
    }

    public static IdentificationTestContext create(NaturalistDatabase db) {
        observer.arguments("create", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return new IdentificationTestContext(db);
    }

    public RankDescriptionWriter rankDescriptionWriter() {
        return graph.get(RankDescriptionWriter.class);
    }
}
