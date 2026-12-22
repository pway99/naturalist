package com.naturalist.zone;

import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import com.naturalist.zone.ZoneEntityCollections.SubZoneCollection;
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
                ".zone.subZones.elements.position",
                ".zone.subZones.elements.areaSqft",
                ".zone.subZones.elements.surfaceHabitatRisk");
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
    }

    @Test
    void invalidRecord_isHandedOnAsGiven() {
        MethodObserver methodObserver = observer.forMethod("invalidRecord_isHandedOnAsGiven");
        PestPressureRecord undated = new PestPressureRecord(PestPressureRecord.Pathogen.THRIPS, null, null, null,
                2026, null);

        Zone updated = zone().withPestPressureRecord(NORTH, undated);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(undated);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactlyInAnyOrder(
                ".zone.subZones.elements.pestPressureHistory.[0].severity",
                ".zone.subZones.elements.pestPressureHistory.[0].detectedDate");
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
    }

    @Test
    void nullRecord_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        Zone updated = zone.withPestPressureRecord(NORTH, null);

        assertThat(updated).isSameAs(zone);
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord.record")).hasSize(1);
        assertThat(counts.violations("SubZoneCollection.withPestPressureRecord.record")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void malformedZone_isCountedAndReturnedUnchanged() {
        Zone malformed = new Zone(null, null, null, null, null, null, null, null);

        Zone updated = malformed.withPestPressureRecord(NORTH, thrips());

        assertThat(updated).isSameAs(malformed);
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord.zoneInfo")).hasSize(1);
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord.subZonesKnown")).hasSize(1);
        assertThat(counts.violations("Zone.withPestPressureRecord.zoneInfo")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.withPestPressureRecord.zoneInfo")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("state");
    }

    @Test
    void nullSubZoneElement_isLeftOutAndCounted() {
        MethodObserver methodObserver = observer.forMethod("nullSubZoneElement_isLeftOutAndCounted");
        PestPressureRecord record = thrips();
        Zone zone = zone().withSubZones(SubZoneCollection.of(Arrays.asList(null, north(List.of()))));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZones().size()).isEqualTo(1);
        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(subZoneViolations(methodObserver, updated)).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.constructor.containsNull")).hasSize(1);
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
    }

    @Test
    void nullSubZoneName_isSkippedAndTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("nullSubZoneName_isSkippedAndTheZoneReportsIt");
        PestPressureRecord record = thrips();
        SubZone nameless = new SubZone(null, ZONE, RelativePosition.SOUTH_END, AreaSquareFeet.of(new BigDecimal("10")),
                ThripsHabitatRisk.LOW, null, List.of());
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(nameless, north(List.of()))));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZones().size()).isEqualTo(2);
        assertThat(updated.subZones().stream().findFirst()).containsSame(nameless);
        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactly(".zone.subZones.elements.name");
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
    }

    @Test
    void nullUpdatedSubZone_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        Zone updated = zone.withUpdatedSubZone(null);

        assertThat(updated).isSameAs(zone);
        assertThat(counts.violationsUnder("SubZoneCollection.withReplaced.updated")).hasSize(1);
        assertThat(counts.violations("SubZoneCollection.withReplaced.updated")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void nullPestPressureHistory_isCountedAndTreatedAsEmpty() {
        MethodObserver methodObserver = observer.forMethod("nullPestPressureHistory_isCountedAndTreatedAsEmpty");
        PestPressureRecord record = thrips();
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(north(null))));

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
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(north(history))));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(null, record);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactly(".zone.subZones.elements.pestPressureHistory");
        assertThat(counts.violationsUnder("Zone.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZone.withAddedPestPressureRecord")).isEmpty();
    }

    @Test
    void subZonesKnown_isFalseOnlyWhenTheyAreMissing_andTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("subZonesKnown_isFalseOnlyWhenTheyAreMissing_andTheZoneReportsIt");
        Zone unknown = zone().withSubZones(null);

        assertThat(zone().subZonesKnown()).isTrue();
        assertThat(zone().withSubZones(SubZoneCollection.empty()).subZonesKnown()).isTrue();
        assertThat(unknown.subZonesKnown()).isFalse();
        assertThat(subZoneViolations(methodObserver, unknown)).containsExactly(".zone.subZones");
    }

    @Test
    void unknownSubZones_reads_areCountedAndFindNothing() {
        Zone unknown = zone().withSubZones(null);

        assertThat(unknown.subZone(NORTH)).isEmpty();
        assertThat(unknown.hasTswvHistory()).isFalse();
        assertThat(unknown.hasActivePressure(2026)).isFalse();

        assertSubZonesUnknownCountedOnce("subZone");
        assertSubZonesUnknownCountedOnce("hasTswvHistory");
        assertSubZonesUnknownCountedOnce("hasActivePressure");
    }

    @Test
    void unknownSubZones_writes_areCountedAndLeaveTheZoneUnchanged() {
        Zone unknown = zone().withSubZones(null);

        assertThat(unknown.withUpdatedSubZone(north(List.of()))).isSameAs(unknown);
        assertThat(unknown.withPestPressureRecord(NORTH, thrips())).isSameAs(unknown);

        assertSubZonesUnknownCountedOnce("withUpdatedSubZone");
        assertSubZonesUnknownCountedOnce("withPestPressureRecord");
    }

    @Test
    void knownToHaveNoSubZones_withPestPressureRecord_attachesTheRecordToANewSubZone() {
        Zone none = zone().withSubZones(SubZoneCollection.empty());

        Zone updated = none.withPestPressureRecord(NORTH, thrips());

        assertThat(updated.subZones().size()).isEqualTo(1);
        assertThat(updated.subZone(NORTH)).isPresent();
    }

    @Test
    void nullSubZoneName_subZone_isCountedAndAnswersEmpty() {
        Optional<SubZone> found = zone().subZone(null);

        assertThat(found).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.findByName.subZoneName")).hasSize(1);
        assertThat(counts.violations("SubZoneCollection.findByName.subZoneName")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("SubZoneCollection.findByName.subZoneName")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
    }

    @Test
    void malformedSubZoneName_subZone_isCountedAndFindsNothing() {
        SubZoneName malformed = SubZoneName.of("North End");
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(stored(malformed))));

        Optional<SubZone> found = zone.subZone(malformed);

        assertThat(found).isEmpty();
        assertThat(counts.violations("SubZoneCollection.findByName.subZoneName")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("SubZoneCollection.findByName.subZoneName")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
    }

    @Test
    void malformedSubZoneName_withPestPressureRecord_stillAppendsToTheStoredSubZone() {
        SubZoneName malformed = SubZoneName.of("North End");
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(stored(malformed))));

        Zone updated = zone.withPestPressureRecord(malformed, thrips());

        assertThat(updated.subZones().size()).isEqualTo(1);
        SubZone only = updated.subZones().stream().findFirst().orElseThrow();
        assertThat(only.position()).isEqualTo(RelativePosition.NORTH_END);
        assertThat(only.pestPressureHistory()).hasSize(2);
    }

    @Test
    void wellFormedSubZoneName_subZone_countsNothing() {
        Optional<SubZone> found = zone().subZone(NORTH);

        assertThat(found).isPresent();
        assertThat(counts.violationsUnder("SubZoneCollection.findByName")).isEmpty();
    }

    @Test
    void nullSeason_hasActivePressure_isCountedAndAnswersFalse() {
        boolean active = zone().hasActivePressure(null);

        assertThat(active).isFalse();
        assertThat(counts.violationsUnder("SubZoneCollection.hasActivePressure.season")).hasSize(1);
        assertThat(counts.violations("SubZoneCollection.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("SubZoneCollection.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
    }

    @Test
    void nullSubZoneElement_hasTswvHistory_isSkipped() {
        Zone zone = zone().withSubZones(SubZoneCollection.of(Arrays.asList(null, north(List.of(tswv())))));

        boolean history = zone.hasTswvHistory();

        assertThat(history).isTrue();
        assertThat(counts.violationsUnder("Zone.hasTswvHistory")).isEmpty();
    }

    @Test
    void nullSubZoneElement_hasActivePressure_isSkipped() {
        Zone zone = zone().withSubZones(SubZoneCollection.of(Arrays.asList(null, north(List.of(thrips())))));

        boolean active = zone.hasActivePressure(2026);

        assertThat(active).isTrue();
        assertThat(counts.violationsUnder("Zone.hasActivePressure")).isEmpty();
    }

    private void assertSubZonesUnknownCountedOnce(String method) {
        assertThat(counts.violations("Zone." + method + ".subZonesKnown")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("warn", "state");
    }

    private static Zone zone() {
        return new Zone(new ZoneInfo(ZONE, ZoneName.of("Backyard"), ZoneType.IN_GROUND_BED, NaturalistName.of("patrick-way"), ZoneSharing.PRIVATE), null, null, null, null, null, null,
                SubZoneCollection.of(List.of(north(List.of()))));
    }

    private static SubZone stored(SubZoneName name) {
        return new SubZone(name, ZONE, RelativePosition.NORTH_END, AreaSquareFeet.of(new BigDecimal("20")),
                ThripsHabitatRisk.LOW, null, List.of(thrips()));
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
