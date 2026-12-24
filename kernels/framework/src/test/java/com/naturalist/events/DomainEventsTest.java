package com.naturalist.events;

import com.naturalist.ddd.DomainEvent;
import com.naturalist.ddd.Request;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraints;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainEventsTest {

    record A(int number) implements DomainEvent {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> {
            };
        }
    }

    record B(int number) implements DomainEvent {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> {
            };
        }
    }

    record Ask(int number) implements Request {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> {
            };
        }
    }

    @Test
    void immediate_request_reachesTheHandlerOfItsTypeOnly() {
        DomainEvents events = DomainEvents.immediate();
        List<Ask> asked = new ArrayList<>();
        List<A> heard = new ArrayList<>();
        events.onRequest(Ask.class, asked::add);
        events.subscribe(A.class, heard::add);

        Ask request = new Ask(1);
        events.request(request);

        assertThat(asked).containsExactly(request);
        assertThat(heard).isEmpty();
    }

    @Test
    void immediate_request_rejectsNull() {
        DomainEvents events = DomainEvents.immediate();
        assertThatThrownBy(() -> events.request(null)).isInstanceOf(InvariantViolationException.class);
    }

    record Unasked(String what) implements Request {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> c.notBlank(what, "what");
        }
    }

    @Test
    void immediate_request_thatBreaksItsOwnRules_isRefusedAndNotDelivered() {
        DomainEvents events = DomainEvents.immediate();
        List<Unasked> asked = new ArrayList<>();
        events.onRequest(Unasked.class, asked::add);

        assertThatThrownBy(() -> events.request(new Unasked(" "))).isInstanceOf(InvariantViolationException.class);
        assertThat(asked).isEmpty();
    }

    @Test
    void inMemory_request_isDoneOffTheAskingThread() throws InterruptedException {
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<String> threadName = new AtomicReference<>();
        try (InMemoryDomainEvents events = new InMemoryDomainEvents()) {
            events.onRequest(Ask.class, ask -> {
                threadName.set(Thread.currentThread().getName());
                received.countDown();
            });

            events.request(new Ask(1));

            assertThat(received.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(threadName.get()).isEqualTo("domain-events-Ask");
        }
    }

    @Test
    void immediate_deliversToMatchingSubscribersOnly() {
        DomainEvents events = DomainEvents.immediate();
        List<A> receivedA = new ArrayList<>();
        List<B> receivedB = new ArrayList<>();
        events.subscribe(A.class, receivedA::add);
        events.subscribe(B.class, receivedB::add);

        A event = new A(1);
        events.publish(event);

        assertThat(receivedA).containsExactly(event);
        assertThat(receivedB).isEmpty();
    }

    @Test
    void immediate_publish_rejectsNull() {
        DomainEvents events = DomainEvents.immediate();
        assertThatThrownBy(() -> events.publish(null)).isInstanceOf(InvariantViolationException.class);
    }

    @Test
    void publish_handlerThrows_laterHandlersStillRun_immediate() {
        List<A> received = new ArrayList<>();
        DomainEvents events = DomainEvents.immediate();
        events.subscribe(A.class, a -> {
            throw new IllegalStateException("boom");
        });
        events.subscribe(A.class, received::add);

        A event = new A(1);
        events.publish(event);

        assertThat(received).containsExactly(event);
    }

    @Test
    void publish_handlerThrows_isCountedWithTheEventsType() {
        // framework's own tests cannot reach framework-test's ObserverCounts, so this one binds a registry itself
        SimpleMeterRegistry meters = new SimpleMeterRegistry();
        Metrics.addRegistry(meters);
        try {
            DomainEvents events = DomainEvents.immediate();
            events.subscribe(B.class, b -> {
                throw new IllegalStateException("boom");
            });

            events.publish(new B(1));

            Counter counted = meters.find("naturalist.invariant.check")
                    .tag("name", "Subscriptions.deliver.handlerInvoke")
                    .tag("event", "B")
                    .tag("handling", "swallowed")
                    .counter();
            assertThat(counted).isNotNull();
            assertThat(counted.count()).isEqualTo(1.0);
        } finally {
            Metrics.removeRegistry(meters);
        }
    }

    @Test
    void publish_handlerThrows_laterHandlersStillRun_inMemory() throws InterruptedException {
        CountDownLatch received = new CountDownLatch(1);
        try (InMemoryDomainEvents events = new InMemoryDomainEvents()) {
            events.subscribe(A.class, a -> {
                throw new IllegalStateException("boom");
            });
            events.subscribe(A.class, a -> received.countDown());

            events.publish(new A(1));

            assertThat(received.await(1, TimeUnit.SECONDS)).isTrue();
        }
    }

    @Test
    void inMemory_publishAfterClose_returnsNormally() {
        InMemoryDomainEvents events = new InMemoryDomainEvents();
        events.close();

        events.publish(new A(1));
    }

    @Test
    void inMemory_deliversOffThePublishingThread() throws InterruptedException {
        CountDownLatch received = new CountDownLatch(1);
        AtomicReference<String> threadName = new AtomicReference<>();
        try (InMemoryDomainEvents events = new InMemoryDomainEvents()) {
            events.subscribe(A.class, a -> {
                threadName.set(Thread.currentThread().getName());
                received.countDown();
            });

            events.publish(new A(1));

            assertThat(received.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(threadName.get()).isEqualTo("domain-events-A").isNotEqualTo(Thread.currentThread().getName());
        }
    }

    @Test
    void inMemory_deliversInPublishOrder() throws InterruptedException {
        CountDownLatch received = new CountDownLatch(100);
        List<Integer> numbers = Collections.synchronizedList(new ArrayList<>());
        try (InMemoryDomainEvents events = new InMemoryDomainEvents()) {
            events.subscribe(A.class, a -> {
                numbers.add(a.number());
                received.countDown();
            });

            for (int i = 0; i < 100; i++) {
                events.publish(new A(i));
            }

            assertThat(received.await(1, TimeUnit.SECONDS)).isTrue();
            assertThat(numbers).containsExactlyElementsOf(IntStream.range(0, 100).boxed().toList());
        }
    }

    @Test
    void inMemory_blockedHandlerOfOneType_doesNotDelayAnotherType() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch blocking = new CountDownLatch(1);
        CountDownLatch receivedB = new CountDownLatch(1);
        try (InMemoryDomainEvents events = new InMemoryDomainEvents()) {
            events.subscribe(A.class, a -> {
                blocking.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            events.subscribe(B.class, b -> receivedB.countDown());

            events.publish(new A(1));
            assertThat(blocking.await(1, TimeUnit.SECONDS)).isTrue();
            events.publish(new B(1));

            assertThat(receivedB.await(1, TimeUnit.SECONDS)).isTrue();
            release.countDown();
        }
    }
}
