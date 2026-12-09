package com.naturalist.events;

import com.naturalist.ddd.ValueObject;

import java.util.function.Consumer;

/**
 * An in-process event port: a publisher hands an event over, every subscriber whose type matches
 * receives it. A handler that throws is counted and never stops the handlers after it.
 *
 * <p>Delivery stays inside one JVM. A second application instance would not hear the event; it
 * needs another transport behind this port.
 */
public interface DomainEvents {

    /** Hands {@code event} to every subscriber whose type it is an instance of. */
    <E extends ValueObject> void publish(E event);

    /** Registers {@code handler} for {@code type} and its subtypes. */
    <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler);

    /**
     * A synchronous implementation: delivery happens on the publishing thread, in subscription
     * order, before {@link #publish} returns. For test graphs.
     */
    static DomainEvents immediate() {
        return new ImmediateDomainEvents();
    }
}
