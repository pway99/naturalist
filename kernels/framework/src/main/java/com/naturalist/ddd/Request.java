package com.naturalist.ddd;

import com.naturalist.observability.Observable;

/**
 * Asks for something to be done: "describe these ranks". Whoever takes it may refuse it, and the work may fail.
 * <p>
 * A {@code Request} is an immutable record, equal by value. It carries what the work needs and nothing about how it is
 * done. Its {@link #invariants()} say whether the work can be asked for; whoever does the work checks what it uses.
 * <p>
 * Contrast with {@link Criteria}, which asks a question and changes nothing, and with {@link DomainEvent}, which says
 * what already happened. {@link com.naturalist.events.DomainEvents#request} sends one to be done in the background.
 *
 * @see Criteria
 * @see DomainEvent
 */
public interface Request extends Observable {
}
