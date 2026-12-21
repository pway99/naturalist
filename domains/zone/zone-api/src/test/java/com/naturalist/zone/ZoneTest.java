package com.naturalist.zone;

import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.zone.subzone.PestPressureRecord;
import com.naturalist.zone.subzone.RelativePosition;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import com.naturalist.zone.subzone.ThripsHabitatRisk;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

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
    private static final ZoneId ZONE = ZoneId.create();
    private static final SubZoneName NORTH = SubZoneName.of("north-end");
    private static final SubZoneName UNKNOWN = SubZoneName.of("south-end");

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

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
        assertThat(attached.orElseThrow().parentZone()).isEqualTo(ZONE);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactlyInAnyOrder(
                ".zone.subZones.position",
                ".zone.subZones.areaSqft",
                ".zone.subZones.surfaceHabitatRisk");
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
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
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
    }

    @Test
    void nullRecord_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        Zone updated = zone.withPestPressureRecord(NORTH, null);

        assertThat(updated).isSameAs(zone);
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord.record")).hasSize(1);
        assertThat(counts.violations("Zone.withPestPressureRecord.record")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void malformedZone_isCountedAndReturnedUnchanged() {
        Zone malformed = new Zone(null, null, null, null, null, null, null, null);

        Zone updated = malformed.withPestPressureRecord(NORTH, thrips());

        assertThat(updated).isSameAs(malformed);
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord.zoneInfo")).hasSize(1);
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord.subZones")).hasSize(1);
        assertThat(counts.violations("Zone.withPestPressureRecord.zoneInfo")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.withPestPressureRecord.zoneInfo")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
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
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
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
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
    }

    @Test
    void nullUpdatedSubZone_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        Zone updated = zone.withUpdatedSubZone(null);

        assertThat(updated).isSameAs(zone);
        assertThat(counts.violationsUnder("Zone.withUpdatedSubZone.updated")).hasSize(1);
        assertThat(counts.violations("Zone.withUpdatedSubZone.updated")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void nullPestPressureHistory_isCountedAndTreatedAsEmpty() {
        MethodObserver methodObserver = observer.forMethod("nullPestPressureHistory_isCountedAndTreatedAsEmpty");
        PestPressureRecord record = thrips();
        Zone zone = zone().withSubZones(List.of(north(null)));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(subZoneViolations(methodObserver, updated)).isEmpty();
        assertThat(counts.violationsUnder("SubZone.withAddedPestPressureRecord.pestPressureHistory")).hasSize(1);
        assertThat(counts.violations("SubZone.withAddedPestPressureRecord.pestPressureHistory")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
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
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZone.withAddedPestPressureRecord")).isEmpty();
    }

    @Test
    void nullSubZones_withUpdatedSubZone_isCountedAndTheZoneIsUnchanged() {
        Zone malformed = zone().withSubZones(null);

        Zone updated = malformed.withUpdatedSubZone(north(List.of()));

        assertThat(updated).isSameAs(malformed);
        assertThat(counts.violationsUnder("Zone.withUpdatedSubZone.subZones")).hasSize(1);
        assertThat(counts.violations("Zone.withUpdatedSubZone.subZones")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.withUpdatedSubZone.subZones")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
    }

    @Test
    void nullSubZones_subZone_isCountedAndAnswersEmpty() {
        Zone malformed = zone().withSubZones(null);

        Optional<SubZone> found = malformed.subZone(NORTH);

        assertThat(found).isEmpty();
        assertThat(counts.violationsUnder("Zone.subZone.subZones")).hasSize(1);
        assertThat(counts.violations("Zone.subZone.subZones")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.subZone.subZones")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
    }

    @Test
    void nullSubZoneName_subZone_isCountedAndAnswersEmpty() {
        Optional<SubZone> found = zone().subZone(null);

        assertThat(found).isEmpty();
        assertThat(counts.violationsUnder("Zone.subZone.subZoneName")).hasSize(1);
        assertThat(counts.violations("Zone.subZone.subZoneName")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.subZone.subZoneName")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
    }

    @Test
    void malformedSubZoneName_subZone_isCountedAndFindsNothing() {
        SubZoneName malformed = SubZoneName.of("North End");
        SubZone stored = new SubZone(malformed, ZONE, RelativePosition.NORTH_END,
                AreaSquareFeet.of(new BigDecimal("20")), ThripsHabitatRisk.LOW, null, List.of(thrips()));
        Zone zone = new Zone(new ZoneInfo(ZONE, ZoneName.of("Backyard"), ZoneType.IN_GROUND_BED, NaturalistName.of("patrick-way"), ZoneSharing.PRIVATE), null, null, null, null, null, null,
                List.of(stored));

        Optional<SubZone> found = zone.subZone(malformed);

        assertThat(found).isEmpty();
        assertThat(counts.violations("Zone.subZone.subZoneName")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void malformedSubZoneName_withPestPressureRecord_stillAppendsToTheStoredSubZone() {
        SubZoneName malformed = SubZoneName.of("North End");
        SubZone stored = new SubZone(malformed, ZONE, RelativePosition.NORTH_END,
                AreaSquareFeet.of(new BigDecimal("20")), ThripsHabitatRisk.LOW, null, List.of(thrips()));
        Zone zone = new Zone(new ZoneInfo(ZONE, ZoneName.of("Backyard"), ZoneType.IN_GROUND_BED, NaturalistName.of("patrick-way"), ZoneSharing.PRIVATE), null, null, null, null, null, null,
                List.of(stored));

        Zone updated = zone.withPestPressureRecord(malformed, thrips());

        assertThat(updated.subZones()).singleElement().satisfies(subZone -> {
            assertThat(subZone.position()).isEqualTo(RelativePosition.NORTH_END);
            assertThat(subZone.pestPressureHistory()).hasSize(2);
        });
    }

    @Test
    void wellFormedSubZoneName_subZone_countsNothing() {
        Optional<SubZone> found = zone().subZone(NORTH);

        assertThat(found).isPresent();
        assertThat(counts.violationsUnder("Zone.subZone")).isEmpty();
    }

    @Test
    void nullSeason_hasActivePressure_isCountedAndAnswersFalse() {
        boolean active = zone().hasActivePressure(null);

        assertThat(active).isFalse();
        assertThat(counts.violationsUnder("Zone.hasActivePressure.season")).hasSize(1);
        assertThat(counts.violations("Zone.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
    }

    @Test
    void nullSubZones_hasTswvHistory_isCountedAndAnswersFalse() {
        Zone malformed = zone().withSubZones(null);

        boolean history = malformed.hasTswvHistory();

        assertThat(history).isFalse();
        assertThat(counts.violationsUnder("Zone.hasTswvHistory.subZones")).hasSize(1);
        assertThat(counts.violations("Zone.hasTswvHistory.subZones")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.hasTswvHistory.subZones")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
    }

    @Test
    void nullSubZoneElement_hasTswvHistory_isSkipped() {
        Zone zone = zone().withSubZones(Arrays.asList(null, north(List.of(tswv()))));

        boolean history = zone.hasTswvHistory();

        assertThat(history).isTrue();
        assertThat(counts.violationsUnder("Zone.hasTswvHistory")).isEmpty();
    }

    @Test
    void nullSubZones_hasActivePressure_isCountedAndAnswersFalse() {
        Zone malformed = zone().withSubZones(null);

        boolean active = malformed.hasActivePressure(2026);

        assertThat(active).isFalse();
        assertThat(counts.violationsUnder("Zone.hasActivePressure.subZones")).hasSize(1);
        assertThat(counts.violations("Zone.hasActivePressure.subZones")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.hasActivePressure.subZones")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
    }

    @Test
    void nullSubZoneElement_hasActivePressure_isSkipped() {
        Zone zone = zone().withSubZones(Arrays.asList(null, north(List.of(thrips()))));

        boolean active = zone.hasActivePressure(2026);

        assertThat(active).isTrue();
        assertThat(counts.violationsUnder("Zone.hasActivePressure")).isEmpty();
    }

    private static Zone zone() {
        return new Zone(new ZoneInfo(ZONE, ZoneName.of("Backyard"), ZoneType.IN_GROUND_BED, NaturalistName.of("patrick-way"), ZoneSharing.PRIVATE), null, null, null, null, null, null,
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
}
