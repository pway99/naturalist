package com.naturalist.plants.management;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.TestGraph;

/**
 * External test context of the management sub-context: a facade over a fresh {@link TestGraph}, which
 * builds the package's query implementation and repository mock by reflection under plants-core's
 * {@code PlantProgramTestContextInternal}. The wiring lives there once.
 */
public final class PlantProgramTestContext {

    private static final Observer observer = Observer.forClass(PlantProgramTestContext.class);

    private PlantProgramTestContext() {
    }

    public static PlantProgramQuery createQuery(NaturalistDatabase db) {
        observer.arguments("createQuery", i -> i.notNull(db, "db")).throwWhenInvalid();
        return TestGraph.create(db).get(PlantProgramQuery.class);
    }
}
