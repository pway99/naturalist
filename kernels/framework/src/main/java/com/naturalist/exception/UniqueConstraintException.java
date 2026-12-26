package com.naturalist.exception;

import com.naturalist.ddd.Named;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

public class UniqueConstraintException extends RuntimeException {

    private static final Observer observer = Observer.forClass(UniqueConstraintException.class);

    final Observable entity;
    final String name;
    final Object value;

    public UniqueConstraintException(Named<?> entity, String name, Object value) {
        this(entity, name, value, null);
    }

    /** For a violation the database found: {@code cause} is its own exception, which carries the error code. */
    public UniqueConstraintException(Named<?> entity, String name, Object value, @Nullable Throwable cause) {
        super("%s:: %s is not unique: %s".formatted(typeOf(entity), name, value), cause);
        this.entity = entity;
        this.name = name;
        this.value = value;
    }

    /** The entity's type for the message, or words in its place: an exception's constructor never throws. */
    private static String typeOf(Named<?> entity) {
        return observer.arguments("typeOf", i -> i.namedEntity(entity, "entity"))
                .observe(Level.WARN)
                .whenValid(() -> entity.getClass().getSimpleName())
                .otherwise(() -> "no valid entity given");
    }
}
