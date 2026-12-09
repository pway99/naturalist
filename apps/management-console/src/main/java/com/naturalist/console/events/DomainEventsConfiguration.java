package com.naturalist.console.events;

import com.naturalist.events.DomainEvents;
import com.naturalist.events.InMemoryDomainEvents;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The application's in-process event port: one background delivery thread, closed with the context. */
@Configuration
class DomainEventsConfiguration {

    @Bean(destroyMethod = "close")
    DomainEvents domainEvents() {
        return new InMemoryDomainEvents();
    }
}
