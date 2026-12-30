package com.naturalist.ecology.journal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.zone.TestZoneIdentifiers;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/** A zone stakeout and what it spotted survive the fixtures' mapper, which no seed row exercises. */
class EcologyStakeoutJsonTest {

    @Test
    void aZoneStakeoutInfo_roundTrips() throws JsonProcessingException {
        StakeoutInfo info = StakeoutInfo.ofZone(TestEcologyIdentifiers.Naturalists.Patrick.name,
                Instant.parse("2026-04-22T12:00:00Z"), Duration.ofMinutes(10), TestZoneIdentifiers.Zone.Box1.id,
                null, "under the oak");

        String json = EcologyEntityRefJson.mapper().writeValueAsString(info);

        assertThat(EcologyEntityRefJson.mapper().readValue(json, StakeoutInfo.class)).isEqualTo(info);
    }

    @Test
    void aSpottedFind_roundTrips() throws JsonProcessingException {
        StakeoutFind find = StakeoutFind.spotted(StakeoutId.create(), EcologyFixtureRefs.HONEY_BEE,
                "carrying pollen", LookedWhere.ON_A_PLANT, 2);

        String json = EcologyEntityRefJson.mapper().writeValueAsString(find);

        assertThat(EcologyEntityRefJson.mapper().readValue(json, StakeoutFind.class)).isEqualTo(find);
    }
}
