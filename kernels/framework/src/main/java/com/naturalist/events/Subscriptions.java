package com.naturalist.events;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/** The subscriber list and the delivery rule both {@link DomainEvents} implementations share. */
final class Subscriptions {

    private static final Observer observer = Observer.forClass(Subscriptions.class);

    private record Subscription<E extends ValueObject>(Class<E> type, Consumer<? super E> handler) {

        private void deliver(ValueObject event) {
            if (type.isInstance(event)) {
                handler.accept(type.cast(event));
            }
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

    private void deliver(ValueObject event) {
        for (Subscription<?> subscription : subscriptions) {
            try {
                subscription.deliver(event);
            } catch (RuntimeException e) {
                // tagged with the event's type, so the count says which subscriber broke
                observer.noticeError("deliver", "handlerInvoke", e, Handling.SWALLOWED, event.getClass());
            }
        }
    }

    void publish(ValueObject event, Executor executor) {
        MethodObserver methodObserver = observer.forMethod("publish");
        methodObserver.arguments(i -> i
                .notNull(event, "event")
                .notNull(executor, "executor"))
                .throwWhenInvalid();
        try {
            executor.execute(() -> deliver(event));
        } catch (RejectedExecutionException e) {
            // a publish after close() is dropped, never thrown into the publisher
            methodObserver.noticeError("executorSubmit", e, Handling.SWALLOWED);
        }
    }
}
