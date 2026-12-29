package com.naturalist.console.secrets;

import java.util.Locale;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code naturalist.secrets.*}: which source supplies deployment secrets (ADR-028).
 * {@code source} is {@code environment} (the default) or {@code file}; {@code directory}
 * is required for {@code file}.
 */
@ConfigurationProperties("naturalist.secrets")
public record SecretsProperties(String source, String directory) {

    private static final Observer observer = Observer.forClass(SecretsProperties.class);

    public SecretsProperties {
        // unset is normal: it is counted at INFO and the default stands in
        String given = source;
        source = observer.arguments("constructor", i -> i
                .notBlank(given, "source"))
                .observe(Level.INFO)
                .whenValid(() -> given.strip().toLowerCase(Locale.ROOT))
                .otherwise(() -> "environment");
    }
}
