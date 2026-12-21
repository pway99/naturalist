package com.naturalist.console.client;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Serves the naturalist app's static files under {@code /app} (ADR-030 D6, D9), from {@code naturalist.client.root}.
 *
 * <p>Two handlers on that directory, and nothing else: Spring's default static locations, and so the console's
 * {@code /css}, {@code /js} and {@code /images}, are left as they are. SvelteKit's hashed files under
 * {@code /app/_app/immutable/} never change, so they are cached for a year and a missing one is a 404. Everything
 * else under {@code /app} is revalidated on every request, so a new {@code index.html} reaches the browser at once,
 * and a path that names a route of the client answers {@code index.html} ({@link ClientFallbackResolver}).
 *
 * <p>The resource chain does not cache its resolutions: its cache has no bound, and every deep link a visitor types
 * would add an entry.
 */
@Configuration
@EnableConfigurationProperties(ClientProperties.class)
class ClientConfiguration implements WebMvcConfigurer {

    static final String PREFIX = "/app";

    private static final Observer observer = Observer.forClass(ClientConfiguration.class);
    private static final Duration IMMUTABLE_FOR = Duration.ofDays(365);

    private final ClientProperties properties;

    ClientConfiguration(ClientProperties properties) {
        this.properties = properties;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        if (StringUtils.isBlank(properties.root())) {
            return;
        }
        Path root = Path.of(properties.root()).toAbsolutePath().normalize();
        Path index = root.resolve("index.html");
        // A root without an index is a broken image: the console keeps working, and /app answers 404 until it is fixed.
        if (observer.state("addResourceHandlers", s -> s.isTrue(Files.isRegularFile(index), "clientIndex"))
                .observe(Level.WARN)
                .isNotValid()) {
            return;
        }
        String location = root.toUri().toString();
        registry.addResourceHandler(PREFIX + "/_app/immutable/**")
                .addResourceLocations(location + "_app/immutable/")
                .setCacheControl(CacheControl.maxAge(IMMUTABLE_FOR).cachePublic().immutable())
                .resourceChain(false);
        registry.addResourceHandler(PREFIX + "/**")
                .addResourceLocations(location)
                .setCacheControl(CacheControl.noCache())
                .resourceChain(false)
                .addResolver(new ClientFallbackResolver(new FileSystemResource(index)));
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        if (StringUtils.isNotBlank(properties.root())) {
            registry.addRedirectViewController(PREFIX, PREFIX + "/");
            // A resource handler refuses an empty path before any resolver runs, so the prefix itself is a forward.
            registry.addViewController(PREFIX + "/").setViewName("forward:" + PREFIX + "/index.html");
        }
    }
}
