package com.naturalist.ecology.journal;

import java.util.Arrays;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EcologyStakeoutFactoryTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void assemble_noList_answersNoneAndIsCounted_withoutReadingFinds() {
        List<StakeoutInfo> missing = null;

        assertThat(new EcologyStakeoutFactory(null).assemble(missing)).isEmpty();

        assertThat(counts.violations("EcologyStakeoutFactory.assemble.infos")).hasSize(1);
    }

    @Test
    void assemble_aRootWithoutAnId_isCountedAndKept_andANullRootLeftOut() {
        StakeoutInfo withoutId = new StakeoutInfo(null, null, null, null, null, null, null, null, null);

        List<Stakeout> assembled = new EcologyStakeoutFactory(null).assemble(Arrays.asList(withoutId, null));

        assertThat(assembled).containsExactly(Stakeout.of(withoutId, List.of()));
        assertThat(counts.violations("EcologyStakeoutFactory.assemble.info.id")).hasSize(1);
        assertThat(counts.violations("EcologyStakeoutFactory.assemble.info")).isNotEmpty();
    }
}
