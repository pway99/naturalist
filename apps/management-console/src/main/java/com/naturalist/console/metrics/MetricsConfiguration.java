package com.naturalist.console.metrics;

import com.naturalist.metrics.prometheus.PrometheusMetricsSource;
import com.naturalist.observability.metrics.MetricsSource;
import com.naturalist.resilience.Resilience;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the console's {@link MetricsSource} to the Prometheus adapter, under the
 * {@value PrometheusMetricsSource#STRATEGY} strategy registered in {@code ResilienceConfiguration}.
 */
@Configuration
@EnableConfigurationProperties(MetricsProperties.class)
public class MetricsConfiguration {

    @Bean
    MetricsSource metricsSource(MetricsProperties properties, Resilience resilience) {
        return PrometheusMetricsSource.create(properties.url(), properties.timeout(), resilience);
    }
}
