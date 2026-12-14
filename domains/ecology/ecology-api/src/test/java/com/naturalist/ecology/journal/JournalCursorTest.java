package com.naturalist.ecology.journal;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JournalCursorTest {

    private static final Instant AT = Instant.parse("2026-05-01T12:00:00Z");
    private static final UUID LOW = UUID.fromString("01900000-0000-7000-8000-000000000001");
    private static final UUID HIGH = UUID.fromString("01900000-0000-7000-8000-000000000002");

    @Test
    void admits_anOlderInstant_whateverTheId() {
        assertThat(new JournalCursor(AT, HIGH).admits(AT.minusNanos(1000), LOW)).isTrue();
        assertThat(new JournalCursor(AT, LOW).admits(AT.minusNanos(1000), HIGH)).isTrue();
    }

    @Test
    void admits_aNewerInstant_never() {
        assertThat(new JournalCursor(AT, LOW).admits(AT.plusNanos(1000), HIGH)).isFalse();
    }

    @Test
    void admits_theSameInstant_onlyAHigherId() {
        JournalCursor cursor = new JournalCursor(AT, LOW);

        assertThat(cursor.admits(AT, HIGH)).isTrue();
        assertThat(cursor.admits(AT, LOW)).isFalse();
        assertThat(new JournalCursor(AT, HIGH).admits(AT, LOW)).isFalse();
    }
}
