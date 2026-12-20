package com.naturalist.exception;

import com.naturalist.ddd.Named;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;

public class PrimaryKeyConstraintException extends RuntimeException {

    private static final Observer observer = Observer.forClass(PrimaryKeyConstraintException.class);

    final Observable entity;

    public PrimaryKeyConstraintException(Named<?> entity) {
        super("Duplicate Primary Key: %s".formatted(keyOf(entity)));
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
