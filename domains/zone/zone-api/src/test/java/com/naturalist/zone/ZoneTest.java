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
 * A write to a {@link Zone}'s sub-zones never throws. It keeps an invalid value for the consumer to observe; with one that is
 * missing, or a name no sub-zone has, it is counted and the zone comes back unchanged.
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
    void unknownSubZone_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        Zone updated = zone.withPestPressureRecord(UNKNOWN, thrips());

        assertThat(updated).isSameAs(zone);
        assertThat(counts.violations("SubZoneCollection.withPestPressureRecord.subZoneFound")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("warn", "state");
    }

    @Test
    void invalidRecord_isKeptAndTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("invalidRecord_isKeptAndTheZoneReportsIt");
        PestPressureRecord undated = new PestPressureRecord(PestPressureRecord.Pathogen.THRIPS, null, null, null,
                2026, null);

        Zone updated = zone().withPestPressureRecord(NORTH, undated);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(undated);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactlyInAnyOrder(
                ".zone.subZones.elements.pestPressureHistory.severity",
                ".zone.subZones.elements.pestPressureHistory.detectedDate");
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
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
        assertThat(counts.violations("Zone.withPestPressureRecord.hasSubZoneCollection")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("warn", "state");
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
        assertThat(counts.violationsUnder("Zone.withUpdatedSubZone.updated")).hasSize(1);
        assertThat(counts.violations("Zone.withUpdatedSubZone.updated")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void nullSubZoneName_withPestPressureRecord_isCountedAndTheZoneIsUnchanged() {
        Zone zone = zone();

        assertThat(zone.withPestPressureRecord(null, thrips())).isSameAs(zone);

        assertThat(counts.violations("Zone.withPestPressureRecord.subZoneName")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
    }

    @Test
    void theCollectionRefusesAMissingSubZoneOrRecordItself() {
        SubZoneCollection subZones = zone().subZones();

        assertThat(subZones.withReplaced(null)).isSameAs(subZones);
        assertThat(subZones.withPestPressureRecord(NORTH, null)).isSameAs(subZones);

        assertThat(counts.violations("SubZoneCollection.withReplaced.updated")).hasSize(1);
        assertThat(counts.violations("SubZoneCollection.withPestPressureRecord.record")).hasSize(1);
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
    void storedSubZoneWithANullInItsHistory_stillGetsTheRecord() {
        PestPressureRecord record = thrips();
        List<PestPressureRecord> history = new ArrayList<>();
        history.add(null);
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(north(history))));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(null, record);
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
        assertThat(counts.violationsUnder("SubZoneCollection.withReplaced")).isEmpty();
    }

    @Test
    void storedSubZoneWithoutAPosition_stillGetsTheRecord() {
        PestPressureRecord record = thrips();
        SubZone unplaced = new SubZone(NORTH, ZONE, null, AreaSquareFeet.of(new BigDecimal("20")),
                ThripsHabitatRisk.LOW, null, List.of());
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(unplaced)));

        Zone updated = zone.withPestPressureRecord(NORTH, record);

        assertThat(updated.subZones().size()).isEqualTo(1);
        assertThat(updated.subZone(NORTH).orElseThrow().pestPressureHistory()).containsExactly(record);
        assertThat(counts.violationsUnder("SubZoneCollection.withReplaced")).isEmpty();
    }

    @Test
    void invalidUpdatedSubZone_isKeptAndTheZoneReportsIt() {
        MethodObserver methodObserver = observer.forMethod("invalidUpdatedSubZone_isKeptAndTheZoneReportsIt");
        SubZone unplaced = new SubZone(NORTH, ZONE, null, AreaSquareFeet.of(new BigDecimal("20")),
                ThripsHabitatRisk.LOW, null, List.of());

        Zone updated = zone().withUpdatedSubZone(unplaced);

        assertThat(updated.subZones().stream()).containsExactly(unplaced);
        assertThat(subZoneViolations(methodObserver, updated)).containsExactly(".zone.subZones.elements.position");
        assertThat(counts.violationsUnder("SubZoneCollection.withReplaced")).isEmpty();
    }

    @Test
    void namelessUpdatedSubZone_isAddedAndReplacesNothing() {
        SubZone nameless = stored(null);
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(nameless)));

        Zone updated = zone.withUpdatedSubZone(nameless);

        assertThat(updated.subZones().size()).isEqualTo(2);
    }

    @Test
    void updatedSubZone_replacesTheOneOfItsName_orIsAdded() {
        SubZone north = stored(NORTH);
        SubZone south = stored(UNKNOWN);

        Zone updated = zone().withUpdatedSubZone(north).withUpdatedSubZone(south);

        assertThat(updated.subZones().stream()).containsExactly(north, south);
        assertThat(counts.violationsUnder("SubZoneCollection.withReplaced")).isEmpty();
    }

    @Test
    void hasSubZoneCollection_isTrueForAnEmptyOne_andTheZoneReportsAMissingOne() {
        MethodObserver methodObserver = observer.forMethod("hasSubZoneCollection_isTrueForAnEmptyOne_andTheZoneReportsAMissingOne");
        Zone unknown = zone().withSubZones(null);

        assertThat(zone().hasSubZoneCollection()).isTrue();
        assertThat(zone().withSubZones(SubZoneCollection.empty()).hasSubZoneCollection()).isTrue();
        assertThat(unknown.hasSubZoneCollection()).isFalse();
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
    void knownToHaveNoSubZones_withPestPressureRecord_isCountedAndTheZoneIsUnchanged() {
        Zone none = zone().withSubZones(SubZoneCollection.empty());

        assertThat(none.withPestPressureRecord(NORTH, thrips())).isSameAs(none);

        assertThat(counts.violations("SubZoneCollection.withPestPressureRecord.subZoneFound")).hasSize(1);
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
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(stored(malformed))));

        Optional<SubZone> found = zone.subZone(malformed);

        assertThat(found).isEmpty();
        assertThat(counts.violations("Zone.subZone.subZoneName")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.subZone.subZoneName")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
    }

    @Test
    void malformedSubZoneName_withPestPressureRecord_appendsToTheSubZoneStoredUnderIt() {
        SubZoneName malformed = SubZoneName.of("North End");
        SubZone stored = stored(malformed);
        Zone zone = zone().withSubZones(SubZoneCollection.of(List.of(stored)));
        PestPressureRecord record = thrips();

        Zone updated = zone.withPestPressureRecord(malformed, record);

        assertThat(updated.subZones().size()).isEqualTo(1);
        assertThat(updated.subZones().stream().findFirst().orElseThrow().pestPressureHistory())
                .hasSize(stored.pestPressureHistory().size() + 1).endsWith(record);
        assertThat(counts.violationsUnder("SubZoneCollection.withPestPressureRecord")).isEmpty();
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
        assertThat(counts.violationsUnder("Zone.hasActivePressure.season")).hasSize(1);
        assertThat(counts.violations("Zone.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::level).isEqualTo("warn");
        assertThat(counts.violations("Zone.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::kind).isEqualTo("argument");
    }

    @Test
    void malformedSubZoneName_findByName_isCountedByTheCollectionAndFindsNothing() {
        SubZoneName malformed = SubZoneName.of("North End");
        SubZoneCollection subZones = SubZoneCollection.of(List.of(stored(malformed)));

        assertThat(subZones.findByName(malformed)).isEmpty();
        assertThat(subZones.findByName(null)).isEmpty();

        assertThat(counts.violations("SubZoneCollection.findByName.subZoneName")).isNotEmpty()
                .allSatisfy(count -> {
                    assertThat(count.level()).isEqualTo("warn");
                    assertThat(count.kind()).isEqualTo("argument");
                });
    }

    @Test
    void nullSeason_onTheCollection_isCountedByTheCollectionAndAnswersFalse() {
        boolean active = zone().subZones().hasActivePressure(null);

        assertThat(active).isFalse();
        assertThat(counts.violations("SubZoneCollection.hasActivePressure.season")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("warn", "argument");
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
        assertThat(counts.violations("Zone." + method + ".hasSubZoneCollection")).singleElement()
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
