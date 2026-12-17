package com.naturalist.events;

import com.naturalist.ddd.ValueObject;

import java.util.function.Consumer;

final class ImmediateDomainEvents implements DomainEvents {

    private final Subscriptions subscriptions = new Subscriptions();

    @Override
    public <E extends ValueObject> void publish(E event) {
        subscriptions.publish(event, type -> Runnable::run);
    }

    @Override
    public <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler) {
        subscriptions.subscribe(type, handler);
    }
}
