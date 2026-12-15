package com.naturalist.zone;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.ecology.TestEcologyIdentifiers;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ZoneInfoQueryImplTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ZoneQuery zoneQuery;

    @Test
    void visibleTo_patrick_returnsBackyardAndBox1() {
        assertThat(zoneQuery.info().visibleTo(TestEcologyIdentifiers.Naturalists.Patrick.name).stream())
                .extracting(ZoneInfo::id)
                .containsExactlyInAnyOrder(
                        TestZoneIdentifiers.Zone.Backyard.id,
                        TestZoneIdentifiers.Zone.Box1.id);
    }

    @Test
    void visibleTo_rejectsNull() {
        assertThatThrownBy(() -> zoneQuery.info().visibleTo(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("naturalist");
    }
}
