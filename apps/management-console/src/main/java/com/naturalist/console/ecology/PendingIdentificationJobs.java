package com.naturalist.console.ecology;

import com.naturalist.ecology.journal.JournalCommand.PendingIdentificationCommand;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Keeps the journal's queued identifications moving. When the application is ready, and then every five minutes
 * ({@code naturalist.identification.resume-ms}), {@link PendingIdentificationCommand#resume()} hands every claimable
 * waiting request back to the worker: a request left waiting by a restart, a failed attempt or a stale claim. Once a day
 * ({@code naturalist.identification.purge-cron}, 03:41 by default) it purges the settled requests submitted more than
 * thirty days ago. Scheduling itself is enabled by {@code UsageConfiguration}.
 *
 * <p>Neither job may throw into the scheduler or the startup event: a failure is noticed and swallowed, and the next
 * run tries again.
 */
@Component
class PendingIdentificationJobs {

    /** How long a settled request is kept before it and its photo are purged. */
    static final Duration SETTLED_KEPT = Duration.ofDays(30);

    private static final Observer observer = Observer.forClass(PendingIdentificationJobs.class);

    private final PendingIdentificationCommand command;
    private final Clock clock;

    PendingIdentificationJobs(PendingIdentificationCommand command, Clock clock) {
        this.command = Objects.requireNonNull(command, "command");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @EventListener(ApplicationReadyEvent.class)
    void resumeAtStartup() {
        resume();
    }

    @Scheduled(fixedDelayString = "${naturalist.identification.resume-ms:300000}")
    void resumeOnSchedule() {
        resume();
    }

    @Scheduled(cron = "${naturalist.identification.purge-cron:0 41 3 * * *}")
    void purgeOnSchedule() {
        try {
            command.purgeSettled(Instant.now(clock).minus(SETTLED_KEPT));
        } catch (RuntimeException unexpected) {
            /*~~(notices as "purgeSettled", a past-tense result: name the call that failed (sqlInsert, fileRead, jsonSerialize) (J3))~~>*/observer.noticeError("purgeOnSchedule", "purgeSettled", unexpected, Handling.SWALLOWED);
        }
    }

    private void resume() {
        try {
            command.resume();
        } catch (RuntimeException unexpected) {
            observer.noticeError("resume", "resumeCommand", unexpected, Handling.SWALLOWED);
        }
    }
}
