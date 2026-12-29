package com.naturalist.console.images;

import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Property-bound location of the image store under {@code naturalist.images.*}. {@code root} is the
 * filesystem directory holding one {@code <space>/} subdirectory per domain; it defaults to
 * {@code data/images} when unset or blank.
 */
@ConfigurationProperties("naturalist.images")
public record ImageStoreProperties(String root) {

    private static final Observer observer = Observer.forClass(ImageStoreProperties.class);

    public ImageStoreProperties {
        // unset is normal: it is counted at INFO and the default stands in
        String given = root;
        root = observer.arguments("constructor", i -> i
                .notBlank(given, "root"))
                .observe(Level.INFO)
                .whenValid(() -> given)
                .otherwise(() -> "data/images");
    }
}
