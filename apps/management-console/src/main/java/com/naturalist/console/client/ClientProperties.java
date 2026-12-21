package com.naturalist.console.client;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where the naturalist app's built files are, under {@code naturalist.client.*} (ADR-030 D6). {@code root} is the
 * directory the {@code Dockerfile}'s {@code ui-build} stage writes, beside the jar; the image sets it through
 * {@code NATURALIST_CLIENT_ROOT}. Unset or blank, the app serves no client, as in development and in the app's tests.
 */
@ConfigurationProperties("naturalist.client")
public record ClientProperties(String root) {
}
