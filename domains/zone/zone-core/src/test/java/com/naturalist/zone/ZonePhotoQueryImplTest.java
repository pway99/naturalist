package com.naturalist.zone;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZonePhotoQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ZoneQuery query;

    @Test
    void forZone_isNewestTakenOnFirst_inOneRead() {
        assertThat(query.photos().forZone(TestZoneIdentifiers.Zone.Backyard.id).stream())
                .extracting(ZonePhoto::id)
                .containsExactly(
                        TestZoneIdentifiers.Photo.BackyardMayEvening.id,
                        TestZoneIdentifiers.Photo.BackyardMayMorning.id,
                        TestZoneIdentifiers.Photo.BackyardApril.id);
    }

    @Test
    void forZone_zoneWithNoPhotos_isEmpty() {
        assertThat(query.photos().forZone(TestZoneIdentifiers.Zone.DeliaPond.id).stream()).isEmpty();
    }

    @Test
    void forZone_nullZone_isRefused() {
        assertThatThrownBy(() -> query.photos().forZone(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("zone");
    }
}
