package com.naturalist.ecology.journal;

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
}
