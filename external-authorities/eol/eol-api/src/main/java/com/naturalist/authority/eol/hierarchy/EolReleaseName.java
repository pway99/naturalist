package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Locale;

/**
 * Natural key of an imported hierarchy release: {@code dh-} and the version with dots as
 * hyphens, e.g. {@code dh-3-2} for version 3.2.
 */
public final class EolReleaseName extends EntityName {

    private static final Observer observer = Observer.forClass(EolReleaseName.class);

    private EolReleaseName(String value) {
        super(value);
    }

    public static EolReleaseName of(String value) {
        return new EolReleaseName(value);
    }

    /** The name of the release at {@code version}, e.g. {@code "3.2"} gives {@code dh-3-2}. */
    public static EolReleaseName forVersion(@Nullable String version) {
        observer.arguments("forVersion", i -> i
                .notBlank(version, "version"))
                .throwWhenInvalid();
        return new EolReleaseName("dh-" + version.replace('.', '-').toLowerCase(Locale.ROOT));
    }

    @Override
    protected int maxLength() {
        return 16;
    }
}
