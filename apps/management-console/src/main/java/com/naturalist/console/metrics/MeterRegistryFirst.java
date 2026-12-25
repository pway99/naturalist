package com.naturalist.console.metrics;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Metrics;
import org.springframework.beans.factory.BeanFactoryInitializer;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Creates the app's meter registries before any other singleton, so every count reaches Prometheus.
 *
 * <p>Our code counts on {@link Metrics#globalRegistry}, never on an injected {@link MeterRegistry}, so Spring cannot
 * see that a bean depends on one. Left alone, it creates Boot's registry late, and Boot adds it to the global
 * registry only then. A count made while the app starts, such as a configuration bean's {@code smtp} or
 * {@code turnstile} violation in log-only mode (ADR-027), reached no registry and never showed on the dashboard.
 * Spring runs a {@link BeanFactoryInitializer} after the bean post-processors are registered, so Boot's
 * post-processor still attaches the registry to the global one, and before the other singletons are created.
 */
@Configuration
class MeterRegistryFirst {

    @Bean
    static BeanFactoryInitializer<ListableBeanFactory> meterRegistriesFirst() {
        return beanFactory -> beanFactory.getBeansOfType(MeterRegistry.class);
    }
}
