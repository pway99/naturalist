package com.naturalist.zone;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import com.naturalist.zone.ZoneEntityCollections.SubZoneCollection;
import com.naturalist.zone.subzone.SubZone;
import com.naturalist.zone.subzone.SubZoneName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZoneSubZoneQueryImplTest
        implements EntityQueryContractTest<SubZoneName, SubZone, SubZoneCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ZoneQuery zoneQuery;

    @Override
    public EntityQuery<SubZoneName, SubZone, SubZoneCollection> query() {
        return zoneQuery.subZones();
    }

    @Override
    public SubZoneName notFoundName() {
        return TestZoneIdentifiers.SubZone.NotFound.name;
    }

    @Override
    public List<SubZoneName> knownEntityNames() {
        return List.of(
                TestZoneIdentifiers.SubZone.BackyardNorth.name,
                TestZoneIdentifiers.SubZone.BackyardSouth.name);
    }

    @Test
    void forZones_nullArgument_throwsInvariantViolationException() {
        assertThatThrownBy(() -> zoneQuery.subZones().forZones(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zones");
    }

    @Test
    void forZones_unknownZone_returnsEmpty() {
        assertThat(zoneQuery.subZones().forZones(Set.of(TestZoneIdentifiers.Zone.NotFound.name)).stream()).isEmpty();
    }

    @Test
    void forZones_backyard_returnsItsSubZones() {
        SubZoneCollection collection = zoneQuery.subZones().forZones(Set.of(TestZoneIdentifiers.Zone.Backyard.name));

        assertThat(collection.stream())
                .extracting(SubZone::name)
                .containsExactlyInAnyOrder(
                        TestZoneIdentifiers.SubZone.BackyardNorth.name,
                        SubZoneName.of("backyard-center"),
                        TestZoneIdentifiers.SubZone.BackyardSouth.name);
    }

    /** Two zones are one repository read: the N+1 gate stays armed and would flag a per-zone loop. */
    @Test
    void forZones_twoZones_isOneRepositoryRead() {
        SubZoneCollection collection = zoneQuery.subZones().forZones(Set.of(
                TestZoneIdentifiers.Zone.Backyard.name,
                TestZoneIdentifiers.Zone.Box1.name));

        assertThat(collection.stream()).hasSize(3);
    }
}
