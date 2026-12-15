package com.naturalist.sensors;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.sensors.SensorsEntityCollections.SensorReadingCollection;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SensorReadingQueryImplTest
        implements EntityQueryContractTest<SensorReadingId, SensorReading, SensorReadingCollection> {

    private static final com.naturalist.zone.ZoneId BACKYARD = com.naturalist.zone.TestZoneIdentifiers.Zone.Backyard.id;
    private static final com.naturalist.zone.ZoneId BOX_1 = com.naturalist.zone.TestZoneIdentifiers.Zone.Box1.id;
    /** 13:00 local garden time (PDT) on 2026-04-06, i.e. 20:00Z. */
    private static final Instant PEAK =
            ZonedDateTime.of(2026, 4, 6, 13, 0, 0, 0, ZoneId.of("America/Los_Angeles")).toInstant();

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    SensorsQuery sensorsQuery;

    @Override
    public EntityQuery<SensorReadingId, SensorReading, SensorReadingCollection> query() {
        return sensorsQuery.readings();
    }

    @Override
    public SensorReadingId notFoundName() {
        return TestSensorsIdentifiers.Readings.NotFound.id;
    }

    @Override
    public List<SensorReadingId> knownEntityNames() {
        return List.of(
                TestSensorsIdentifiers.Readings.BackyardPeak.id,
                TestSensorsIdentifiers.Readings.Box1First.id);
    }

    @Test
    void forZonesBetween_nullArgument_throwsInvariantViolationException() {
        assertThatThrownBy(() -> sensorsQuery.readings().forZonesBetween(null, PEAK, PEAK))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zones");
    }

    @Test
    void forZonesBetween_fromAfterTo_throwsInvariantViolationException() {
        assertThatThrownBy(() -> sensorsQuery.readings()
                .forZonesBetween(Set.of(BACKYARD), PEAK, PEAK.minusSeconds(1)))
                .isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void forZonesBetween_emptyWindow_returnsEmpty() {
        assertThat(sensorsQuery.readings().forZonesBetween(Set.of(BACKYARD),
                Instant.parse("2027-01-01T00:00:00Z"), Instant.parse("2027-01-02T00:00:00Z")).stream()).isEmpty();
    }

    /** Two zones, one window, one repository read: the N+1 gate would flag a per-zone loop. */
    @Test
    void forZonesBetween_twoZones_isOneRepositoryRead() {
        SensorReadingCollection collection = sensorsQuery.readings()
                .forZonesBetween(Set.of(BACKYARD, BOX_1), PEAK, PEAK);

        assertThat(collection.stream()).extracting(SensorReading::zone)
                .containsExactlyInAnyOrder(BACKYARD, BOX_1);
    }

    @Test
    void forZonesBetween_peakWindow_returnsTheBackyardPeakOnly() {
        SensorReadingCollection collection = sensorsQuery.readings()
                .forZonesBetween(Set.of(BACKYARD), PEAK, PEAK);

        assertThat(collection.stream()).extracting(SensorReading::id)
                .containsExactly(TestSensorsIdentifiers.Readings.BackyardPeak.id);
    }
}
