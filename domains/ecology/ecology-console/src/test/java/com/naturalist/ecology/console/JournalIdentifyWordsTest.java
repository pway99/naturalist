package com.naturalist.ecology.console;

import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** The words the journal's identify pages show, read off a link's {@code ?limit=}. */
class JournalIdentifyWordsTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    @Test
    void limitNotice_rate_saysTooManyRequests() {
        assertThat(JournalIdentifyWords.limitNotice("RATE")).singleElement()
                .satisfies(notice -> assertThat(notice).startsWith("Too many identification requests right now."));
        assertThat(JournalIdentifyWords.limitNotice(null)).isEmpty();
        assertThat(counts.violations()).isEmpty();
    }

    /** An endpoint checks the link itself; a value it handed on unchecked is counted here and shows no notice. */
    @Test
    void limitNotice_uncheckedValue_isCountedAndShowsNoNotice() {
        assertThat(JournalIdentifyWords.limitNotice("DAILY")).isEmpty();

        assertThat(counts.violations("JournalIdentifyWords.limitNotice.limit")).singleElement()
                .satisfies(count -> assertThat(count.level()).isEqualTo("info"));
    }
}
