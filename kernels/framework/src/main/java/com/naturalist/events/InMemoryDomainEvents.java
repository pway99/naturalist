package com.naturalist.events;

import com.naturalist.ddd.ValueObject;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * {@link DomainEvents} that delivers each subscribed event type on its own lane: one daemon thread per type, named
 * {@code domain-events-<SimpleName>}, created at the type's first delivery. A publisher never waits on a handler,
 * events of one type arrive in publish order, and a slow handler of one type (a batch of model calls) never delays
 * another type's delivery. In-process only.
 */
public final class InMemoryDomainEvents implements DomainEvents, AutoCloseable {

    private final Subscriptions subscriptions = new Subscriptions();

    /** The lane of each subscribed type; guarded by {@code this}, as {@link #closed} is. */
    private final Map<Class<?>, ExecutorService> lanes = new HashMap<Class<?>, ExecutorService>();

    private boolean closed;

    @Override
    public <E extends ValueObject> void publish(E event) {
        subscriptions.publish(event, this::lane);
    }

    @Override
    public <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler) {
        subscriptions.subscribe(type, handler);
    }

    /**
     * The lane of {@code type}, created on first use. After {@link #close()} the lane is shut down, so a delivery
     * handed to it is rejected (and noticed by {@link Subscriptions}); a lane shut before its first task starts no
     * thread.
     */
    private synchronized Executor lane(Class<?> type) {
        ExecutorService lane = lanes.computeIfAbsent(type, InMemoryDomainEvents::newLane);
        if (closed) {
            lane.shutdown();
        }
        return lane;
    }

    private static ExecutorService newLane(Class<?> type) {
        String name = "domain-events-" + type.getSimpleName();
        return Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public synchronized void close() {
        closed = true;
        lanes.values().forEach(ExecutorService::shutdown);
    }
}
