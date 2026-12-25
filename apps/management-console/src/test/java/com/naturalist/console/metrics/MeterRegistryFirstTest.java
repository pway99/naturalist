package com.naturalist.console.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A count made while the app starts reaches the app's own registry. The test configuration runs the log-only email
 * sender, so {@code EmailConfiguration} counts its {@code smtp} violation while the context is built. Boot's registry
 * is read, not one attached to the global registry: the count is the behaviour under test.
 */
@SpringBootTest
class MeterRegistryFirstTest {

    @Autowired
    MeterRegistry registry;

    @Test
    void aCountMadeAtStartup_reachesTheAppsRegistry() {
        Counter smtp = registry.find("naturalist.invariant.check")
                .tag("name", "EmailConfiguration.emailSender.smtp")
                .tag("outcome", "violated")
                .counter();

        assertThat(smtp).isNotNull();
        assertThat(smtp.count()).isGreaterThanOrEqualTo(1.0);
    }
}
