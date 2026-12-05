package com.naturalist.console.catalog;

import com.naturalist.observability.Level;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompositeEntityRefResolverTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    /** Asking a composite for its one domain is a wiring defect: counted once at ERROR, then refused. */
    @Test
    void theCompositeCannotNameASingleDomain() {
        CompositeEntityRefResolver composite = new CompositeEntityRefResolver(List.of());
        assertThatThrownBy(composite::domain)
                .isExactlyInstanceOf(UnsupportedOperationException.class)
                .hasMessageContaining("several domains");

        assertThat(counts.violations("CompositeEntityRefResolver.domain.singleDomain"))
                .filteredOn(r -> "state".equals(r.kind()) && Level.ERROR.tagValue().equals(r.level()))
                .hasSize(1);
    }
}
