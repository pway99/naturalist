package com.naturalist.insects.lifestage;

import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class StageChemistryRoleTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void missingCompounds_readAsNone_andAreCounted() {
        StageChemistryRole role = new StageChemistryRole(StageChemistryRole.Role.RETENTION, null, null, null);

        assertThat(role.compounds()).isEmpty();
        assertThat(counts.violations("StageChemistryRole.constructor.compounds")).hasSize(1);
    }
}
