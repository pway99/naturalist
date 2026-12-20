package com.naturalist.exception;

import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Named;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

/**
 * Thrown when an entity the caller named is not stored. Built from the entity when the caller has
 * one in hand (an update of a row that is gone), or from its name when the caller has only the key
 * (a rename or a lookup of a name nobody stored).
 */
public class EntityNotFoundException extends RuntimeException {

    private static final Observer observer = Observer.forClass(EntityNotFoundException.class);

    final @Nullable Observable entity;
    final @Nullable EntityName name;

    public EntityNotFoundException(Named<?> entity) {
        super("Entity Not Found: %s".formatted(keyOf(entity)));
        this.entity = entity;
        this.name = null;
    }

    public EntityNotFoundException(EntityName name) {
        super("Entity Not Found: %s".formatted(NamedValues.value(name)));
        this.entity = null;
        this.name = name;
    }

    /** The entity's key for the message, or words in its place: an exception's constructor never throws. */
    private static String keyOf(Named<?> entity) {
        return observer.arguments("keyOf", i -> i.namedEntity(entity, "entity"))
                .observe(Level.WARN)
                .whenValid(() -> String.valueOf(entity.key()))
                .otherwise(() -> "no valid entity given");
    }
}
