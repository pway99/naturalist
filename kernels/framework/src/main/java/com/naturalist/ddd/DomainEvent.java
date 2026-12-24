package com.naturalist.ddd;

import com.naturalist.observability.Observable;

/**
 * Says that something happened: "this clade was saved". It cannot be refused; whoever hears it can only react.
 * <p>
 * A {@code DomainEvent} is an immutable record, equal by value, named for what happened. The publisher asks for nothing
 * and does not know who listens. Its {@link #invariants()} say whether it names what happened.
 * <p>
 * It is a message and is never stored. A record of something that happened in the field, such as an irrigation or a
 * tillage, has an identity and is an {@link Entity}. Contrast also with {@link Request}, which asks for something to be
 * done. {@link com.naturalist.events.DomainEvents#publish} delivers one.
 *
 * @see Request
 * @see Entity
 */
public interface DomainEvent extends Observable {
}
