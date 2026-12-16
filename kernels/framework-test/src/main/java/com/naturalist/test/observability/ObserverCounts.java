package com.naturalist.test.observability;

import com.naturalist.observability.MeterNames;
import com.naturalist.observability.Metric;
import com.naturalist.observability.Observer;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.Tag;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * The {@link Observer} counts one test made, and nothing another test made (PL-26). Asserting a count is
 * the exception: only where the observation is the behaviour under test (docs/observability-standards.md).
 *
 * <pre>{@code
 * @RegisterExtension
 * final ObserverCounts counts = ObserverCounts.create();
 * ...
 * assertThat(counts.violations("EcologySightingCommandImpl.correctIdentified.notYetIdentified")).hasSize(1);
 * }</pre>
 *
 * <p>Main code counts on {@link Metrics#globalRegistry} through {@link Metric}, and knows nothing of tests.
 * The first {@link #bind} attaches one routing registry to that global registry for the rest of the JVM;
 * each count it receives goes to the counts bound on the counting thread, or nowhere. Counts are kept
 * per thread, so tests running in parallel never see each other's. A count made on a thread the test did
 * not bind (a real server's request thread, an executor) reaches no one: bind the same counts there with
 * {@link #bind} as well.
 */
public final class ObserverCounts implements BeforeEachCallback, AfterEachCallback {

    private static final ThreadLocal<ObserverCounts> BOUND = new ThreadLocal<>();
    private static volatile boolean attached;

    private final List<ObserverCount> counts = new CopyOnWriteArrayList<>();
    private Binding testBinding;

    private ObserverCounts() {
    }

    /** Counts for a test class's {@code @RegisterExtension} field, or for a test's own {@link #bind}. */
    public static ObserverCounts create() {
        return new ObserverCounts();
    }

    @Override
    public void beforeEach(ExtensionContext context) {
        counts.clear();
        testBinding = bind();
    }

    @Override
    public void afterEach(ExtensionContext context) {
        if (testBinding != null) {
            testBinding.close();
            testBinding = null;
        }
    }

    /** Sends this thread's counts here until the binding closes, which restores the one before. */
    public Binding bind() {
        attach();
        Binding binding = new Binding(BOUND.get());
        BOUND.set(this);
        return binding;
    }

    /** Every {@link Observer} observation, held or violated, in the order it was made. */
    public List<ObserverCount> all() {
        return counted(MeterNames.CHECK);
    }

    /** Every {@link Observer} observation at one point, {@code Class.method.label}, held or violated. */
    public List<ObserverCount> checks(String name) {
        return all().stream().filter(r -> name.equals(r.name())).toList();
    }

    /**
     * The held {@link Observer} observations at one point: the baseline a check under
     * {@link Observer.MonitoringMode#ALWAYS} counts when it passes.
     */
    public List<ObserverCount> held(String name) {
        return checks(name).stream().filter(r -> MeterNames.HELD.equals(r.outcome())).toList();
    }

    /** Every violated {@link Observer} observation. */
    public List<ObserverCount> violations() {
        return all().stream().filter(ObserverCount::violated).toList();
    }

    /** The violated {@link Observer} observations at one point, {@code Class.method.label}. */
    public List<ObserverCount> violations(String name) {
        return checks(name).stream().filter(ObserverCount::violated).toList();
    }

    /**
     * The violated {@link Observer} observations at one point or below it: {@code name} itself, or any
     * {@code name.}-prefixed point, as a {@code MethodObserver} label nests under its method.
     */
    public List<ObserverCount> violationsUnder(String name) {
        return violations().stream().filter(r -> name.equals(r.name()) || (r.name() != null && r.name().startsWith(name + "."))).toList();
    }

    /** Every count this test made, on any meter. */
    public List<ObserverCount> counted() {
        return List.copyOf(counts);
    }

    /** Every count on {@code meter}, for a counter that is not the {@link Observer}'s. */
    public List<ObserverCount> counted(String meter) {
        return counts.stream().filter(r -> meter.equals(r.meter())).toList();
    }

    private static void attach() {
        if (attached) {
            return;
        }
        synchronized (ObserverCounts.class) {
            if (!attached) {
                Metrics.addRegistry(new RoutingRegistry());
                attached = true;
            }
        }
    }

    /** One thread's binding of a set of counts; closing it restores what that thread had before. */
    public static final class Binding implements AutoCloseable {

        private final ObserverCounts previous;

        private Binding(ObserverCounts previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (previous == null) {
                BOUND.remove();
            } else {
                BOUND.set(previous);
            }
        }
    }

    /** Holds no counts: hands each increment to the counts bound on the counting thread. */
    private static final class RoutingRegistry extends SimpleMeterRegistry {

        @Override
        protected Counter newCounter(Meter.Id id) {
            return new RoutedCounter(id);
        }
    }

    private static final class RoutedCounter implements Counter {

        private final Meter.Id id;
        private final Map<String, String> tags;

        private RoutedCounter(Meter.Id id) {
            this.id = id;
            Map<String, String> byKey = new LinkedHashMap<>();
            for (Tag tag : id.getTags()) {
                byKey.put(tag.getKey(), tag.getValue());
            }
            this.tags = byKey;
        }

        /** One count per increment: {@link Metric} only ever counts one. */
        @Override
        public void increment(double amount) {
            ObserverCounts bound = BOUND.get();
            if (bound != null) {
                bound.counts.add(new ObserverCount(id.getName(), tags));
            }
        }

        /** Counts live in the bound {@link ObserverCounts}, not here. */
        @Override
        public double count() {
            return 0;
        }

        @Override
        public Meter.Id getId() {
            return id;
        }
    }
}
