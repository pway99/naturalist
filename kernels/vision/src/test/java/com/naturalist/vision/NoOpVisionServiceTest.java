package com.naturalist.vision;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A call reaching the unwired default is a wiring defect: it is refused at {@code ERROR}, with the exception that
 * says how to configure vision.
 */
class NoOpVisionServiceTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void identify_refusesAsAWiringDefectAtError() {
        assertThatThrownBy(() -> new NoOpVisionService().identify(null, null, null))
                .isExactlyInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("VisionService is not configured");

        Counter refused = meters.find("naturalist.invariant.check")
                .tag("name", "NoOpVisionService.identify.visionConfigured")
                .tag("outcome", "violated")
                .counter();
        assertThat(refused).isNotNull();
        assertThat(refused.count()).isEqualTo(1);
        assertThat(refused.getId().getTag("level")).isEqualTo("error");
    }
}
