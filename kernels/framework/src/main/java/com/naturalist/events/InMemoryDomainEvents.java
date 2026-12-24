package com.naturalist.events;

import com.naturalist.observability.Observer;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * {@link DomainEvents} that delivers each handled type of event or request on its own lane: one daemon thread per
 * type, named {@code domain-events-<SimpleName>}, created at the type's first delivery. A sender never waits on a
 * handler, those of one type arrive in the order they were sent, and a slow handler of one type (a batch of model
 * calls) never delays another type's delivery. In-process only.
 */
public final class InMemoryDomainEvents extends Subscriptions implements AutoCloseable {

    private static final Observer observer = Observer.forClass(InMemoryDomainEvents.class);

    /** The lane of each subscribed type; guarded by {@code this}, as {@link #closed} is. */
    private final Map<Class<?>, ExecutorService> lanes = new HashMap<Class<?>, ExecutorService>();

    private boolean closed;

    /**
     * The lane of {@code type}, created on first use. After {@link #close()} the lane is shut down, so a delivery
     * handed to it is rejected (and noticed by {@link Subscriptions}); a lane shut before its first task starts no
     * thread.
     */
    @Override
    synchronized Executor lane(Class<?> type) {
        observer.arguments("lane", i -> i.notNull(type, "type")).throwWhenInvalid();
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
