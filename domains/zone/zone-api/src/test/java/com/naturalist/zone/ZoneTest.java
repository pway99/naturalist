package com.naturalist.zone;

import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.subzone.PestPressureRecord;
import com.naturalist.zone.subzone.RelativePosition;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import com.naturalist.zone.subzone.ThripsHabitatRisk;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link Zone#withPestPressureRecord} is a wither (C1): it never throws. It attaches the record as given, to the
 * named sub-zone, and the consumer observing the zone it gets back decides about anything invalid.
 */
class ZoneTest {

    private static final Observer observer = Observer.forClass(ZoneTest.class);
    private static final ZoneName ZONE = ZoneName.of("backyard-garden");
    private static final SubZoneName NORTH = SubZoneName.of("north-end");
    private static final SubZoneName UNKNOWN = SubZoneName.of("south-end");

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
    void knownSubZone_recordIsAppended() {
        MethodObserver methodObserver = observer.forMethod("knownSubZone_recordIsAppended");
        PestPressureRecord record = thrips();

        Zone updated = zone().withPestPressureRecord(NORTH, record);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(subZoneViolations(methodObserver, updated)).isEmpty();
    }

    @Test
    void unknownSubZone_recordIsAttachedAndTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("unknownSubZone_recordIsAttachedAndTheZoneReportsIt");
        PestPressureRecord record = thrips();

        Zone updated = zone().withPestPressureRecord(UNKNOWN, record);

        Optional<SubZone> attached = updated.subZone(UNKNOWN);
        assertThat(attached).isPresent();
        assertThat(attached.orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(attached.orElseThrow().parentZoneName()).isEqualTo(ZONE);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactlyInAnyOrder(
                ".zone.subZones.position",
                ".zone.subZones.areaSqft",
                ".zone.subZones.surfaceHabitatRisk");
        assertThat(violated("Zone.withPestPressureRecord")).isZero();
    }

    @Test
    void invalidRecord_isHandedOnAsGiven() {
        MethodObserver methodObserver = observer.forMethod("invalidRecord_isHandedOnAsGiven");
        PestPressureRecord undated = new PestPressureRecord(PestPressureRecord.Pathogen.THRIPS, null, null, null,
                2026, null);

        Zone updated = zone().withPestPressureRecord(NORTH, undated);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(undated);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactlyInAnyOrder(
                ".zone.subZones.pestPressureHistory.[0].severity",
                ".zone.subZones.pestPressureHistory.[0].detectedDate");
        assertThat(violated("Zone.withPestPressureRecord")).isZero();
    }

    @Test
    void nullRecord_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        Zone updated = zone.withPestPressureRecord(NORTH, null);

        assertThat(updated).isSameAs(zone);
        assertThat(violated("Zone.withPestPressureRecord.record")).isEqualTo(1.0);
        assertThat(levelOf("Zone.withPestPressureRecord.record")).isEqualTo("warn");
    }

    @Test
    void malformedZone_isCountedAndReturnedUnchanged() {
        Zone malformed = new Zone(null, null, null, null, null, null, null, null);

        Zone updated = malformed.withPestPressureRecord(NORTH, thrips());

        assertThat(updated).isSameAs(malformed);
        assertThat(violated("Zone.withPestPressureRecord.zoneInfo")).isEqualTo(1.0);
        assertThat(violated("Zone.withPestPressureRecord.subZones")).isEqualTo(1.0);
        assertThat(levelOf("Zone.withPestPressureRecord.zoneInfo")).isEqualTo("warn");
        assertThat(kindOf("Zone.withPestPressureRecord.zoneInfo")).isEqualTo("state");
    }

    @Test
    void nullSubZoneElement_isSkippedAndTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("nullSubZoneElement_isSkippedAndTheZoneReportsIt");
        PestPressureRecord record = thrips();
        Zone zone = zone().withSubZones(Arrays.asList(null, north(List.of())));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZones()).hasSize(2);
        assertThat(updated.subZones().get(0)).isNull();
        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactly(".zone.subZones");
        assertThat(violated("Zone.withPestPressureRecord")).isZero();
    }

    @Test
    void nullSubZoneName_isSkippedAndTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("nullSubZoneName_isSkippedAndTheZoneReportsIt");
        PestPressureRecord record = thrips();
        SubZone nameless = new SubZone(null, ZONE, RelativePosition.SOUTH_END, AreaSquareFeet.of(new BigDecimal("10")),
                ThripsHabitatRisk.LOW, null, List.of());
        Zone zone = zone().withSubZones(List.of(nameless, north(List.of())));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZones()).hasSize(2);
        assertThat(updated.subZones().get(0)).isSameAs(nameless);
        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactly(".zone.subZones.name");
        assertThat(violated("Zone.withPestPressureRecord")).isZero();
    }

    @Test
    void nullUpdatedSubZone_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        Zone updated = zone.withUpdatedSubZone(null);

        assertThat(updated).isSameAs(zone);
        assertThat(violated("Zone.withUpdatedSubZone.updated")).isEqualTo(1.0);
        assertThat(levelOf("Zone.withUpdatedSubZone.updated")).isEqualTo("warn");
    }

    @Test
    void nullPestPressureHistory_isCountedAndTreatedAsEmpty() {
        MethodObserver methodObserver = observer.forMethod("nullPestPressureHistory_isCountedAndTreatedAsEmpty");
        PestPressureRecord record = thrips();
        Zone zone = zone().withSubZones(List.of(north(null)));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(subZoneViolations(methodObserver, updated)).isEmpty();
        assertThat(violated("SubZone.withAddedPestPressureRecord.pestPressureHistory")).isEqualTo(1.0);
        assertThat(levelOf("SubZone.withAddedPestPressureRecord.pestPressureHistory")).isEqualTo("warn");
    }

    @Test
    void nullPestPressureHistoryElement_isHandedOnAndTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("nullPestPressureHistoryElement_isHandedOnAndTheZoneReportsIt");
        PestPressureRecord record = thrips();
        List<PestPressureRecord> history = new ArrayList<>();
        history.add(null);
        Zone zone = zone().withSubZones(List.of(north(history)));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(null, record);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactly(".zone.subZones.pestPressureHistory");
        assertThat(violated("Zone.withPestPressureRecord")).isZero();
        assertThat(violated("SubZone.withAddedPestPressureRecord")).isZero();
    }

    @Test
    void nullSubZones_withUpdatedSubZone_isCountedAndTheZoneIsUnchanged() {
        Zone malformed = zone().withSubZones(null);

        Zone updated = malformed.withUpdatedSubZone(north(List.of()));

        assertThat(updated).isSameAs(malformed);
        assertThat(violated("Zone.withUpdatedSubZone.subZones")).isEqualTo(1.0);
        assertThat(levelOf("Zone.withUpdatedSubZone.subZones")).isEqualTo("warn");
        assertThat(kindOf("Zone.withUpdatedSubZone.subZones")).isEqualTo("state");
    }

    @Test
    void nullSubZones_subZone_isCountedAndAnswersEmpty() {
        Zone malformed = zone().withSubZones(null);

        Optional<SubZone> found = malformed.subZone(NORTH);

        assertThat(found).isEmpty();
        assertThat(violated("Zone.subZone.subZones")).isEqualTo(1.0);
        assertThat(levelOf("Zone.subZone.subZones")).isEqualTo("warn");
        assertThat(kindOf("Zone.subZone.subZones")).isEqualTo("state");
    }

    @Test
    void nullSubZoneName_subZone_isCountedAndAnswersEmpty() {
        Optional<SubZone> found = zone().subZone(null);

        assertThat(found).isEmpty();
        assertThat(violated("Zone.subZone.subZoneName")).isEqualTo(1.0);
        assertThat(levelOf("Zone.subZone.subZoneName")).isEqualTo("warn");
        assertThat(kindOf("Zone.subZone.subZoneName")).isEqualTo("argument");
    }

    @Test
    void malformedSubZoneName_subZone_isCountedAndStillFindsTheStoredSubZone() {
        SubZoneName malformed = SubZoneName.of("North End");
        SubZone stored = new SubZone(malformed, ZONE, RelativePosition.NORTH_END,
                AreaSquareFeet.of(new BigDecimal("20")), ThripsHabitatRisk.LOW, null, List.of(thrips()));
        Zone zone = new Zone(new ZoneInfo(ZONE, ZoneType.IN_GROUND_BED), null, null, null, null, null, null,
                List.of(stored));

        Optional<SubZone> found = zone.subZone(malformed);

        assertThat(found).containsSame(stored);
        assertThat(violated("Zone.subZone.subZoneNameFormat")).isEqualTo(1.0);
        assertThat(levelOf("Zone.subZone.subZoneNameFormat")).isEqualTo("warn");
        assertThat(kindOf("Zone.subZone.subZoneNameFormat")).isEqualTo("argument");
    }

    @Test
    void wellFormedSubZoneName_subZone_countsNothing() {
        Optional<SubZone> found = zone().subZone(NORTH);

        assertThat(found).isPresent();
        assertThat(violated("Zone.subZone")).isZero();
    }

    @Test
    void nullSeason_hasActivePressure_isCountedAndAnswersFalse() {
        boolean active = zone().hasActivePressure(null);

        assertThat(active).isFalse();
        assertThat(violated("Zone.hasActivePressure.season")).isEqualTo(1.0);
        assertThat(levelOf("Zone.hasActivePressure.season")).isEqualTo("warn");
        assertThat(kindOf("Zone.hasActivePressure.season")).isEqualTo("argument");
    }

    @Test
    void nullSubZones_hasTswvHistory_isCountedAndAnswersFalse() {
        Zone malformed = zone().withSubZones(null);

        boolean history = malformed.hasTswvHistory();

        assertThat(history).isFalse();
        assertThat(violated("Zone.hasTswvHistory.subZones")).isEqualTo(1.0);
        assertThat(levelOf("Zone.hasTswvHistory.subZones")).isEqualTo("warn");
        assertThat(kindOf("Zone.hasTswvHistory.subZones")).isEqualTo("state");
    }

    @Test
    void nullSubZoneElement_hasTswvHistory_isSkipped() {
        Zone zone = zone().withSubZones(Arrays.asList(null, north(List.of(tswv()))));

        boolean history = zone.hasTswvHistory();

        assertThat(history).isTrue();
        assertThat(violated("Zone.hasTswvHistory")).isZero();
    }

    @Test
    void nullSubZones_hasActivePressure_isCountedAndAnswersFalse() {
        Zone malformed = zone().withSubZones(null);

        boolean active = malformed.hasActivePressure(2026);

        assertThat(active).isFalse();
        assertThat(violated("Zone.hasActivePressure.subZones")).isEqualTo(1.0);
        assertThat(levelOf("Zone.hasActivePressure.subZones")).isEqualTo("warn");
        assertThat(kindOf("Zone.hasActivePressure.subZones")).isEqualTo("state");
    }

    @Test
    void nullSubZoneElement_hasActivePressure_isSkipped() {
        Zone zone = zone().withSubZones(Arrays.asList(null, north(List.of(thrips()))));

        boolean active = zone.hasActivePressure(2026);

        assertThat(active).isTrue();
        assertThat(violated("Zone.hasActivePressure")).isZero();
    }

    private static Zone zone() {
        return new Zone(new ZoneInfo(ZONE, ZoneType.IN_GROUND_BED), null, null, null, null, null, null,
                List.of(north(List.of())));
    }

    private static SubZone north(List<PestPressureRecord> history) {
        return new SubZone(NORTH, ZONE, RelativePosition.NORTH_END, AreaSquareFeet.of(new BigDecimal("20")),
                ThripsHabitatRisk.LOW, null, history);
    }

    private static PestPressureRecord thrips() {
        return new PestPressureRecord(PestPressureRecord.Pathogen.THRIPS, PestPressureRecord.PestSeverity.MODERATE,
                LocalDate.of(2026, 4, 7), null, 2026, null);
    }

    private static PestPressureRecord tswv() {
        return new PestPressureRecord(PestPressureRecord.Pathogen.TSWV, PestPressureRecord.PestSeverity.MODERATE,
                LocalDate.of(2026, 4, 7), null, 2026, null);
    }

    /** The zone's violations under {@code subZones}; the fixture leaves the zone's own parts out on purpose. */
    private static List<String> subZoneViolations(MethodObserver methodObserver, Zone zone) {
        InvariantObservation result = methodObserver.observable(zone, "zone");
        return result.violationNamesRemovingPrefix(methodObserver.observationPoint()).stream()
                .filter(name -> name.startsWith(".zone.subZones"))
                .toList();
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
