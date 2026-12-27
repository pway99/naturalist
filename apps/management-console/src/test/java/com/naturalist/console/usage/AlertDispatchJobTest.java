package com.naturalist.console.usage;

import java.util.List;
import java.lang.reflect.Proxy;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.notification.EmailSenderMock;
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
        EmailSenderMock sender = new EmailSenderMock();
        AlertEmailer emailer = new AlertEmailer(sender, new UsageProperties(80, "alerts@example.com"));
        AlertDispatchJob job = new AlertDispatchJob(command, emailer);

        job.dispatch();
        job.dispatch();

        assertThat(sender.messages()).hasSize(1);
        assertThat(nte.getNamed(UsageAlertTestEntitySource.class).getByName(ALERT.id()).orElseThrow().emailed())
                .as("the claim marks the alert emailed")
                .isTrue();
    }

    @Test
    void failedSendLeavesTheAlertClaimableOnTheNextTick() {
        nte.getNamed(UsageAlertTestEntitySource.class).insert(ALERT);
        UsageCommand command = UsagesTestContext.create(nte, 80, CLOCK).usageCommand();
        EmailSenderMock sender = new EmailSenderMock().failNext();
        AlertEmailer emailer = new AlertEmailer(sender, new UsageProperties(80, "alerts@example.com"));
        AlertDispatchJob job = new AlertDispatchJob(command, emailer);

        job.dispatch();

        assertThat(emailed())
                .as("a send that did not go out gives the claim back")
                .isFalse();

        job.dispatch();
        job.dispatch();

        assertThat(sender.messages())
                .as("the failed alert is sent again on the next tick, then not again")
                .hasSize(2);
        assertThat(emailed()).isTrue();
    }

    private Boolean emailed() {
        return nte.getNamed(UsageAlertTestEntitySource.class).getByName(ALERT.id()).orElseThrow().emailed();
    }

    /** An alert that is not valid is counted and not sent; the others are. */
    @Test
    void anInvalidAlertIsCountedAndTheOthersAreSent() {
        UsageAlert invalid = new UsageAlert(null, null, null, null, null, null, null, false, false);
        UsageCommand command = (UsageCommand) Proxy.newProxyInstance(UsageCommand.class.getClassLoader(),
                new Class<?>[]{UsageCommand.class}, (proxy, method, args) -> List.of(invalid, ALERT));
        EmailSenderMock sender = new EmailSenderMock();

        new AlertDispatchJob(command, new AlertEmailer(sender, new UsageProperties(80, "alerts@example.com"))).dispatch();

        assertThat(sender.messages()).hasSize(1);
        assertThat(nte.counts().violationsUnder("AlertDispatchJob.dispatch.alert")).isNotEmpty();
    }
}
