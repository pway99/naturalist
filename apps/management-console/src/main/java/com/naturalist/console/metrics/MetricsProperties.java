package com.naturalist.console.metrics;

import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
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

    private static final Observer observer = Observer.forClass(MetricsProperties.class);

    public MetricsProperties {
        MethodObserver methodObserver = observer.forMethod("constructor");
        // unset is normal: it is counted at INFO and the default stands in
        URI givenUrl = url;
        url = methodObserver.arguments(i -> i
                .notNull(givenUrl, "url"))
                .observe(Level.INFO)
                .whenValid(() -> givenUrl)
                .otherwise(() -> URI.create("http://localhost:9090"));
        Duration givenTimeout = timeout;
        timeout = methodObserver.arguments(i -> i
                .notNull(givenTimeout, "timeout"))
                .observe(Level.INFO)
                .whenValid(() -> givenTimeout)
                .otherwise(() -> Duration.ofSeconds(2));
    }
}
