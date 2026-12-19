package com.naturalist.console.eol;

import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

import java.time.Clock;

/**
 * The test context of {@code com.naturalist.console.eol}, for the EOL page backfill's test, whose graph reaches the
 * three organism domains, usage and EOL. The port more than one of them provides is chosen here: a clock (usage and
 * EOL), which the backfill does not read.
 */
public class EolConsoleTestContext extends TestContext {

    public EolConsoleTestContext() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(Clock.class, g -> Clock.systemUTC());
    }
}
