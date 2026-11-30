package com.naturalist.console.catalog;

import com.naturalist.observability.Level;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompositeEntityRefResolverTest {

    /** Asking a composite for its one domain is a wiring defect: counted once at ERROR, then refused. */
    @Test
    void theCompositeCannotNameASingleDomain() {
        CompositeEntityRefResolver composite = new CompositeEntityRefResolver(List.of());
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            assertThatThrownBy(composite::domain)
                    .isExactlyInstanceOf(UnsupportedOperationException.class)
                    .hasMessageContaining("several domains");
        } finally {
            Metrics.removeRegistry(meters);
        }

        Counter counter = meters.find("naturalist.invariant.check")
                .tag("name", "CompositeEntityRefResolver.domain.singleDomain")
                .tag("kind", "state")
                .tag("level", Level.ERROR.tagValue())
                .tag("outcome", "violated")
                .counter();
        assertThat(counter).isNotNull();
        assertThat(counter.count()).isEqualTo(1.0);
    }
}
