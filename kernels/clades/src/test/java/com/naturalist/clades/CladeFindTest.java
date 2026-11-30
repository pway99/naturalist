package com.naturalist.clades;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link Clade#find} observes the name it was given at WARN and still answers: a null or malformed name is counted
 * and answers empty, a well-formed one is not counted whether or not a clade holds it.
 */
class CladeFindTest {

    private SimpleMeterRegistry meters;

    @BeforeEach
    void addMeters() {
        meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void removeMeters() {
        Metrics.removeRegistry(meters);
    }

    @Test
    void findByName_malformed_isEmptyAndCountedAtWarn() {
        assertThat(Clade.find(CladeName.of("Holometabola"))).isEmpty();

        assertThat(violated("Clade.find.name")).isEqualTo(1.0);
        assertThat(levelOf("Clade.find.name")).isEqualTo("warn");
    }

    @Test
    void findByName_null_isEmptyAndCounted() {
        assertThat(Clade.find((CladeName) null)).isEmpty();
        assertThat(Clade.find(CladeName.of(null))).isEmpty();

        assertThat(violated("Clade.find.name")).isEqualTo(2.0);
    }

    @Test
    void findByName_wellFormed_isNotCounted() {
        assertThat(Clade.find(CladeName.of("holometabola"))).contains(new Holometabola());
        assertThat(Clade.find(CladeName.of("not-a-real-clade"))).isEmpty();

        assertThat(violated("Clade.find")).isZero();
    }

    @Test
    void findBySlug_malformed_isEmptyAndCountedAtWarn() {
        assertThat(Clade.find("Not_A_Slug")).isEmpty();

        assertThat(violated("Clade.find.slug")).isEqualTo(1.0);
        assertThat(levelOf("Clade.find.slug")).isEqualTo("warn");
    }

    @Test
    void findBySlug_nullOrBlank_isEmptyAndCounted() {
        assertThat(Clade.find((String) null)).isEmpty();
        assertThat(Clade.find(" ")).isEmpty();

        assertThat(violated("Clade.find.slug")).isEqualTo(2.0);
    }

    @Test
    void findBySlug_wellFormed_isNotCounted() {
        assertThat(Clade.find("papilionidae")).contains(new Papilionidae());
        assertThat(Clade.find("not-a-real-clade")).isEmpty();

        assertThat(violated("Clade.find")).isZero();
    }

    @Test
    void of_countsOnlyItsOwnLookup() {
        assertThat(Clade.of(null)).isNull();

        assertThat(violated("Clade.of.clade")).isEqualTo(1.0);
        assertThat(violated("Clade.find")).isZero();
    }

    private String levelOf(String check) {
        return meters.find("naturalist.invariant.check").tag("name", check).tag("outcome", "violated")
                .counter().getId().getTag("level");
    }

    private double violated(String check) {
        return meters.find("naturalist.invariant.check").tag("outcome", "violated").counters().stream()
                .filter(counter -> {
                    String name = String.valueOf(counter.getId().getTag("name"));
                    return name.equals(check) || name.startsWith(check + ".");
                })
                .mapToDouble(Counter::count)
                .sum();
    }
}
