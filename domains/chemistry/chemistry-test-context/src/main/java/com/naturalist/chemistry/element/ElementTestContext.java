package com.naturalist.chemistry.element;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * The element sub-context's query over its own {@link TestGraph}. The wiring lives in chemistry-core's
 * {@code ElementTestContextInternal} and the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes; the query comes back already traced.
 */
public final class ElementTestContext {

    private static final Observer observer = Observer.forClass(ElementTestContext.class);

    private ElementTestContext() {
    }

    public static ElementQuery createQuery(NaturalistDatabase db) {
        observer.arguments("createQuery", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return TestGraph.create(db).get(ElementQuery.class);
    }
}
