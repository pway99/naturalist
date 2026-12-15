package com.naturalist.soil;

import com.naturalist.data.EntityQuery;
import com.naturalist.data.EntityQueryContractTest;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.context.Wired;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SoilProfileInfoQueryImplTest
        implements EntityQueryContractTest<SoilProfileName, SoilProfileInfo, SoilProfileInfoCollection> {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    SoilProfileInfoQuery query;

    @Override
    public EntityQuery<SoilProfileName, SoilProfileInfo, SoilProfileInfoCollection> query() {
        return query;
    }

    @Override
    public SoilProfileName notFoundName() {
        return TestSoilIdentifiers.SoilProfiles.NotFound.soilProfile;
    }

    @Override
    public List<SoilProfileName> knownEntityNames() {
        return List.of(
                TestSoilIdentifiers.SoilProfiles.Box1.name,
                TestSoilIdentifiers.SoilProfiles.Backyard.name);
    }

    @Test
    void forZones_nullArgument() {
        assertThatThrownBy(() -> query.forZones(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContainingAll("zones");
    }

    @Test
    void forZones_returnsTheProfilesOfTheGivenZones() {
        SoilProfileInfoCollection result = query.forZones(Set.of(TestZoneIdentifiers.Zone.Backyard.id));

        assertThat(result.stream()).extracting(SoilProfileInfo::name)
                .containsExactly(TestSoilIdentifiers.SoilProfiles.Backyard.name);
    }
}
