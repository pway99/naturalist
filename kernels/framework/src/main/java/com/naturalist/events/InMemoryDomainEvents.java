package com.naturalist.events;

import com.naturalist.ddd.ValueObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * {@link DomainEvents} that delivers on one daemon thread named {@code domain-events}, so a
 * publisher never waits on a handler and events arrive in publish order. In-process only.
 */
public final class InMemoryDomainEvents implements DomainEvents, AutoCloseable {

    private final Subscriptions subscriptions = new Subscriptions();

    private final ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "domain-events");
        thread.setDaemon(true);
        return thread;
    });

    @Override
    public <E extends ValueObject> void publish(E event) {
        subscriptions.publish(event, executor);
    }

    @Override
    public <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler) {
        subscriptions.subscribe(type, handler);
    }

    @Override
    public void close() {
        executor.shutdown();
    }
}
