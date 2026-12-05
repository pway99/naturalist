package com.naturalist.catalog;

import com.naturalist.exception.InvariantViolationException;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The contract of {@link SearchMisses}: a miss is one increment of
 * {@link SearchMisses#METER}, tagged with the query when it has the shape of a
 * name, {@code __unshaped__} when it does not, and {@code __overflow__} once 256 distinct
 * queries have been admitted.
 */
class SearchMissesTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @ParameterizedTest
    @ValueSource(strings = {"swallowtail", "pipevine swallowtail", "4-spotted", "7-spot ladybird", "a1b2c3"})
    void aQueryShapedLikeANameIsTaggedAsItself(String query) {
        new SearchMisses().count(query);

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> query.equals(r.tag("query")))
                .hasSize(1);
    }

    @Test
    void theQueryIsTrimmedAndLowercasedBeforeItIsTagged() {
        new SearchMisses().count("  Monarch Butterfly ");

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "monarch butterfly".equals(r.tag("query")))
                .hasSize(1);
    }

    @Test
    void fortyCharactersIsShapedAndFortyOneIsNot() {
        SearchMisses misses = new SearchMisses();
        String forty = "a".repeat(40);
        String fortyOne = "b".repeat(41);

        misses.count(forty);
        misses.count(fortyOne);

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> forty.equals(r.tag("query")))
                .hasSize(1);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> fortyOne.equals(r.tag("query")))
                .isEmpty();
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> SearchMisses.UNSHAPED.equals(r.tag("query")))
                .hasSize(1);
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

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> SearchMisses.UNSHAPED.equals(r.tag("query")))
                .hasSize(1);
        assertThat(counts.counted(SearchMisses.METER))
                .map(r -> r.tag("query"))
                .containsExactly(SearchMisses.UNSHAPED);
    }

    @Test
    void threeDigitsIsShapedAndFourIsNot() {
        SearchMisses misses = new SearchMisses();

        misses.count("12-spot 3");
        misses.count("12-spot 34");

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "12-spot 3".equals(r.tag("query")))
                .hasSize(1);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "12-spot 34".equals(r.tag("query")))
                .isEmpty();
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> SearchMisses.UNSHAPED.equals(r.tag("query")))
                .hasSize(1);
    }

    @Test
    void after256DistinctQueriesTheSurplusIsTaggedOverflow() {
        SearchMisses misses = new SearchMisses();

        for (int i = 0; i < 300; i++) {
            misses.count("q" + i);
        }

        assertThat(counts.counted(SearchMisses.METER).stream().map(r -> r.tag("query")).distinct())
                .hasSize(257)
                .contains(SearchMisses.OVERFLOW);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "q0".equals(r.tag("query")))
                .hasSize(1);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "q255".equals(r.tag("query")))
                .hasSize(1);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "q256".equals(r.tag("query")))
                .isEmpty();
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> SearchMisses.OVERFLOW.equals(r.tag("query")))
                .hasSize(44);
    }

    @Test
    void anAdmittedQueryKeepsItsTagAfterTheCapIsReached() {
        SearchMisses misses = new SearchMisses();
        for (int i = 0; i < 256; i++) {
            misses.count("q" + i);
        }

        misses.count("q7");
        misses.count("newcomer");

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "q7".equals(r.tag("query")))
                .hasSize(2);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "newcomer".equals(r.tag("query")))
                .isEmpty();
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> SearchMisses.OVERFLOW.equals(r.tag("query")))
                .hasSize(1);
    }

    @Test
    void anUnshapedQueryTakesNoPlaceUnderTheCap() {
        SearchMisses misses = new SearchMisses();
        for (int i = 0; i < 300; i++) {
            misses.count("person" + i + "@example.org");
        }

        misses.count("monarch");

        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> SearchMisses.UNSHAPED.equals(r.tag("query")))
                .hasSize(300);
        assertThat(counts.counted(SearchMisses.METER))
                .filteredOn(r -> "monarch".equals(r.tag("query")))
                .hasSize(1);
    }

    @Test
    void aNullQueryIsCountedAsAViolationAndThrowsWithoutCountingAMiss() {
        SearchMisses misses = new SearchMisses();

        assertThatThrownBy(() -> misses.count(null)).isInstanceOf(InvariantViolationException.class);

        assertThat(counts.counted(SearchMisses.METER)).isEmpty();
        assertThat(counts.violations("SearchMisses.count.query")).hasSize(1);
    }
}
