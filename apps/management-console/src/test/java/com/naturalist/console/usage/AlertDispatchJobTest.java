package com.naturalist.console.usage;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.notification.EmailMessage;
import com.naturalist.notification.EmailSender;
import com.naturalist.usage.AlertKind;
import com.naturalist.usage.AlertScope;
import com.naturalist.usage.UsageAlert;
import com.naturalist.usage.UsageAlertId;
import com.naturalist.usage.UsageAlertTestEntitySource;
import com.naturalist.usage.UsageCommand;
import com.naturalist.usage.UsageCounterName;
import com.naturalist.usage.UsagesTestContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Plain unit test (no Spring context) for {@link AlertDispatchJob} over the real {@link UsageCommand} from
 * {@link UsagesTestContext} — proves the "email once" guarantee through real state: one unsent alert in the
 * usage alert source is claimed (and marked emailed) by the first {@code dispatch()}, so the second finds
 * nothing and {@link AlertEmailer#send} fires exactly once however often the scheduler ticks. An email that does
 * not go out gives the claim back, so the next tick sends it again.
 */
class AlertDispatchJobTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-08-25T15:00:00Z"), ZoneOffset.UTC);

    private static final UsageAlert ALERT = new UsageAlert(
            UsageAlertId.create(),
            UsageCounterName.of("identification"),
            AlertScope.DAILY,
            AlertKind.WARNING,
            "daily-2026-08-25",
            "daily identification budget warning: 40/50 used",
            CLOCK.instant(),
            false,
            false);

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void emailsClaimedAlertExactlyOnceAcrossRepeatedDispatches() {
        nte.getNamed(UsageAlertTestEntitySource.class).insert(ALERT);
        UsageCommand command = UsagesTestContext.create(nte, 80, CLOCK).usageCommand();
        CountingEmailSender sender = new CountingEmailSender(true);
        AlertEmailer emailer = new AlertEmailer(sender, new UsageProperties(80, "alerts@example.com"));
        AlertDispatchJob job = new AlertDispatchJob(command, emailer);

        job.dispatch();
        job.dispatch();

        assertThat(sender.sendCount.get()).isEqualTo(1);
        assertThat(nte.getNamed(UsageAlertTestEntitySource.class).getByName(ALERT.id()).orElseThrow().emailed())
                .as("the claim marks the alert emailed")
                .isTrue();
    }

    @Test
    void failedSendLeavesTheAlertClaimableOnTheNextTick() {
        nte.getNamed(UsageAlertTestEntitySource.class).insert(ALERT);
        UsageCommand command = UsagesTestContext.create(nte, 80, CLOCK).usageCommand();
        CountingEmailSender sender = new CountingEmailSender(false, true);
        AlertEmailer emailer = new AlertEmailer(sender, new UsageProperties(80, "alerts@example.com"));
        AlertDispatchJob job = new AlertDispatchJob(command, emailer);

        job.dispatch();

        assertThat(emailed())
                .as("a send that did not go out gives the claim back")
                .isFalse();

        job.dispatch();
        job.dispatch();

        assertThat(sender.sendCount.get())
                .as("the failed alert is sent again on the next tick, then not again")
                .isEqualTo(2);
        assertThat(emailed()).isTrue();
    }

    private Boolean emailed() {
        return nte.getNamed(UsageAlertTestEntitySource.class).getByName(ALERT.id()).orElseThrow().emailed();
    }

    /**
     * Counts {@link EmailSender#send} invocations and answers each from a script, the last answer repeating. The mail
     * sender is the outside world here.
     */
    private static final class CountingEmailSender implements EmailSender {

        private final AtomicInteger sendCount = new AtomicInteger();
        private final Deque<Boolean> answers;

        private CountingEmailSender(Boolean... answers) {
            this.answers = new ArrayDeque<>(List.of(answers));
        }

        @Override
        public boolean send(EmailMessage message) {
            sendCount.incrementAndGet();
            return answers.size() > 1 ? answers.pop() : answers.peek();
        }
    }
}
