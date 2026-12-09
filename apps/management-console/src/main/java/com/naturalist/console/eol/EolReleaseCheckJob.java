package com.naturalist.console.eol;

import com.naturalist.authority.eol.hierarchy.EolReleaseCheckCommand;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Runs the DH release check once when the application is ready and then on a cron, by default 04:23 every day
 * ({@code naturalist.eol.release-check-cron}; {@code "-"} disables the schedule). Scheduling itself is enabled by
 * {@code UsageConfiguration}.
 *
 * <p>{@link EolReleaseCheckCommand#check()} already degrades a failed check to an {@code UNKNOWN} status, and the
 * release watch notices that failure; this job only catches what escapes the command, notices it as
 * {@code check.checkCommand} and swallows it, so neither the startup event nor the scheduler thread is lost.
 */
@Component
class EolReleaseCheckJob {

    private static final Observer observer = Observer.forClass(EolReleaseCheckJob.class);

    private final EolReleaseCheckCommand command;

    EolReleaseCheckJob(EolReleaseCheckCommand command) {
        this.command = Objects.requireNonNull(command, "command");
    }

    @EventListener(ApplicationReadyEvent.class)
    void checkAtStartup() {
        check();
    }

    @Scheduled(cron = "${naturalist.eol.release-check-cron:0 23 4 * * *}")
    void checkOnSchedule() {
        check();
    }

    private void check() {
        try {
            command.check();
        } catch (RuntimeException unexpected) {
            observer.noticeError("check", "checkCommand", unexpected, Handling.SWALLOWED);
        }
    }
}
