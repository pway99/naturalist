package com.naturalist.exception;

import com.naturalist.ddd.Named;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;

public class ForeignKeyConstraintException extends RuntimeException {

    private static final Observer observer = Observer.forClass(ForeignKeyConstraintException.class);

    final Observable entity;
    final String name;
    final Object foreignValue;

    public ForeignKeyConstraintException(Named<?> entity, String name, Object foreignValue) {
        super("%s:: %s references unknown %s".formatted(typeOf(entity), name, foreignValue));
        this.entity = entity;
        this.name = name;
        this.foreignValue = foreignValue;
    }

    /** The entity's type for the message, or words in its place: an exception's constructor never throws. */
    private static String typeOf(Named<?> entity) {
        return observer.arguments("typeOf", i -> i.namedEntity(entity, "entity"))
                .observe(Level.WARN)
                .whenValid(() -> entity.getClass().getSimpleName())
                .otherwise(() -> "no valid entity given");
    }
}
