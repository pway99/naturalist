package com.naturalist.exception;

import com.naturalist.ddd.Named;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;

public class UniqueConstraintException extends RuntimeException {

    private static final Observer observer = Observer.forClass(UniqueConstraintException.class);

    final Observable entity;
    final String name;
    final Object value;

    public UniqueConstraintException(Named<?> entity, String name, Object value) {
        super("%s:: %s is not unique: %s".formatted(typeOf(entity), name, value));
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
