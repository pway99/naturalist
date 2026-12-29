package com.naturalist.textgeneration;

import com.naturalist.observability.Observer;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.textgeneration}: every test graph that reaches {@link TextGenerationService} gets the one
 * {@link TextGenerationServiceMock}, which a test takes from the graph to read what the model was asked or to set another answer. Because the package has a
 * context, the graph refuses a test's own fake of the port.
 */
public class TextGenerationTestContextInternal extends TestContext {

    private static final Observer observer = Observer.forClass(TextGenerationTestContextInternal.class);

    public TextGenerationTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        observer.arguments("provisions", i -> i
                .notNull(p, "p"))
                .throwWhenInvalid();
        p.provide(TextGenerationServiceMock.class, g -> new TextGenerationServiceMock());
        p.provide(TextGenerationService.class, g -> g.get(TextGenerationServiceMock.class));
    }
}
