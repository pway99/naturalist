package com.naturalist.ecology.journal;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The journal's real reads, each recorded as it is called: {@link #reads()} lists them as {@code <port>.<method>}, so a
 * test of a page in another domain can see that a signed-out page read nothing, or how often a signed-in one read. Only
 * the reads named when it is made are passed on; any other is recorded, counted and refused, so a page that starts to
 * read more of the journal fails its test. Made by {@link EcologyTestContext}.
 */
public final class EcologyRecordingJournalQuery implements JournalQuery {
    private static final Observer observer = Observer.forClass(EcologyRecordingJournalQuery.class);
    private final JournalQuery journal;
    private final Set<String> expected;
    private final List<String> reads = new CopyOnWriteArrayList<>();

    EcologyRecordingJournalQuery(JournalQuery journal, Set<String> expected) {
        observer.arguments("constructor", i -> i
                .notNull(journal, "journal")
                .notNull(expected, "expected"))
                .throwWhenInvalid();
        this.journal = journal;
        this.expected = Set.copyOf(expected);
    }

    /** Every read since the last {@link #forget()}, in order, a refused one included. */
    public List<String> reads() {
        return List.copyOf(reads);
    }

    /** Forgets the reads so far: call it before each test. */
    public void forget() {
        reads.clear();
    }

    @Override
    public SightingQuery sightings() {
        return recording("sightings", SightingQuery.class, journal.sightings());
    }

    @Override
    public StakeoutQuery stakeouts() {
        return recording("stakeouts", StakeoutQuery.class, journal.stakeouts());
    }

    @Override
    public StoryQuery stories() {
        return recording("stories", StoryQuery.class, journal.stories());
    }

    @Override
    public SightingPhotoQuery photos() {
        return recording("photos", SightingPhotoQuery.class, journal.photos());
    }

    @Override
    public TimelineQuery timeline() {
        return recording("timeline", TimelineQuery.class, journal.timeline());
    }

    @Override
    public PendingIdentificationQuery identifications() {
        return recording("identifications", PendingIdentificationQuery.class, journal.identifications());
    }

    private <Q> Q recording(String name, Class<Q> port, Q real) {
        MethodObserver methodObserver = observer.forMethod("recording");
        return port.cast(Proxy.newProxyInstance(port.getClassLoader(), new Class<?>[]{port}, (proxy, method, args) -> {
            if (method.getDeclaringClass() != Object.class) {
                String read = name + "." + method.getName();
                reads.add(read);
                methodObserver.state(s -> s
                        .isTrue(expected.contains(read), "readExpected"))
                        .throwWhenInvalid(() -> new UnsupportedOperationException("The test expects no journal read " + read));
            }
            try {
                return method.invoke(real, args);
            } catch (InvocationTargetException e) {
                methodObserver.noticeError("journalRead", e.getCause(), Handling.RETHROWN);
                throw e.getCause();
            }
        }));
    }
}
