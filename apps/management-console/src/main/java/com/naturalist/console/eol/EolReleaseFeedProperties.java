package com.naturalist.console.eol;

import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Locale;
import java.util.Set;

/**
 * {@code naturalist.eol.release-feed}: {@code zenodo} or {@code fixture}, where the DH release watch asks for the
 * newest published release. It has no default, like {@code naturalist.vision.provider}: a deployment that forgets it
 * fails boot rather than silently watching a fixture.
 */
@ConfigurationProperties("naturalist.eol")
public record EolReleaseFeedProperties(String releaseFeed) {

    static final String ZENODO = "zenodo";
    static final String FIXTURE = "fixture";

    private static final Set<String> ALLOWED = Set.of(ZENODO, FIXTURE);

    private static final Observer observer = Observer.forClass(EolReleaseFeedProperties.class);

    public EolReleaseFeedProperties {
        MethodObserver methodObserver = observer.forMethod("constructor");
        String given = releaseFeed;
        methodObserver.arguments(i -> i
                .notBlank(given, "releaseFeed"))
                .throwWhenInvalid(() -> new IllegalArgumentException(
                        "naturalist.eol.release-feed must be set: zenodo or fixture"));
        String normalized = given.strip().toLowerCase(Locale.ROOT);
        methodObserver.arguments(i -> i
                .isTrue(ALLOWED.contains(normalized), "releaseFeed.allowed"))
                .throwWhenInvalid(() -> new IllegalArgumentException(
                        "naturalist.eol.release-feed must be zenodo or fixture (was '" + given + "')"));
        releaseFeed = normalized;
    }
}
