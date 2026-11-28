package com.naturalist.chemistry.product;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * The product sub-context's query over its own {@link TestGraph}. The wiring lives in chemistry-core's
 * {@code ProductTestContextInternal} and the graph's reflection over the {@code @DomainService} and
 * {@code @MockDomainService} classes; the query comes back already traced.
 */
public final class ProductTestContext {

    private static final Observer observer = Observer.forClass(ProductTestContext.class);

    private ProductTestContext() {
    }

    public static ProductQuery createQuery(NaturalistDatabase db) {
        observer.arguments("createQuery", i -> i
                .notNull(db, "db"))
                .throwWhenInvalid();
        return TestGraph.create(db).get(ProductQuery.class);
    }
}
