package com.naturalist.console.eol;

import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Locale;

/**
 * {@code naturalist.eol.release-feed}: {@code zenodo} or {@code fixture}, where the DH release watch asks for the
 * newest published release. It has no default, like {@code naturalist.vision.provider}: a deployment that forgets it
 * fails boot rather than silently watching a fixture.
 */
@ConfigurationProperties("naturalist.eol")
public record EolReleaseFeedProperties(String releaseFeed) {

    static final String ZENODO = "zenodo";
    static final String FIXTURE = "fixture";

    public EolReleaseFeedProperties {
        if (StringUtils.isBlank(releaseFeed)) {
            throw new IllegalArgumentException("naturalist.eol.release-feed must be set: zenodo or fixture");
        }
        String normalized = releaseFeed.strip().toLowerCase(Locale.ROOT);
        if (!normalized.equals(ZENODO) && !normalized.equals(FIXTURE)) {
            throw new IllegalArgumentException(
                    "naturalist.eol.release-feed must be zenodo or fixture (was '" + releaseFeed + "')");
        }
        releaseFeed = normalized;
    }
}
