package com.naturalist.console.account;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Property-bound deployment policy under {@code naturalist.access.*} for how vision access is
 * granted. {@code grantPolicy} is one of {@code self-serve} (verifying email immediately grants
 * VISION) or {@code request} (verifying email leaves the account BROWSE_ONLY until an admin
 * grants VISION) — see {@link com.naturalist.account.AccountPolicy}. Defaults to
 * {@code self-serve} when unset.
 */
@ConfigurationProperties("naturalist.access")
public record AccountProperties(String grantPolicy) {

    private static final Observer observer = Observer.forClass(AccountProperties.class);

    public AccountProperties {
        // unset is normal: it is counted at INFO and the default stands in
        String given = grantPolicy;
        grantPolicy = observer.arguments("constructor", i -> i
                .notBlank(given, "grantPolicy"))
                .observe(Level.INFO)
                .whenValid(() -> given)
                .otherwise(() -> "self-serve");
    }
}
