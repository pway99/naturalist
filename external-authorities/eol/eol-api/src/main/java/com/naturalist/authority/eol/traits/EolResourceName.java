package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.EntityName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.regex.Pattern;

/** Natural key of an EOL resource (a source dataset): {@code resource-} and EOL's numeric id, e.g. {@code resource-499}. */
public final class EolResourceName extends EntityName {

    private static final String PREFIX = "resource-";
    private static final Pattern RESOURCE = Pattern.compile("^resource-[1-9][0-9]{0,9}$");
    private static final Observer observer = Observer.forClass(EolResourceName.class);

    private EolResourceName(String value) {
        super(value);
    }

    public static EolResourceName of(String slug) {
        return new EolResourceName(slug);
    }

    /** The name of the resource with EOL's id {@code resourceId}, which is at least 1. */
    public static EolResourceName forResourceId(@Nullable Integer resourceId) {
        observer.arguments("forResourceId", i -> i
                .atLeast(resourceId, 1, "resourceId"))
                .throwWhenInvalid();
        return new EolResourceName(PREFIX + resourceId);
    }

    /** EOL's numeric resource id. */
    public int resourceId() {
        observer.state("resourceId", s -> s
                .isTrue(hasResourceIdForm(), "resourceIdForm"))
                .throwWhenInvalid();
        return Integer.parseInt(value().substring(PREFIX.length()));
    }

    /** True when the name is {@code resource-} and an id that fits an {@code int}, as {@link #forResourceId} builds it. */
    private boolean hasResourceIdForm() {
        return value() != null
                && RESOURCE.matcher(value()).matches()
                && Long.parseLong(value().substring(PREFIX.length())) <= Integer.MAX_VALUE;
    }

    @Override
    protected int maxLength() {
        return 24;
    }
}
