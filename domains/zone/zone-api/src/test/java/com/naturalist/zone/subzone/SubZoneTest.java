package com.naturalist.zone.subzone;

import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.ZoneName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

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

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void record_isAppended() {
        MethodObserver methodObserver = observer.forMethod("record_isAppended");
        PestPressureRecord record = thrips();

        SubZone updated = north(List.of()).withAddedPestPressureRecord(record);

        assertThat(updated.pestPressureHistory()).containsExactly(record);
        assertThat(violations(methodObserver, updated)).isEmpty();
        assertThat(counts.violationsUnder("SubZone.withAddedPestPressureRecord")).isEmpty();
    }

    @Test
    void nullHistory_isCountedAndTreatedAsEmpty() {
        MethodObserver methodObserver = observer.forMethod("nullHistory_isCountedAndTreatedAsEmpty");
        PestPressureRecord record = thrips();

        SubZone updated = north(null).withAddedPestPressureRecord(record);

        assertThat(updated.pestPressureHistory()).containsExactly(record);
        assertThat(violations(methodObserver, updated)).isEmpty();
        assertThat(counts.violationsUnder("SubZone.withAddedPestPressureRecord.pestPressureHistory")).hasSize(1);
        assertThat(counts.violations("SubZone.withAddedPestPressureRecord.pestPressureHistory")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("SubZone.withAddedPestPressureRecord.pestPressureHistory")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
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
        assertThat(counts.violationsUnder("SubZone.withAddedPestPressureRecord")).isEmpty();
        assertThat(updated.hasTswvHistory()).isFalse();
        assertThat(updated.hasActivePressure(2026)).isTrue();
    }

    @Test
    void nullRecord_isHandedOnAndTheSubZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("nullRecord_isHandedOnAndTheSubZoneReportsIt");

        SubZone updated = north(List.of()).withAddedPestPressureRecord(null);

        assertThat(updated.pestPressureHistory()).containsExactly((PestPressureRecord) null);
        assertThat(violations(methodObserver, updated)).containsExactly(".subZone.pestPressureHistory");
        assertThat(counts.violationsUnder("SubZone.withAddedPestPressureRecord")).isEmpty();
    }

    @Test
    void nullHistory_hasTswvHistory_isCountedAndAnswersFalse() {
        boolean history = north(null).hasTswvHistory();

        assertThat(history).isFalse();
        assertThat(counts.violationsUnder("SubZone.hasTswvHistory.pestPressureHistory")).hasSize(1);
        assertThat(counts.violations("SubZone.hasTswvHistory.pestPressureHistory")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("SubZone.hasTswvHistory.pestPressureHistory")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
    }

    @Test
    void nullHistory_hasActivePressure_isCountedAndAnswersFalse() {
        boolean active = north(null).hasActivePressure(2026);

        assertThat(active).isFalse();
        assertThat(counts.violationsUnder("SubZone.hasActivePressure.pestPressureHistory")).hasSize(1);
        assertThat(counts.violations("SubZone.hasActivePressure.pestPressureHistory")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("SubZone.hasActivePressure.pestPressureHistory")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
    }

    @Test
    void nullSeason_hasActivePressure_isCountedAndAnswersFalse() {
        boolean active = north(List.of(thrips())).hasActivePressure(null);

        assertThat(active).isFalse();
        assertThat(counts.violationsUnder("SubZone.hasActivePressure.season")).hasSize(1);
        assertThat(counts.violations("SubZone.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("SubZone.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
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
}
