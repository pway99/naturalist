package com.naturalist.clades;

import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.clades}. Nothing here needs a hand-built provision: the graph builds the
 * package's {@code @DomainService} implementations and {@code @MockDomainService} repository mock by reflection, and
 * takes library's {@code CitationQuery} from library's own context.
 */
public class CladesTestContextInternal extends TestContext {
    public CladesTestContextInternal() {
    }
}
