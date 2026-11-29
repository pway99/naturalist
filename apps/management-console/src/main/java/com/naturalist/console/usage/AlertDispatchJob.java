package com.naturalist.console.usage;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.usage.UsageAlert;
import com.naturalist.usage.UsageCommand;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Periodically claims unsent {@code UsageAlert}s and emails each (task D2).
 *
 * <p>{@link UsageCommand#claimUnsentAlerts()} atomically marks the returned
 * alerts {@code emailed=true} in the same call that returns them, so a
 * second tick sees an empty list for anything already claimed here — the
 * "email once" guarantee lives in that port, not in this job. An alert whose
 * email did not go out ({@link AlertEmailer#send} answers {@code false}) is
 * counted here as {@code AlertDispatchJob.dispatch.delivered} at WARN and given
 * back through {@link UsageCommand#releaseClaim}, so the next tick tries it
 * again; it is retried every tick until a send succeeds.
 */
@Component
class AlertDispatchJob {

    private static final Observer observer = Observer.forClass(AlertDispatchJob.class);

    private final UsageCommand command;
    private final AlertEmailer emailer;

    AlertDispatchJob(UsageCommand command, AlertEmailer emailer) {
        this.command = Objects.requireNonNull(command, "command");
        this.emailer = Objects.requireNonNull(emailer, "emailer");
    }

    @Scheduled(fixedDelayString = "${naturalist.usage.dispatch-interval-ms:60000}")
    void dispatch() {
        for (UsageAlert alert : command.claimUnsentAlerts()) {
            boolean delivered = emailer.send(alert);
            if (observer.state("dispatch", s -> s.isTrue(delivered, "delivered"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                command.releaseClaim(alert.id());
            }
        }
    }
}
