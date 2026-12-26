package com.naturalist.observability;

import com.naturalist.ddd.BehavioralCollection;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.sql.SQLException;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The single entry point into the observability framework. An {@code Observer} performs
 * four complementary roles over the same constraint-graph walk:
 *
 * <ol>
 *   <li><b>Argument validation.</b> {@link #arguments(String, Consumer)} builds an
 *       {@link InvariantObservation} over the constraints declared for a method's arguments —
 *       external input crossing the method boundary. Calling
 *       {@link InvariantObservation#throwWhenInvalid()} throws
 *       {@link com.naturalist.exception.InvariantViolationException} carrying every violation
 *       in a single pass.</li>
 *   <li><b>Method-body observation.</b> {@link MethodObserver#namedEntity} and
 *       {@link MethodObserver#observable}, reached through {@link #forMethod(String)}, produce an
 *       {@link InvariantObservation} for
 *       state the method has constructed or received — the method's own results, not
 *       external input. The terminal operation follows the producer/consumer rule
 *       (ADR-017): a producer observing its own output emits metrics via
 *       {@link InvariantObservation#observe(Level)} and returns the value so the consumer
 *       retains control over the data flow. Only a consumer observing a value it received
 *       may choose {@link InvariantObservation#throwWhenInvalid()}. Argument validation
 *       always throws — it is the producer's boundary contract.</li>
 *   <li><b>State validation.</b> {@link #state(String, Consumer)} builds the same kind of
 *       observation over values the method acquired during its own run — an aggregate fetched
 *       from another api, a count, a looked-up value. Arguments are what the caller handed in;
 *       state is what the method obtained. Emissions are tagged {@code kind=state} (arguments
 *       {@code kind=argument}; an observable's own invariants are state too) on the one
 *       {@code naturalist.invariant.check} meter. The terminal operation is the consumer's
 *       choice.</li>
 *   <li><b>Realtime monitoring.</b> Constructing an observer with
 *       {@link MonitoringMode#ALWAYS} causes every observation to emit a metric for every
 *       constraint inspected, valid or invalid. With {@link MonitoringMode#ON_FAILURE} (the
 *       default) a metric is emitted only per violation.</li>
 * </ol>
 *
 * <p>Metrics are emitted via Micrometer's global {@code Metrics.globalRegistry} —
 * a {@code CompositeMeterRegistry} resolved at emission time, not at Observer
 * construction time. When no backends are registered it is effectively a no-op.
 */
public class Observer {

    /**
     * Controls how {@link InvariantObservation} emits metrics.
     */
    public enum MonitoringMode {
        /**
         * Emit a metric only for each constraint that fails. The default — low cardinality,
         * used for resilience signalling.
         */
        ON_FAILURE,

        /**
         * Emit a metric for every constraint inspected, valid or invalid. Higher cardinality;
         * used for realtime monitoring of state flowing through the system.
         */
        ALWAYS
    }

    private final Class<?> referenceClass;
    private final MonitoringMode monitoringMode;

    private Observer(Class<?> referenceClass, MonitoringMode monitoringMode) {
        if (referenceClass == null) {
            throw new IllegalArgumentException("referenceClass must not be null");
        }
        // A synthetic class, one a tool generated (a test graph's traced subclass), is named for the class it extends,
        // so its metrics read as the production class's do.
        Class<?> named = referenceClass;
        while (named.isSynthetic() && named.getSuperclass() != null) {
            named = named.getSuperclass();
        }
        this.referenceClass = named;
        this.monitoringMode = monitoringMode == null ? MonitoringMode.ON_FAILURE : monitoringMode;
    }

    /**
     * Construct an observer in {@link MonitoringMode#ON_FAILURE} mode.
     */
    public static Observer forClass(Class<?> referenceClass) {
        return new Observer(referenceClass, MonitoringMode.ON_FAILURE);
    }

    /**
     * Construct an observer with an explicit monitoring mode.
     */
    public static Observer forClass(Class<?> referenceClass, MonitoringMode monitoringMode) {
        return new Observer(referenceClass, monitoringMode);
    }

    // ---------------------------------------------------------------------------------
    // Method-scoped observer
    // ---------------------------------------------------------------------------------

    /**
     * Return a {@link MethodObserver} scoped to the given method name. All observations
     * produced by the returned observer carry scope {@code ClassName.methodName.label}.
     */
    public MethodObserver forMethod(String methodName) {
        return new MethodObserver(referenceClass, methodName, monitoringMode);
    }

    // ---------------------------------------------------------------------------------
    // Argument validation — external input crossing the method boundary
    // ---------------------------------------------------------------------------------

    /**
     * Build an {@link InvariantObservation} over a method's argument constraints.
     * Arguments are external input — user-supplied values crossing the method boundary.
     * For values the method acquires during its own run, use {@link #state(String, Consumer)}.
     * The returned observation is terminal: the caller invokes
     * {@link InvariantObservation#throwWhenInvalid()} to validate, or inspects
     * {@link InvariantObservation#violations()} directly.
     *
     * <pre>{@code
     * observer.arguments("getByName", i -> i.entityName(name, "name"))
     *         .throwWhenInvalid();
     *
     * observer.arguments("doSomething", i -> i
     *         .notNull(entity, "entity")
     *         .notNull(vo, "vo")
     * ).throwWhenInvalid();
     * }</pre>
     */
    public InvariantObservation arguments(String methodName, Consumer<? extends Constraints> constraintConsumer) {
        return constraintBatch(methodName, constraintConsumer, ObservationKind.ARGUMENT);
    }

    // ---------------------------------------------------------------------------------
    // State validation — values the method acquired during its own run
    // ---------------------------------------------------------------------------------

    /**
     * Build an {@link InvariantObservation} over the state a method body depends on — values it
     * acquired or computed during its own run rather than received from its caller: an entity or
     * aggregate fetched from another api, a count, a looked-up mapping, a string read off a
     * result. The constraint declarations and scope ({@code ClassName.methodName.label}) are the
     * same as {@link #arguments(String, Consumer)}; only the meaning differs, and every emission
     * carries {@code kind=state} instead of {@code kind=argument} so a violation points at what
     * the method consumed, not at its caller.
     *
     * <p>Unlike arguments, the terminal operation is the call site's choice (ADR-017): a consumer
     * that cannot continue on invalid state calls {@link InvariantObservation#throwWhenInvalid()};
     * one that can degrade calls {@link InvariantObservation#observe(Level)}.
     *
     * <pre>{@code
     * Zone zone = zoneQuery.getByName(zoneName);
     * observer.state("assignPlot", s -> s
     *         .notNull(zone, "zone")
     *         .atLeast(zone.plotCount(), 1, "plotCount")
     *         .notBlank(zone.ownerHandle(), "ownerHandle"))
     *     .throwWhenInvalid();
     * }</pre>
     *
     * <p>To walk an acquired {@link Observable}'s own declared invariants rather than the facts
     * this method depends on, use {@link MethodObserver#observable} through {@link #forMethod(String)}.
     */
    public InvariantObservation state(String methodName, Consumer<? extends Constraints> constraintConsumer) {
        return constraintBatch(methodName, constraintConsumer, ObservationKind.STATE);
    }

    /**
     * Record a decision {@code methodName} has already made: it refuses, or carries on without, what
     * {@code name} names. The observation always fails; the call site picks the terminal operation, as with
     * {@link #state(String, Consumer)}, and it is the same {@code naturalist.invariant.check} series
     * ({@code kind=state}, {@code constraint=<name>}, {@code outcome=violated}) that
     * {@code state(m, s -> s.isTrue(false, name))} emitted, so alerts on the name keep firing (PL-21).
     *
     * <pre>{@code
     * observer.refused("domain", "singleDomain")
     *         .throwWhenInvalid(() -> new UnsupportedOperationException(...));
     * return null; // unreachable: refused always fails
     * }</pre>
     */
    public InvariantObservation refused(String methodName, String name) {
        return state(methodName, s -> s.isTrue(false, name));
    }

    /**
     * The observe-and-filter predicate of {@link MethodObserver#validState(Level, BiConsumer)}, for a method that
     * observes nothing else: each failing element is counted once under {@code ClassName.methodName.label}
     * ({@code kind=state}) at {@code level}, and left out.
     *
     * <pre>{@code
     * compounds.stream()
     *         .filter(observer.validState("compoundEntities", Level.WARN, (s, c) -> s.namedEntity(c, "compound")))
     * }</pre>
     */
    public <T> Predicate<T> validState(String methodName, Level level, BiConsumer<Constraints, T> check) {
        return forMethod(methodName).validState(level, check);
    }

    /**
     * {@link #validState(String, Level, BiConsumer)} for the elements of a parameter, counted with
     * {@code kind=argument}.
     */
    public <T> Predicate<T> validArguments(String methodName, Level level, BiConsumer<Constraints, T> check) {
        return forMethod(methodName).validArguments(level, check);
    }

    /** {@link MethodObserver#validState(Collection, String, Level, BiConsumer)}, for a method that observes nothing else. */
    public <T> Stream<T> validState(String methodName, @Nullable Collection<T> elements, String label,
                                    Level level, BiConsumer<Constraints, T> check) {
        return forMethod(methodName).validState(elements, label, level, check);
    }

    /** {@link MethodObserver#validState(BehavioralCollection, String, Level, BiConsumer)}, for a method that observes nothing else. */
    public <T extends Observable> Stream<T> validState(String methodName, @Nullable BehavioralCollection<T> elements, String label,
                                                       Level level, BiConsumer<Constraints, T> check) {
        return forMethod(methodName).validState(elements, label, level, check);
    }

    /** {@link MethodObserver#validArguments(Collection, String, Level, BiConsumer)}, for a method that observes nothing else. */
    public <T> Stream<T> validArguments(String methodName, @Nullable Collection<T> elements, String label,
                                        Level level, BiConsumer<Constraints, T> check) {
        return forMethod(methodName).validArguments(elements, label, level, check);
    }

    /** {@link MethodObserver#validArguments(BehavioralCollection, String, Level, BiConsumer)}, for a method that observes nothing else. */
    public <T extends Observable> Stream<T> validArguments(String methodName, @Nullable BehavioralCollection<T> elements, String label,
                                                           Level level, BiConsumer<Constraints, T> check) {
        return forMethod(methodName).validArguments(elements, label, level, check);
    }

    private InvariantObservation constraintBatch(String methodName, Consumer<? extends Constraints> constraintConsumer,
                                                 ObservationKind kind) {
        Constraints accumulator = new Constraints();
        @SuppressWarnings({"unchecked", "rawtypes"})
        Consumer<Constraints> consumer = (Consumer) constraintConsumer;
        consumer.accept(accumulator);

        String scope = referenceClass.getSimpleName() + "." + methodName;
        return new InvariantObservation(scope, flatten(accumulator, scope + "."), monitoringMode, kind);
    }

    /**
     * Walks the observable's constraint graph and returns a flattened set where each
     * constraint is renamed to its fully-qualified dotted path rooted at
     * {@code referenceClass.getSimpleName()}.
     * <p>
     * Does not throw or filter — callers inspect {@link Constraint#isValid()} on the
     * returned set for validation, metrics, or observation purposes.
     */
    public Set<Constraint<?>> flattenedConstraints(Observable observable) {
        if (observable == null) {
            return Set.of();
        }
        Constraints accumulator = new Constraints();
        @SuppressWarnings({"unchecked", "rawtypes"})
        Consumer<Constraints> consumer = (Consumer) observable.invariants();
        consumer.accept(accumulator);
        return flatten(accumulator, referenceClass.getSimpleName() + ".");
    }

    // ---------------------------------------------------------------------------------
    // Shared constraint-graph walker
    // ---------------------------------------------------------------------------------

    private Set<Constraint<?>> flatten(Constraints accumulator, String prefix) {
        Set<Constraint<?>> result = new LinkedHashSet<>();
        for (Constraint<?> constraint : accumulator.collected()) {
            result.add(constraint.withName(prefix + constraint.name()));
            if (constraint instanceof ConstraintCollection nested) {
                for (Constraint<?> child : nested.collectConstraints()) {
                    result.add(child.withName(prefix + child.name()));
                }
            }
        }
        return result;
    }

    /**
     * Notice an error {@code methodName} caught: one increment of {@code naturalist.invariant.check}
     * tagged {@code kind=caught}, {@code outcome=violated} and {@code level=error}, with the class,
     * the method, the name ({@code ClassName.methodName.name}), the exception's simple class name
     * as {@code exception}, and what the catch does next as {@code handling}. Use it in a
     * {@code catch} block, where the failure has already happened and there is nothing left to
     * check; the catch then rethrows ({@link Handling#RETHROWN}), wraps carrying {@code failure} as
     * the cause ({@link Handling#WRAPPED}) or carries on without it ({@link Handling#SWALLOWED}),
     * as before. Never throws.
     *
     * <pre>{@code
     * } catch (IOException e) {
     *     observer.noticeError("lookup", "fileRead", e, Handling.WRAPPED);
     *     throw new IllegalStateException("secret file could not be read: " + path, e);
     * }
     * }</pre>
     *
     * <p>Within a method that observes more than once, use
     * {@link MethodObserver#noticeError(String, Throwable, Handling)}.
     */
    public void noticeError(String methodName, String name, Throwable failure, Handling handling) {
        countError(referenceClass.getSimpleName(), methodName, name, failure, handling, null);
    }

    /**
     * {@link #noticeError(String, String, Throwable, Handling)} for a failure met while handling an event: the count
     * also carries the event's type as {@code event} (its simple class name), so it says which subscriber broke. Event
     * types are our own classes, so the tag's values stay few. Never throws.
     */
    public void noticeError(String methodName, String name, Throwable failure, Handling handling, Class<?> event) {
        countError(referenceClass.getSimpleName(), methodName, name, failure, handling, event);
    }

    /**
     * The one emission behind the {@code noticeError} methods. An anonymous exception or event class has no simple
     * name, so it is tagged with its binary name. {@code event} is tagged only when given, and {@code sqlstate} only
     * when the failure's cause chain holds an {@link SQLException} with one, so every other caught failure keeps its
     * tags as they were. Never throws.
     */
    static void countError(String className, String methodName, String name, Throwable failure, Handling handling,
                           @Nullable Class<?> event) {
        try {
            Class<?> failed = failure == null ? null : failure.getClass();
            Metric metric = Metric.counter(MeterNames.CHECK);
            if (event != null) {
                metric.tag(MeterNames.EVENT, StringUtils.defaultIfBlank(event.getSimpleName(), event.getName()));
            }
            String sqlState = sqlStateOf(failure);
            if (sqlState != null) {
                metric.tag(MeterNames.SQL_STATE, sqlState);
            }
            metric
                    .tag(MeterNames.CLASS, className)
                    .tag(MeterNames.METHOD, methodName)
                    .tag(MeterNames.NAME, className + "." + methodName + "." + name)
                    .tag(MeterNames.EXCEPTION, failed == null ? null : StringUtils.defaultIfBlank(failed.getSimpleName(), failed.getName()))
                    .tag(MeterNames.HANDLING, handling == null ? null : handling.tagValue())
                    .tag(MeterNames.OUTCOME, MeterNames.VIOLATED)
                    .tag(MeterNames.LEVEL, Level.ERROR.tagValue())
                    .tag(MeterNames.KIND, ObservationKind.CAUGHT.tagValue())
                    .incrementCounter();
        } catch (Exception ignored) {
            // The observability framework must never throw from metric emission.
        }
    }

    /** A standard SQLState: five letters or digits (SQL:2011, part 2, 24.1). */
    private static final Pattern SQL_STATE = Pattern.compile("[0-9A-Z]{5}");

    /**
     * The SQLState of the first {@link SQLException} in {@code failure}'s cause chain that carries one, so a failure a
     * persistence layer translated (Spring's {@code DataIntegrityViolationException} over the driver's exception)
     * still says which rule the database refused: {@code 23503}, a foreign key. A value that is not a standard
     * SQLState answers {@link MeterNames#NONSTANDARD}, so a driver cannot grow the tag's values. Null when the chain
     * holds none; a chain that loops back on itself is walked once.
     */
    static @Nullable String sqlStateOf(@Nullable Throwable failure) {
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof SQLException sql && sql.getSQLState() != null) {
                return SQL_STATE.matcher(sql.getSQLState()).matches() ? sql.getSQLState() : MeterNames.NONSTANDARD;
            }
        }
        return null;
    }
}
