package com.naturalist.console.metrics;

import com.naturalist.console.metrics.SeverityFilter.Choice;
import com.naturalist.observability.metrics.Source;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SeverityFilterTest {

    @Test
    void tagPerSource() {
        assertThat(SeverityFilter.tag(Source.OBSERVATIONS)).isEqualTo("level");
        assertThat(SeverityFilter.tag(Source.REQUESTS)).isEqualTo("outcome");
    }

    @Test
    void choicesPerSource() {
        assertThat(SeverityFilter.choices(Source.OBSERVATIONS)).containsExactly(
                new Choice("ERROR", "error"), new Choice("WARN", "warn"), new Choice("INFO", "info"));
        assertThat(SeverityFilter.choices(Source.REQUESTS)).containsExactly(
                new Choice("200", "SUCCESS"), new Choice("400", "CLIENT_ERROR"), new Choice("500", "SERVER_ERROR"));
    }

    @Test
    void isChoiceMatchesTagAndValueOfTheSource() {
        assertThat(SeverityFilter.isChoice(Source.OBSERVATIONS, "level", "warn")).isTrue();
        assertThat(SeverityFilter.isChoice(Source.OBSERVATIONS, "level", "fatal")).isFalse();
        assertThat(SeverityFilter.isChoice(Source.OBSERVATIONS, "outcome", "SUCCESS")).isFalse();
        assertThat(SeverityFilter.isChoice(Source.REQUESTS, "outcome", "SERVER_ERROR")).isTrue();
    }

    @Test
    void nullArgumentsAnswerTheDegradedForm() {
        assertThat(SeverityFilter.tag(null)).isEqualTo("level");
        assertThat(SeverityFilter.choices(null)).isEqualTo(List.of());
        assertThat(SeverityFilter.isChoice(null, "level", "warn")).isFalse();
        assertThat(SeverityFilter.isChoice(Source.OBSERVATIONS, null, "warn")).isFalse();
        assertThat(SeverityFilter.isChoice(Source.OBSERVATIONS, "level", null)).isFalse();
    }
}
