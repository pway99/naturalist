package com.naturalist.clades;

import com.naturalist.events.DomainEvents;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.clades}. The graph builds the package's {@code @DomainService}
 * implementations and {@code @MockDomainService} repository mock by reflection, and takes library's
 * {@code CitationQuery} from library's own context. The one provision is the event port, delivering synchronously so a
 * test hears an event before the publishing call returns.
 */
public class CladesTestContextInternal extends TestContext {
    public CladesTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(DomainEvents.class, g -> DomainEvents.immediate());
    }
}
