package com.naturalist.events;

import com.naturalist.ddd.DomainEvent;
import com.naturalist.ddd.Request;

import java.util.function.Consumer;

/**
 * An in-process port for the two things one part of the app tells another: that something happened
 * ({@link DomainEvent}, {@link #publish}), and that something should be done ({@link Request}, {@link #request}).
 * Both are delivered the same way: one that breaks its own rules is refused to its sender, every handler whose type matches receives it, and a handler that throws is counted
 * and never stops the handlers after it.
 *
 * <p>Delivery stays inside one JVM. A second application instance would not hear the event; it
 * needs another transport behind this port.
 */
public interface DomainEvents {

    /** Hands {@code event} to every subscriber whose type it is an instance of. */
    <E extends DomainEvent> void publish(E event);

    /** Registers {@code handler} for {@code type} and its subtypes. */
    <E extends DomainEvent> void subscribe(Class<E> type, Consumer<? super E> handler);

    /**
     * Asks for {@code request} to be done by whoever handles its type. The caller hears neither a refusal nor a
     * failure, and a request nobody handles is dropped.
     */
    <R extends Request> void request(R request);

    /** Registers {@code handler} to do the requests of {@code type} and its subtypes. */
    <R extends Request> void onRequest(Class<R> type, Consumer<? super R> handler);

    /**
     * A synchronous implementation: delivery happens on the publishing thread, in subscription
     * order, before {@link #publish} or {@link #request} returns. For test graphs.
     */
    static DomainEvents immediate() {
        return new ImmediateDomainEvents();
    }
}
