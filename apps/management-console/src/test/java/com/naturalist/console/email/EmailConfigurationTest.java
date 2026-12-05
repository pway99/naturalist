package com.naturalist.console.email;

import com.naturalist.notification.EmailSender;
import com.naturalist.notification.LoggingEmailSender;
import com.naturalist.notification.spring.SmtpEmailSender;
import com.naturalist.test.observability.ObserverCounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.MailSender;
import org.springframework.mail.SimpleMailMessage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The transport choice fails closed. No Spring context: the configuration method is called
 * directly with a real (empty or populated) bean-factory {@link ObjectProvider}, so the
 * question is only which sender comes back — or whether boot is refused — and what is observed.
 */
class EmailConfigurationTest {

    @RegisterExtension
    final ObserverCounts counts = ObserverCounts.create();

    private final EmailConfiguration configuration = new EmailConfiguration();

    @Test
    void noTransport_andNoLogOnlyOptIn_refusesToBoot_andIsObserved() {
        assertThatThrownBy(() -> configuration.emailSender(noMailSender(), properties(false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("naturalist.email.log-only=true");

        assertThat(counts.violations("EmailConfiguration.emailSender.transportConfigured")).hasSize(1);
        assertThat(counts.violations("EmailConfiguration.emailSender.smtp")).hasSize(1);
    }

    @Test
    void noTransport_withLogOnlyOptIn_wiresTheLoggingSender_andKeepsTheSmtpViolationVisible() {
        EmailSender sender = configuration.emailSender(noMailSender(), properties(true));

        assertThat(sender).isInstanceOf(LoggingEmailSender.class);
        assertThat(counts.violations("EmailConfiguration.emailSender.transportConfigured")).isEmpty();
        assertThat(counts.violations("EmailConfiguration.emailSender.smtp")).hasSize(1);
    }

    @Test
    void mailSenderPresent_wiresSmtp_regardlessOfTheFlag() {
        EmailSender sender = configuration.emailSender(mailSender(), properties(false));

        assertThat(sender).isInstanceOf(SmtpEmailSender.class);
        assertThat(counts.violations("EmailConfiguration.emailSender.transportConfigured")).isEmpty();
        assertThat(counts.violations("EmailConfiguration.emailSender.smtp")).isEmpty();
    }

    private static EmailProperties properties(boolean logOnly) {
        return new EmailProperties("no-reply@example.com", "http://naturalist.test", logOnly);
    }

    private static ObjectProvider<MailSender> noMailSender() {
        return new DefaultListableBeanFactory().getBeanProvider(MailSender.class);
    }

    private static ObjectProvider<MailSender> mailSender() {
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("mailSender", new MailSender() {
            @Override
            public void send(SimpleMailMessage simpleMessage) {
            }

            @Override
            public void send(SimpleMailMessage... simpleMessages) {
            }
        });
        return factory.getBeanProvider(MailSender.class);
    }
}
