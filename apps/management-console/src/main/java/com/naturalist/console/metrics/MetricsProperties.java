package com.naturalist.console.metrics;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/**
 * Where the console finds Prometheus, and how long it waits for each answer.
 *
 * @param url     Prometheus's base URL; {@code http://prometheus:9090} under compose
 * @param timeout connect and read timeout for each query
 */
@ConfigurationProperties("naturalist.metrics.prometheus")
public record MetricsProperties(URI url, Duration timeout) {

    public MetricsProperties {
        if (url == null) {
            url = URI.create("http://localhost:9090");
        }
        if (timeout == null) {
            timeout = Duration.ofSeconds(2);
        }
    }
}
