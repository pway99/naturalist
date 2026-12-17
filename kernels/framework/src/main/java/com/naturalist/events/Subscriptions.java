package com.naturalist.events;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;

/** The subscriber list and the delivery rule both {@link DomainEvents} implementations share. */
final class Subscriptions {

    private static final Observer observer = Observer.forClass(Subscriptions.class);

    private record Subscription<E extends ValueObject>(Class<E> type, Consumer<? super E> handler) {

        private void deliver(ValueObject event) {
            handler.accept(type.cast(event));
        }
    }

    private final List<Subscription<?>> subscriptions = new CopyOnWriteArrayList<>();

    <E extends ValueObject> void subscribe(Class<E> type, Consumer<? super E> handler) {
        observer.arguments("subscribe", i -> i
                .notNull(type, "type")
                .notNull(handler, "handler"))
                .throwWhenInvalid();
        subscriptions.add(new Subscription<>(type, handler));
    }

    /** Hands {@code event} to {@code matching}, in subscription order; a handler that throws never stops the next. */
    private static void deliver(ValueObject event, List<Subscription<?>> matching) {
        for (Subscription<?> subscription : matching) {
            try {
                subscription.deliver(event);
            } catch (RuntimeException e) {
                // tagged with the event's type, so the count says which subscriber broke
                observer.noticeError("deliver", "handlerInvoke", e, Handling.SWALLOWED, event.getClass());
            }
        }
    }

    /**
     * Hands {@code event} to every subscription whose type it is an instance of, grouped by subscribed type: each
     * group runs on the executor {@code lanes} gives that type, so one type's handlers never wait on another's.
     */
    void publish(ValueObject event, Function<Class<?>, Executor> lanes) {
        MethodObserver methodObserver = observer.forMethod("publish");
        methodObserver.arguments(i -> i
                .notNull(event, "event")
                .notNull(lanes, "lanes"))
                .throwWhenInvalid();
        Map<Class<?>, List<Subscription<?>>> byType = new LinkedHashMap<Class<?>, List<Subscription<?>>>();
        for (Subscription<?> subscription : subscriptions) {
            if (subscription.type().isInstance(event)) {
                byType.computeIfAbsent(subscription.type(), type -> new ArrayList<Subscription<?>>()).add(subscription);
            }
        }
        for (Map.Entry<Class<?>, List<Subscription<?>>> lane : byType.entrySet()) {
            List<Subscription<?>> matching = lane.getValue();
            try {
                lanes.apply(lane.getKey()).execute(() -> deliver(event, matching));
            } catch (RejectedExecutionException e) {
                // a publish after close() is dropped, never thrown into the publisher
                methodObserver.noticeError("executorSubmit", e, Handling.SWALLOWED);
            }
        }
    }
}
