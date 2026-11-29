package com.naturalist.console.usage;

import com.naturalist.ddd.EmailAddress;
import com.naturalist.notification.EmailMessage;
import com.naturalist.notification.EmailSender;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.usage.UsageAlert;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * Sends {@link UsageAlert}s through the shared {@link EmailSender} seam (task D1). Transport
 * presence/absence and delivery-failure handling live in the port's implementations
 * (log-only when no transport is configured; swallow transport failures when it is), so this
 * collaborator is a thin translator from an alert to an {@link EmailMessage}.
 *
 * <p>{@link #send} never throws for a transport failure (the best-effort {@code EmailSender}
 * contract) and passes on the sender's answer: {@code false} when the email did not go out.
 * {@link AlertDispatchJob}, the only caller, then gives the alert back so the next tick tries
 * again; the persisted {@link UsageAlert} row (see {@code UsageQuery#activeAlerts()}) stays the
 * durable record of the alert either way. A message that does not build valid (the configured
 * alert address is unset or not an address) is counted here and answered {@code false} too, so
 * the senders' refusal never ends the job's tick with alerts left claimed. So is an alert that
 * fails its own invariants: only a missing one is refused.
 */
@Component
class AlertEmailer {

    private static final Observer observer = Observer.forClass(AlertEmailer.class);

    private final EmailSender emailSender;
    private final UsageProperties properties;

    AlertEmailer(EmailSender emailSender, UsageProperties properties) {
        this.emailSender = Objects.requireNonNull(emailSender, "emailSender");
        this.properties = Objects.requireNonNull(properties, "properties");
    }

    /** Emails {@code alert}; {@code true} when the sender delivered it, {@code false} when it did not or could not. */
    boolean send(UsageAlert alert) {
        MethodObserver methodObserver = observer.forMethod("send");
        methodObserver.arguments(i -> i.notNull(alert, "alert")).throwWhenInvalid();
        if (methodObserver.state(s -> s.observable(alert, "alert"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        EmailMessage message = new EmailMessage(
                EmailAddress.of(properties.alertEmail()),
                "[naturalist] " + alert.kind() + " " + alert.scope(),
                alert.message());
        if (methodObserver.state(s -> s.valueObject(message, "message"))
                .observe(Level.WARN)
                .isNotValid()) {
            return false;
        }
        return emailSender.send(message);
    }
}
