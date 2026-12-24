package com.naturalist.insects;

import com.naturalist.test.observability.ObserverCount;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** A label reads a name's rank and nothing else, so only a missing name has none. */
class RankLabelTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void of_labelsTheRank() {
        assertThat(RankLabel.of(InsectFamilyName.of("apidae"))).isEqualTo("Family");
        assertThat(counts.violationsUnder("RankLabel.of")).isEmpty();
    }

    @Test
    void of_malformedSlug_stillLabelsTheRank() {
        assertThat(RankLabel.of(InsectFamilyName.of("Not A Slug"))).isEqualTo("Family");
        assertThat(counts.violationsUnder("RankLabel.of")).isEmpty();
    }

    @Test
    void of_missingName_isCountedAndHasNoLabel() {
        assertThat(RankLabel.of(null)).isEmpty();
        assertThat(counts.violations("RankLabel.of.rankName")).singleElement()
                .extracting(ObserverCount::level, ObserverCount::kind).containsExactly("warn", "argument");
    }
}
