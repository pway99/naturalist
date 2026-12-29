package com.naturalist.console.email;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.apache.commons.lang3.StringUtils;

/**
 * Property-bound email settings under {@code naturalist.email.*}.
 *
 * <p>{@code from} is the envelope sender used on outbound mail (verification / reset links,
 * usage alerts). Defaults to a {@code naturalist.local} no-reply address when unset — good
 * enough for the log-only dev sender, overridden per deployment once a real sending domain is
 * configured.
 *
 * <p>{@code publicUrl} is the <strong>only</strong> origin an emailed link may be built from
 * ({@code https://naturalist.example}, no trailing slash). It is deliberately never derived
 * from the incoming request: a link built from the request's {@code Host} header (or an
 * unconfigured {@code X-Forwarded-Host}) lets an attacker who registers or resets with a
 * forged host put <em>their</em> origin in the victim's email, and the single-use token is
 * surrendered when the victim clicks it. Defaults to {@code http://localhost:8080} so a
 * deployment that forgets to set it sends links that fail safely (they go nowhere), never
 * links that go somewhere else.
 *
 * <p>{@code logOnly} is the explicit opt-in to the kernel's {@code LoggingEmailSender} when
 * no {@code spring.mail.*} transport is configured. It defaults to {@code false} and the
 * composition root refuses to boot without a transport unless it is {@code true}: the
 * log-only sender writes every verification and reset token to the log beside the recipient's
 * address, which in a deployment is an account-takeover primitive for anyone with log access.
 * Dev and CI set it; a deployment never should.
 */
@ConfigurationProperties("naturalist.email")
public record EmailProperties(String from, String publicUrl, boolean logOnly) {

    private static final Observer observer = Observer.forClass(EmailProperties.class);

    public EmailProperties {
        MethodObserver methodObserver = observer.forMethod("constructor");
        // unset is normal: it is counted at INFO and the default stands in
        String givenFrom = from;
        from = methodObserver.arguments(i -> i
                .notBlank(givenFrom, "from"))
                .observe(Level.INFO)
                .whenValid(() -> givenFrom)
                .otherwise(() -> "no-reply@naturalist.local");
        String givenUrl = publicUrl;
        publicUrl = methodObserver.arguments(i -> i
                .notBlank(givenUrl, "publicUrl"))
                .observe(Level.INFO)
                .whenValid(() -> StringUtils.removeEnd(givenUrl, "/"))
                .otherwise(() -> "http://localhost:8080");
    }
}
