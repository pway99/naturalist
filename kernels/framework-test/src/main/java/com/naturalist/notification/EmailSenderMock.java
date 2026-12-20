package com.naturalist.notification;

import com.naturalist.observability.Observer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The shared stand-in for outbound email, for every test: no test writes its own. It sends nothing, answers that each
 * message was delivered, and keeps every message for the test to read ({@link #messages}). As the port requires, an
 * invalid message is refused.
 *
 * <p>A test of a transport failure says which send fails ({@link #failNext}). A test whose Spring context, and so this
 * mock, outlives one test method starts each with {@link #reset}.
 *
 * <p>This module is on the running app's classpath, so the class carries no stereotype: it is a bean only where a test
 * declares it.
 */
public final class EmailSenderMock implements EmailSender {
    private static final Observer observer = Observer.forClass(EmailSenderMock.class);

    private final List<EmailMessage> messages = new CopyOnWriteArrayList<>();
    private final AtomicBoolean failNext = new AtomicBoolean();

    /** Fails the next send, as a swallowed transport failure does; the sends after it go out. */
    public EmailSenderMock failNext() {
        failNext.set(true);
        return this;
    }

    /** Every message handed over, oldest first, one that did not go out included. */
    public List<EmailMessage> messages() {
        return List.copyOf(messages);
    }

    /** Forgets the messages, and a failure still to come. */
    public void reset() {
        messages.clear();
        failNext.set(false);
    }

    @Override
    public boolean send(EmailMessage message) {
        observer.arguments("send", i -> i
                .valueObject(message, "message"))
                .throwWhenInvalid();
        messages.add(message);
        return !failNext.getAndSet(false);
    }
}
