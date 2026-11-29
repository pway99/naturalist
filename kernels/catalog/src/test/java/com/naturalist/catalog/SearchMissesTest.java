package com.naturalist.catalog;

import com.naturalist.exception.InvariantViolationException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The contract of {@link SearchMisses}: a miss is one increment of
 * {@link SearchMisses#METER}, tagged with the query when it has the shape of a
 * name, {@code __unshaped__} when it does not, and {@code __overflow__} once 256 distinct
 * queries have been admitted.
 */
class SearchMissesTest {

    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @BeforeEach
    void bindMeters() {
        Metrics.addRegistry(meters);
    }

    @AfterEach
    void unbindMeters() {
        Metrics.removeRegistry(meters);
    }

    private double missesTagged(String query) {
        Counter counter = meters.find(SearchMisses.METER).tag("query", query).counter();
        return counter == null ? 0 : counter.count();
    }

    /** Query tags with at least one increment in this test (the global composite replays others at zero). */
    private List<String> countedQueryTags() {
        return meters.find(SearchMisses.METER).counters().stream()
                .filter(c -> c.count() > 0)
                .map(Meter::getId)
                .map(id -> id.getTag("query"))
                .toList();
    }

    @ParameterizedTest
    @ValueSource(strings = {"swallowtail", "pipevine swallowtail", "4-spotted", "7-spot ladybird", "a1b2c3"})
    void aQueryShapedLikeANameIsTaggedAsItself(String query) {
        new SearchMisses().count(query);

        assertThat(missesTagged(query)).isEqualTo(1);
    }

    @Test
    void theQueryIsTrimmedAndLowercasedBeforeItIsTagged() {
        new SearchMisses().count("  Monarch Butterfly ");

        assertThat(missesTagged("monarch butterfly")).isEqualTo(1);
    }

    @Test
    void fortyCharactersIsShapedAndFortyOneIsNot() {
        SearchMisses misses = new SearchMisses();
        String forty = "a".repeat(40);
        String fortyOne = "b".repeat(41);

        misses.count(forty);
        misses.count(fortyOne);

        assertThat(missesTagged(forty)).isEqualTo(1);
        assertThat(missesTagged(fortyOne)).isZero();
        assertThat(missesTagged(SearchMisses.UNSHAPED)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "someone@example.org",
            "https://example.org/x",
            "555-0100",
            "1234",
            "under_score",
            "o'brien",
            "café",
            "tab\tseparated",
            "a<script>"
    })
    void anyOtherQueryIsTaggedUnshaped(String query) {
        new SearchMisses().count(query);

        assertThat(missesTagged(SearchMisses.UNSHAPED)).isEqualTo(1);
        assertThat(countedQueryTags()).containsExactly(SearchMisses.UNSHAPED);
    }

    @Test
    void threeDigitsIsShapedAndFourIsNot() {
        SearchMisses misses = new SearchMisses();

        misses.count("12-spot 3");
        misses.count("12-spot 34");

        assertThat(missesTagged("12-spot 3")).isEqualTo(1);
        assertThat(missesTagged("12-spot 34")).isZero();
        assertThat(missesTagged(SearchMisses.UNSHAPED)).isEqualTo(1);
    }

    @Test
    void after256DistinctQueriesTheSurplusIsTaggedOverflow() {
        SearchMisses misses = new SearchMisses();

        for (int i = 0; i < 300; i++) {
            misses.count("q" + i);
        }

        List<String> tags = countedQueryTags();
        assertThat(tags).hasSize(257).contains(SearchMisses.OVERFLOW);
        assertThat(missesTagged("q0")).isEqualTo(1);
        assertThat(missesTagged("q255")).isEqualTo(1);
        assertThat(missesTagged("q256")).isZero();
        assertThat(missesTagged(SearchMisses.OVERFLOW)).isEqualTo(44);
    }

    @Test
    void anAdmittedQueryKeepsItsTagAfterTheCapIsReached() {
        SearchMisses misses = new SearchMisses();
        for (int i = 0; i < 256; i++) {
            misses.count("q" + i);
        }

        misses.count("q7");
        misses.count("newcomer");

        assertThat(missesTagged("q7")).isEqualTo(2);
        assertThat(missesTagged("newcomer")).isZero();
        assertThat(missesTagged(SearchMisses.OVERFLOW)).isEqualTo(1);
    }

    @Test
    void anUnshapedQueryTakesNoPlaceUnderTheCap() {
        SearchMisses misses = new SearchMisses();
        for (int i = 0; i < 300; i++) {
            misses.count("person" + i + "@example.org");
        }

        misses.count("monarch");

        assertThat(missesTagged(SearchMisses.UNSHAPED)).isEqualTo(300);
        assertThat(missesTagged("monarch")).isEqualTo(1);
    }

    @Test
    void aNullQueryIsCountedAsAViolationAndThrowsWithoutCountingAMiss() {
        SearchMisses misses = new SearchMisses();

        assertThatThrownBy(() -> misses.count(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(countedQueryTags()).isEmpty();
        Counter violation = meters.find("naturalist.invariant.check")
                .tag("name", "SearchMisses.count.query").tag("outcome", "violated").counter();
        assertThat(violation).isNotNull();
        assertThat(violation.count()).isEqualTo(1);
    }
}
