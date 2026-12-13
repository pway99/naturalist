package com.naturalist.console.cache;

import com.naturalist.cache.InMemoryKeyedCaches;
import com.naturalist.cache.KeyedCaches;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The application's keyed-cache port: in-memory today, the one place another store would swap in. */
@Configuration
class CacheConfiguration {

    @Bean
    KeyedCaches keyedCaches() {
        return new InMemoryKeyedCaches();
    }
}
