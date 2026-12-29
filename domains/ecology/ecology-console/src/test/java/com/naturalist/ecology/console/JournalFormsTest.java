package com.naturalist.ecology.console;

import com.naturalist.ecology.journal.Story;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What the journal's forms refuse, and how they read what was posted. */
class JournalFormsTest {

    private static final Observer observer = Observer.forClass(JournalFormsTest.class);

    @Test
    void findsOf_withoutAStakeout_isRefused() {
        JournalForms.StakeoutInput input = new JournalForms.StakeoutInput(Instant.EPOCH, Duration.ofMinutes(10), null,
                List.of(), null, null, null);

        assertThatThrownBy(() -> input.findsOf(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void aFieldThatWasNotPosted_readsAsEmpty() {
        JournalForms.StoryForm form = new JournalForms.StoryForm(null, null, null, null);

        assertThat(form.readableSightingIds()).isEmpty();
        assertThat(form.read().errors()).containsExactly("Give the story a title.", "Write the story.");
    }

    @Test
    void whatTheFormsRulesRefuse_isAlwaysSaidInWords() {
        String longText = "x".repeat(Story.MAX_BODY_LENGTH + 1);

        assertThat(refusedWithoutWords(story("", "body"))).isFalse();
        assertThat(refusedWithoutWords(story(longText, "body"))).isFalse();
        assertThat(refusedWithoutWords(story("title", longText))).isFalse();
        assertThat(sighting(longText).read(ref -> null).errors()).anyMatch(error -> error.startsWith("Notes can be"));
    }

    @Test
    void spacesAroundAText_doNotCountTowardsItsLength() {
        JournalForms.StoryForm form = story(" ".repeat(9) + "x".repeat(Story.MAX_TITLE_LENGTH) + "\n", "body");

        assertThat(valid(form)).isTrue();
        assertThat(form.read().errors()).isEmpty();
    }

    private static boolean refusedWithoutWords(JournalForms.StoryForm form) {
        assertThat(valid(form)).isFalse();
        return form.read().errors().isEmpty();
    }

    private static boolean valid(JournalForms.StoryForm form) {
        return !observer.state("valid", s -> s.request(form, "form")).observe(Level.INFO).isNotValid();
    }

    private static JournalForms.StoryForm story(String title, String body) {
        return new JournalForms.StoryForm(title, body, null, null);
    }

    private static JournalForms.SightingForm sighting(String notes) {
        return new JournalForms.SightingForm("2026-01-02T10:00", null, null, null, null, null, null, null, null, null,
                null, notes);
    }
}
