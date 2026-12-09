package com.naturalist.console.eol;

import com.naturalist.authority.eol.hierarchy.EolReleaseCheckCommand;
import com.naturalist.authority.eol.hierarchy.EolReleaseStatus;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/** The release check job: it runs the command at startup and on schedule, and never lets a failure escape. */
class EolReleaseCheckJobTest {

    private static final EolReleaseStatus STATUS = EolReleaseStatus.notYetChecked(Instant.parse("2026-12-09T04:23:00Z"));

    @Test
    void aCommandThatThrows_neverEscapesTheStartupCheck() {
        EolReleaseCheckJob job = new EolReleaseCheckJob(() -> {
            throw new IllegalStateException("boom");
        });

        assertThatCode(job::checkAtStartup).doesNotThrowAnyException();
    }

    @Test
    void aCommandThatThrows_neverEscapesTheScheduledCheck() {
        EolReleaseCheckJob job = new EolReleaseCheckJob(() -> {
            throw new IllegalStateException("boom");
        });

        assertThatCode(job::checkOnSchedule).doesNotThrowAnyException();
    }

    @Test
    void startupAndSchedule_eachRunOneCheck() {
        AtomicInteger checks = new AtomicInteger();
        EolReleaseCheckCommand command = () -> {
            checks.incrementAndGet();
            return STATUS;
        };
        EolReleaseCheckJob job = new EolReleaseCheckJob(command);

        job.checkAtStartup();
        job.checkOnSchedule();

        assertThat(checks).hasValue(2);
    }
}
