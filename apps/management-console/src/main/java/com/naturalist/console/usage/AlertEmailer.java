package com.naturalist.console.usage;

import com.naturalist.ddd.EmailAddress;
import com.naturalist.notification.EmailMessage;
import com.naturalist.notification.EmailSender;
import com.naturalist.usage.UsageAlert;
import org.springframework.stereotype.Component;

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
 * durable record of the alert either way.
 */
@Component
class AlertEmailer {

    private final EmailSender emailSender;
    private final UsageProperties properties;

    AlertEmailer(EmailSender emailSender, UsageProperties properties) {
        this.emailSender = emailSender;
        this.properties = properties;
    }

    /** Emails {@code alert}; {@code true} when the sender delivered it. */
    boolean send(UsageAlert alert) {
        return emailSender.send(new EmailMessage(
                EmailAddress.of(properties.alertEmail()),
                "[naturalist] " + alert.kind() + " " + alert.scope(),
                alert.message()));
    }
}
