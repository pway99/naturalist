package com.naturalist.ecology.journal;

import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

/**
 * The journal's real commands, each recorded as it is called: {@link #calls()} lists them as {@code <port>.<method>}, so
 * a test of a page in another domain can see that a refused form never reached the journal. What a command did is read
 * from the journal itself ({@link EcologyTestContext#journalQuery()}); only the photo rows it was handed are kept here
 * ({@link #identifyRows()}), because the journal keeps a row trimmed, its photo stripped and its area not at all. Only
 * the commands named when it is made are passed on; any other is recorded, counted and refused. Made by
 * {@link EcologyTestContext#recordingJournalCommand}.
 */
public final class EcologyRecordingJournalCommand implements JournalCommand {
    private static final Observer observer = Observer.forClass(EcologyRecordingJournalCommand.class);
    private final JournalCommand journal;
    private final Set<String> expected;
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final List<IdentifyRow> identifyRows = new CopyOnWriteArrayList<>();

    EcologyRecordingJournalCommand(JournalCommand journal, Set<String> expected) {
        observer.arguments("constructor", i -> i
                .notNull(journal, "journal")
                .notNull(expected, "expected"))
                .throwWhenInvalid();
        this.journal = journal;
        this.expected = Set.copyOf(expected);
    }

    /** Every command since the last {@link #forget()}, in order, a refused one included. */
    public List<String> calls() {
        return List.copyOf(calls);
    }

    /** The photo rows those commands were handed, in order, as the caller built them. */
    public List<IdentifyRow> identifyRows() {
        return List.copyOf(identifyRows);
    }

    /** Forgets the commands so far: call it before each test. */
    public void forget() {
        calls.clear();
        identifyRows.clear();
    }

    @Override
    public SightingCommand sightings() {
        return recording("sightings", SightingCommand.class, journal.sightings());
    }

    @Override
    public StakeoutCommand stakeouts() {
        return recording("stakeouts", StakeoutCommand.class, journal.stakeouts());
    }

    @Override
    public StoryCommand stories() {
        return recording("stories", StoryCommand.class, journal.stories());
    }

    @Override
    public PhotoCommand photos() {
        return recording("photos", PhotoCommand.class, journal.photos());
    }

    @Override
    public PendingIdentificationCommand identifications() {
        return recording("identifications", PendingIdentificationCommand.class, journal.identifications());
    }

    private <C> C recording(String name, Class<C> port, C real) {
        MethodObserver methodObserver = observer.forMethod("recording");
        return port.cast(Proxy.newProxyInstance(port.getClassLoader(), new Class<?>[]{port}, (proxy, method, args) -> {
            if (method.getDeclaringClass() != Object.class) {
                String call = name + "." + method.getName();
                calls.add(call);
                if (args != null) {
                    Stream.of(args).filter(IdentifyRow.class::isInstance).map(IdentifyRow.class::cast)
                            .forEach(identifyRows::add);
                }
                methodObserver.state(s -> s
                        .isTrue(expected.contains(call), "commandExpected"))
                        .throwWhenInvalid(() -> new UnsupportedOperationException("The test expects no journal command " + call));
            }
            try {
                return method.invoke(real, args);
            } catch (InvocationTargetException e) {
                methodObserver.noticeError("journalCommand", e.getCause(), Handling.RETHROWN);
                throw e.getCause();
            }
        }));
    }
}
