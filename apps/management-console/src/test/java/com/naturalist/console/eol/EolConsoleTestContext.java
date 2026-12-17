package com.naturalist.console.eol;

import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;
import com.naturalist.textgeneration.NoOpTextGenerationService;
import com.naturalist.textgeneration.TextGenerationService;

import java.time.Clock;

/**
 * The test context of {@code com.naturalist.console.eol}, for the EOL page backfill's test, whose graph reaches the
 * three organism domains, usage and EOL. Ports more than one of them provides are chosen here: a clock (usage and EOL)
 * and the no-op text generation (each organism domain). The backfill reads neither.
 */
public class EolConsoleTestContext extends TestContext {

    public EolConsoleTestContext() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(Clock.class, g -> Clock.systemUTC());
        p.provide(TextGenerationService.class, g -> new NoOpTextGenerationService());
    }
}
