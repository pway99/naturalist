package com.naturalist.zone.subzone;

import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneName;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link SubZone#withAddedPestPressureRecord} is a wither (C1): it never throws. A missing history is counted and
 * read as empty; every element, null included, is handed on for the consumer's {@code invariants()} to judge.
 */
class SubZoneTest {

    private static final Observer observer = Observer.forClass(SubZoneTest.class);
    private static final ZoneName ZONE = ZoneName.of("backyard-garden");
    private static final SubZoneName NORTH = SubZoneName.of("north-end");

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
    void record_isAppended() {
        MethodObserver methodObserver = observer.forMethod("record_isAppended");
        PestPressureRecord record = thrips();

        SubZone updated = north(List.of()).withAddedPestPressureRecord(record);

        assertThat(updated.pestPressureHistory()).containsExactly(record);
        assertThat(violations(methodObserver, updated)).isEmpty();
        assertThat(violated("SubZone.withAddedPestPressureRecord")).isZero();
    }

    @Test
    void nullHistory_isCountedAndTreatedAsEmpty() {
        MethodObserver methodObserver = observer.forMethod("nullHistory_isCountedAndTreatedAsEmpty");
        PestPressureRecord record = thrips();

        SubZone updated = north(null).withAddedPestPressureRecord(record);

        assertThat(updated.pestPressureHistory()).containsExactly(record);
        assertThat(violations(methodObserver, updated)).isEmpty();
        assertThat(violated("SubZone.withAddedPestPressureRecord.pestPressureHistory")).isEqualTo(1.0);
        assertThat(levelOf("SubZone.withAddedPestPressureRecord.pestPressureHistory")).isEqualTo("warn");
        assertThat(kindOf("SubZone.withAddedPestPressureRecord.pestPressureHistory")).isEqualTo("state");
    }

    @Test
    void nullHistoryElement_isHandedOnAndTheSubZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("nullHistoryElement_isHandedOnAndTheSubZoneReportsIt");
        PestPressureRecord record = thrips();
        List<PestPressureRecord> history = new ArrayList<>();
        history.add(null);

        SubZone updated = north(history).withAddedPestPressureRecord(record);

        assertThat(updated.pestPressureHistory()).containsExactly(null, record);
        assertThat(violations(methodObserver, updated)).containsExactly(".subZone.pestPressureHistory");
        assertThat(violated("SubZone.withAddedPestPressureRecord")).isZero();
        assertThat(updated.hasTswvHistory()).isFalse();
        assertThat(updated.hasActivePressure(2026)).isTrue();
    }

    @Test
    void nullRecord_isHandedOnAndTheSubZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("nullRecord_isHandedOnAndTheSubZoneReportsIt");

        SubZone updated = north(List.of()).withAddedPestPressureRecord(null);

        assertThat(updated.pestPressureHistory()).containsExactly((PestPressureRecord) null);
        assertThat(violations(methodObserver, updated)).containsExactly(".subZone.pestPressureHistory");
        assertThat(violated("SubZone.withAddedPestPressureRecord")).isZero();
    }

    @Test
    void nullHistory_hasTswvHistory_isCountedAndAnswersFalse() {
        boolean history = north(null).hasTswvHistory();

        assertThat(history).isFalse();
        assertThat(violated("SubZone.hasTswvHistory.pestPressureHistory")).isEqualTo(1.0);
        assertThat(levelOf("SubZone.hasTswvHistory.pestPressureHistory")).isEqualTo("warn");
        assertThat(kindOf("SubZone.hasTswvHistory.pestPressureHistory")).isEqualTo("state");
    }

    @Test
    void nullHistory_hasActivePressure_isCountedAndAnswersFalse() {
        boolean active = north(null).hasActivePressure(2026);

        assertThat(active).isFalse();
        assertThat(violated("SubZone.hasActivePressure.pestPressureHistory")).isEqualTo(1.0);
        assertThat(levelOf("SubZone.hasActivePressure.pestPressureHistory")).isEqualTo("warn");
        assertThat(kindOf("SubZone.hasActivePressure.pestPressureHistory")).isEqualTo("state");
    }

    @Test
    void nullSeason_hasActivePressure_isCountedAndAnswersFalse() {
        boolean active = north(List.of(thrips())).hasActivePressure(null);

        assertThat(active).isFalse();
        assertThat(violated("SubZone.hasActivePressure.season")).isEqualTo(1.0);
        assertThat(levelOf("SubZone.hasActivePressure.season")).isEqualTo("warn");
        assertThat(kindOf("SubZone.hasActivePressure.season")).isEqualTo("argument");
    }

    private static SubZone north(List<PestPressureRecord> history) {
        return new SubZone(NORTH, ZONE, RelativePosition.NORTH_END, AreaSquareFeet.of(new BigDecimal("20")),
                ThripsHabitatRisk.LOW, null, history);
    }

    private static PestPressureRecord thrips() {
        return new PestPressureRecord(PestPressureRecord.Pathogen.THRIPS, PestPressureRecord.PestSeverity.MODERATE,
                LocalDate.of(2026, 4, 7), null, 2026, null);
    }

    private static Set<String> violations(MethodObserver methodObserver, SubZone subZone) {
        return methodObserver.observable(subZone, "subZone")
                .violationNamesRemovingPrefix(methodObserver.observationPoint());
    }

    private String levelOf(String check) {
        return meters.find("naturalist.invariant.check").tag("name", check).tag("outcome", "violated")
                .counter().getId().getTag("level");
    }

    private String kindOf(String check) {
        return meters.find("naturalist.invariant.check").tag("name", check).tag("outcome", "violated")
                .counter().getId().getTag("kind");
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
