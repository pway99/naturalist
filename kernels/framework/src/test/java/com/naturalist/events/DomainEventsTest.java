package com.naturalist.events;

import com.naturalist.ddd.ValueObject;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.observability.Constraints;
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

    record A(int number) implements ValueObject {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> {
            };
        }
    }

    record B(int number) implements ValueObject {
        @Override
        public Consumer<Constraints> invariants() {
            return c -> {
            };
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
            assertThat(threadName.get()).isEqualTo("domain-events").isNotEqualTo(Thread.currentThread().getName());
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
}
