package com.naturalist.console.ecology;

import com.naturalist.ecology.journal.JournalCommand.PendingIdentificationCommand;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observation.ImageUpload;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The queued-identification jobs: resume at startup and on schedule, purge at thirty days, never throw. */
class PendingIdentificationJobsTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    /** Records the calls, and throws from them when told to. */
    private static final class Recording implements PendingIdentificationCommand {
        int resumes;
        final List<Instant> purges = new ArrayList<>();
        boolean failing;

        @Override
        public PendingIdentificationId retry(NaturalistName viewer, PendingIdentificationId id, String target,
                                             @Nullable ImageUpload newPhoto) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void discard(NaturalistName viewer, PendingIdentificationId id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void resume() {
            resumes++;
            if (failing) {
                throw new IllegalStateException("boom");
            }
        }

        @Override
        public void purgeSettled(Instant before) {
            purges.add(before);
            if (failing) {
                throw new IllegalStateException("boom");
            }
        }
    }

    private final Recording command = new Recording();
    private final PendingIdentificationJobs jobs = new PendingIdentificationJobs(command, CLOCK);

    @Test
    void resumeRunsAtStartupAndOnSchedule() {
        jobs.resumeAtStartup();
        jobs.resumeOnSchedule();

        assertThat(command.resumes).isEqualTo(2);
    }

    @Test
    void purgeUsesThirtyDays() {
        jobs.purgeOnSchedule();

        assertThat(command.purges).containsExactly(Instant.parse("2026-11-16T10:00:00Z"));
    }

    @Test
    void jobFailureIsNoticed() {
        command.failing = true;

        assertThatCode(jobs::resumeAtStartup).doesNotThrowAnyException();
        assertThatCode(jobs::resumeOnSchedule).doesNotThrowAnyException();
        assertThatCode(jobs::purgeOnSchedule).doesNotThrowAnyException();

        assertThat(command.resumes).isEqualTo(2);
        assertThat(command.purges).hasSize(1);
    }
}
