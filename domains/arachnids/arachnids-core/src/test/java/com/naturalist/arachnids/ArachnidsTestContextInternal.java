package com.naturalist.arachnids;

import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;
import com.naturalist.textgeneration.NoOpTextGenerationService;
import com.naturalist.textgeneration.TextGenerationService;

/**
 * The test context of {@code com.naturalist.arachnids}. The graph builds the package's {@code @DomainService}
 * implementations and {@code @MockDomainService} repository mocks by reflection; this context provides the one
 * outside-world port the identification receiver needs, text generation, as the no-op (a test that describes
 * ranks fakes it). Library and the tree of life come from their own test contexts.
 */
public class ArachnidsTestContextInternal extends TestContext {

    public ArachnidsTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(TextGenerationService.class, g -> new NoOpTextGenerationService());
    }
}
