package com.naturalist.exception;

import com.naturalist.ddd.Named;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

public class PrimaryKeyConstraintException extends RuntimeException {

    private static final Observer observer = Observer.forClass(PrimaryKeyConstraintException.class);

    final Observable entity;

    public PrimaryKeyConstraintException(Named<?> entity) {
        this(entity, null);
    }

    /** For a violation the database found: {@code cause} is its own exception, which carries the error code. */
    public PrimaryKeyConstraintException(Named<?> entity, @Nullable Throwable cause) {
        super("Duplicate Primary Key: %s".formatted(keyOf(entity)), cause);
        this.entity = entity;
    }

    /** The entity's key for the message, or words in its place: an exception's constructor never throws. */
    private static String keyOf(Named<?> entity) {
        return observer.arguments("keyOf", i -> i.namedEntity(entity, "entity"))
                .observe(Level.WARN)
                .whenValid(() -> String.valueOf(entity.key()))
                .otherwise(() -> "no valid entity given");
    }
}
