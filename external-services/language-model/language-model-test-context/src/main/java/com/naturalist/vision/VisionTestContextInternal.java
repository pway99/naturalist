package com.naturalist.vision;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.observability.Observer;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.vision}: every test graph that reaches {@link VisionService} gets the one
 * {@link VisionServiceMock}, which a test takes from the graph to read what the model was asked or to set another answer. Because the package has a
 * context, the graph refuses a test's own fake of the port.
 */
public class VisionTestContextInternal extends TestContext {

    private static final Observer observer = Observer.forClass(VisionTestContextInternal.class);

    public VisionTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        observer.arguments("provisions", i -> i
                .notNull(p, "p"))
                .throwWhenInvalid();
        p.provide(VisionServiceMock.class, g -> new VisionServiceMock(g.get(NaturalistDatabase.class)));
        p.provide(VisionService.class, g -> g.get(VisionServiceMock.class));
    }
}
