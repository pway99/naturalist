package com.naturalist.textgeneration;

import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A call reaching the unwired default is a wiring defect: it is refused at {@code ERROR}.
 */
class NoOpTextGenerationServiceTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void generate_refusesAsAWiringDefectAtError() {
        assertThatThrownBy(() -> new NoOpTextGenerationService().generate(null, null, null))
                .isExactlyInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("TextGenerationService is not wired");

        assertThat(counts.violations("NoOpTextGenerationService.generate.textGenerationConfigured"))
                .singleElement()
                .extracting(ObserverCount::level)
                .isEqualTo("error");
    }
}
