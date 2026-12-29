package com.naturalist.console;

import java.util.Locale;
import java.util.Set;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code naturalist.vision.provider}: {@code none} or {@code anthropic} (ADR-028). It has no
 * default, like {@code AdminProperties}: a deployment that forgets it fails boot rather than
 * silently running the no-op, and an exported variable can never select a vendor by itself.
 */
@ConfigurationProperties("naturalist.vision")
public record VisionProperties(String provider) {

    private static final Observer observer = Observer.forClass(VisionProperties.class);

    private static final Set<String> ALLOWED = Set.of("none", "anthropic");

    public VisionProperties {
        MethodObserver methodObserver = observer.forMethod("constructor");
        String given = provider;
        methodObserver.arguments(i -> i
                .notBlank(given, "provider"))
                .throwWhenInvalid(() -> new IllegalArgumentException(
                        "naturalist.vision.provider must be set: none or anthropic"));
        String normalized = given.strip().toLowerCase(Locale.ROOT);
        methodObserver.arguments(i -> i
                .isTrue(ALLOWED.contains(normalized), "provider.allowed"))
                .throwWhenInvalid(() -> new IllegalArgumentException(
                        "naturalist.vision.provider must be none or anthropic (was '" + given + "')"));
        provider = normalized;
    }
}
