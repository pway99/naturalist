package com.naturalist.console.usage;

import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.usage.UsageAlert;
import com.naturalist.usage.UsageCommand;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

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
 *
 * <p>A failed claim ({@code dispatch.claimUnsentAlerts}) ends the tick. A send that throws
 * ({@code dispatch.alertSend}) counts as not delivered, so its claim is given back; a failed
 * release ({@code dispatch.releaseClaim}) leaves that one alert claimed. Each is noticed and
 * swallowed, so the rest of the batch still goes out and the scheduler thread stays healthy.
 */
@Component
class AlertDispatchJob {

    private static final Observer observer = Observer.forClass(AlertDispatchJob.class);

    private final UsageCommand command;
    private final AlertEmailer emailer;

    AlertDispatchJob(UsageCommand command, AlertEmailer emailer) {
        this.command = command;
        this.emailer = emailer;
    }

    @Scheduled(fixedDelayString = "${naturalist.usage.dispatch-interval-ms:60000}")
    void dispatch() {
        MethodObserver methodObserver = observer.forMethod("dispatch");
        List<UsageAlert> claimed;
        try {
            claimed = command.claimUnsentAlerts();
        } catch (RuntimeException e) {
            methodObserver.noticeError("claimUnsentAlerts", e, Handling.SWALLOWED);
            return;
        }
        List<UsageAlert> valid = methodObserver
                .validState(claimed, "claimed", Level.WARN, (s, alert) -> s.namedEntity(alert, "alert"))
                .toList();
        for (UsageAlert alert : valid) {
            boolean delivered;
            try {
                delivered = emailer.send(alert);
            } catch (RuntimeException e) {
                methodObserver.noticeError("alertSend", e, Handling.SWALLOWED);
                delivered = false;
            }
            boolean sent = delivered;
            if (methodObserver.state(s -> s.isTrue(sent, "delivered"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                try {
                    command.releaseClaim(alert.id());
                } catch (RuntimeException e) {
                    methodObserver.noticeError("releaseClaim", e, Handling.SWALLOWED);
                }
            }
        }
    }
}
