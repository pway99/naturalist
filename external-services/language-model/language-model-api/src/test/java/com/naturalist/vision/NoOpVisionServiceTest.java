package com.naturalist.vision;

import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A call reaching the unwired default is a wiring defect: it is refused at {@code ERROR}, with the exception that
 * says how to configure vision.
 */
class NoOpVisionServiceTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void identify_refusesAsAWiringDefectAtError() {
        assertThatThrownBy(() -> new NoOpVisionService().identify(null, null, null, "Identify this."))
                .isExactlyInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("VisionService is not configured");

        assertThat(counts.violations("NoOpVisionService.identify.visionConfigured"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("error");
    }
}
