package com.naturalist.events;

import com.naturalist.ddd.DomainEvent;
import com.naturalist.ddd.Request;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/**
 * The handlers and the delivery rule both {@link DomainEvents} implementations share; each says only which
 * {@link #lane} a type is delivered on. A message is checked where it is sent, so a sender hears of one that breaks its
 * own rules.
 */
abstract class Subscriptions implements DomainEvents {

    private static final Observer observer = Observer.forClass(Subscriptions.class);

    private record Subscription<M extends Observable>(Class<M> type, Consumer<? super M> handler) {

        private void deliver(Observable message) {
            handler.accept(type.cast(message));
        }
    }

    private final List<Subscription<?>> subscriptions = new CopyOnWriteArrayList<>();

    /** What runs the handlers registered for {@code type}: one type's handlers never wait on another's. */
    abstract Executor lane(Class<?> type);

    @Override
    public <E extends DomainEvent> void subscribe(Class<E> type, Consumer<? super E> handler) {
        observer.arguments("subscribe", i -> i
                .notNull(type, "type")
                .notNull(handler, "handler"))
                .throwWhenInvalid();
        subscriptions.add(new Subscription<>(type, handler));
    }

    @Override
    public <R extends Request> void onRequest(Class<R> type, Consumer<? super R> handler) {
        observer.arguments("onRequest", i -> i
                .notNull(type, "type")
                .notNull(handler, "handler"))
                .throwWhenInvalid();
        subscriptions.add(new Subscription<>(type, handler));
    }

    /** Hands {@code message} to {@code matching}, in subscription order; a handler that throws never stops the next. */
    private static void deliver(Observable message, List<Subscription<?>> matching) {
        for (Subscription<?> subscription : matching) {
            try {
                subscription.deliver(message);
            } catch (RuntimeException e) {
                // tagged with the message's type, so the count says which subscriber broke
                observer.noticeError("deliver", "handlerInvoke", e, Handling.SWALLOWED, message.getClass());
            }
        }
    }

    @Override
    public <E extends DomainEvent> void publish(E event) {
        MethodObserver methodObserver = observer.forMethod("publish");
        methodObserver.arguments(i -> i.domainEvent(event, "event")).throwWhenInvalid();
        send(methodObserver, event);
    }

    @Override
    public <R extends Request> void request(R request) {
        MethodObserver methodObserver = observer.forMethod("request");
        methodObserver.arguments(i -> i.request(request, "request")).throwWhenInvalid();
        send(methodObserver, request);
    }

    /**
     * Hands {@code message} to every subscription whose type it is an instance of, grouped by subscribed type: each
     * group runs on its own {@link #lane}.
     */
    private void send(MethodObserver methodObserver, Observable message) {
        Map<Class<?>, List<Subscription<?>>> byType = new LinkedHashMap<Class<?>, List<Subscription<?>>>();
        for (Subscription<?> subscription : subscriptions) {
            if (subscription.type().isInstance(message)) {
                byType.computeIfAbsent(subscription.type(), type -> new ArrayList<Subscription<?>>()).add(subscription);
            }
        }
        for (Map.Entry<Class<?>, List<Subscription<?>>> lane : byType.entrySet()) {
            List<Subscription<?>> matching = lane.getValue();
            try {
                lane(lane.getKey()).execute(() -> deliver(message, matching));
            } catch (RejectedExecutionException e) {
                // sent after close(): dropped, never thrown into the sender
                methodObserver.noticeError("executorSubmit", e, Handling.SWALLOWED);
            }
        }
    }
}
