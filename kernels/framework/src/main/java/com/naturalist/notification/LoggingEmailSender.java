package com.naturalist.notification;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;

/**
 * Default {@link EmailSender}: logs the message instead of transmitting it. This is what
 * makes the auth flows work end-to-end with <strong>no SMTP server</strong> — in dev and
 * CI the verification / reset link is printed to the log, and a developer completes the
 * flow by reading it there. The composition root selects the SMTP adapter over this only
 * when a mail transport is configured.
 *
 * <p>{@link #send} answers {@code true}: logging is all this sender is configured to do, and it
 * has done it. A retrying caller would otherwise re-send, and re-log, every message on every
 * attempt, with nothing that could ever change the outcome.
 *
 * <p>Uses the JDK {@link System.Logger} rather than SLF4J so the kernel keeps its
 * dependency budget (Jackson / Commons / Micrometer / JSpecify only); the app's logging
 * backend picks it up through the {@code System.Logger} bridge.
 */
public final class LoggingEmailSender implements EmailSender {

    private static final Logger LOG = System.getLogger(LoggingEmailSender.class.getName());

    private static final Observer observer = Observer.forClass(LoggingEmailSender.class);

    @Override
    public boolean send(EmailMessage message) {
        observer.arguments("send", i -> i.valueObject(message, "message"))
                .throwWhenInvalid();
        LOG.log(Level.INFO,
                "[email:log-only] no mail transport configured — message not sent."
                        + "\n  to: {0}\n  subject: {1}\n  body:\n{2}",
                NamedValues.value(message.to()), message.subject(), message.body());
        return true;
    }
}
