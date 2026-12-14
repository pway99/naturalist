package com.naturalist.zone;

import com.naturalist.RandomValue;
import com.naturalist.measurements.AreaSquareFeet;
import com.naturalist.persistence.test.RdbmsTestExtension;
import com.naturalist.zone.subzone.PestPressureRecord;
import com.naturalist.zone.subzone.RelativePosition;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import com.naturalist.zone.subzone.ThripsHabitatRisk;
import com.naturalist.exception.EntityNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The {@link SubZoneRepositoryTest} behavioral contract re-run against real Postgres: the parent-zone
 * foreign key, the nullable soil-profile reference, the pest-pressure history and the batched
 * {@code getByZoneNames}. Requires the seeded standing DB; each test rolls back.
 */
class SubZoneEntityRepositoryRdbmsIT implements SubZoneRepositoryTest {

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public ZoneRepository.SubZoneRepository repository() {
        return new SubZoneEntityRepositoryRdbms(rdbms.mapper(SubZoneMapper.class));
    }

    /** The history is stored with its sub-zone as JSON; every component, a null resolved date and notes included, survives. */
    @Test
    void pestPressureHistory_roundTrips() {
        List<PestPressureRecord> history = List.of(
                new PestPressureRecord(PestPressureRecord.Pathogen.TSWV, PestPressureRecord.PestSeverity.HIGH,
                        LocalDate.of(2026, 4, 7), LocalDate.of(2026, 5, 1), 2026, "pulled the north end"),
                new PestPressureRecord(PestPressureRecord.Pathogen.THRIPS, PestPressureRecord.PestSeverity.TRACE,
                        LocalDate.of(2026, 6, 2), null, 2026, null));
        SubZone original = new SubZone(SubZoneName.of(RandomValue.string()), TestZoneIdentifiers.Zone.Box1.name,
                RelativePosition.WEST_END, AreaSquareFeet.of(new BigDecimal("12.5")), ThripsHabitatRisk.LOW, null,
                history);

        repository().insert(original);

        assertThat(repository().getByName(original.name())).contains(original);
    }

    /** The parent zone is resolved to its id in SQL; an absent zone writes no row and is reported as not found. */
    @Test
    void insert_unknownParentZone_isNotFound() {
        SubZone orphan = new SubZone(SubZoneName.of(RandomValue.string()), TestZoneIdentifiers.Zone.NotFound.name,
                RelativePosition.WEST_END, AreaSquareFeet.of(new BigDecimal("12.5")), ThripsHabitatRisk.LOW, null,
                List.of());

        assertThatThrownBy(() -> repository().insert(orphan)).isInstanceOf(EntityNotFoundException.class);
    }
}
