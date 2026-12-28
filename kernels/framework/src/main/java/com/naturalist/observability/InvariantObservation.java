package com.naturalist.observability;

import com.naturalist.exception.InvariantViolationException;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * The result of a single observation pass over a constraint graph. Holds the flattened
 * set of constraints, each with a fully-qualified dotted-path name, and offers two
 * terminal operations:
 *
 * <ul>
 *   <li>{@link #throwWhenInvalid()} — emit metrics and throw
 *       {@link InvariantViolationException} if any constraint fails. Violated
 *       checks emitted from this path always carry {@code level=error} since
 *       an exception is about to be thrown.</li>
 *   <li>{@link #observe(Level)} — emit metrics only; no throw regardless of validity.
 *       The call site supplies the {@link Level} — only the call site knows
 *       whether the observation is informational ({@link Level#INFO}) or a
 *       warning ({@link Level#WARN}). Returns {@code this} so callers can inspect
 *       {@link #violations()} after.</li>
 * </ul>
 *
 * <p>Every emission is one increment of a single meter, {@code naturalist.invariant.check},
 * per inspected constraint, tagged {@code outcome=held} or {@code outcome=violated}. The
 * {@link Observer.MonitoringMode} supplied at construction decides which outcomes are
 * emitted: {@link Observer.MonitoringMode#ON_FAILURE} emits the violated checks only;
 * {@link Observer.MonitoringMode#ALWAYS} emits the held checks too — suitable for realtime
 * traffic dashboards. A violation is never counted twice, and an alert on
 * {@code outcome=violated} reads the same in either mode.
 *
 * <p>Every emitted metric also carries a {@code kind} tag — {@code argument}, {@code state} or
 * {@code observable} ({@link ObservationKind}) — naming what was observed: values the caller
 * passed, values the method acquired during its own run, or an observable's declared
 * invariants. Split on {@code kind} to tell a bad caller from a bad dependency.
 *
 * <p>Every emitted metric also carries a {@code level} tag. A violated check takes
 * {@code error} when an exception is being thrown, otherwise the call-site value passed to
 * {@link #observe(Level)}; a held check is always {@code info}. Split on {@code outcome},
 * not {@code level}, to separate held from violated — under {@code observe(Level.INFO)}
 * both carry {@code info}.
 *
 * <p>Metrics are emitted via Micrometer's global {@code Metrics.globalRegistry} —
 * a {@code CompositeMeterRegistry} that delegates to all registered backends.
 * When no backends are configured it is effectively a no-op.
 */
public class InvariantObservation {

    private final String scope;
    private final Set<Constraint<?>> constraints;
    private final Observer.MonitoringMode monitoringMode;
    private final ObservationKind kind;

    InvariantObservation(String scope, Set<Constraint<?>> constraints, Observer.MonitoringMode monitoringMode,
                         ObservationKind kind) {
        this.scope = scope;
        this.constraints = constraints == null ? Set.of() : Collections.unmodifiableSet(constraints);
        this.monitoringMode = monitoringMode == null ? Observer.MonitoringMode.ON_FAILURE : monitoringMode;
        this.kind = kind == null ? ObservationKind.STATE : kind;
    }

    /**
     * All constraints in this observation, valid and invalid.
     */
    public Set<Constraint<?>> constraints() {
        return constraints;
    }

    /**
     * Only the constraints that failed validation — invariant violations.
     */
    public Set<Constraint<?>> violations() {
        return constraints.stream()
                .filter(c -> !c.isValid())
                .collect(Collectors.toCollection(ConstraintSet::new));
    }

    public Set<String> violationNames() {
        return violations().stream()
                .map(Constraint::name)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public Set<String> violationNamesRemovingPrefix(String prefix) {
        return violations().stream()
                .map(Constraint::name)
                .map(n -> n.substring(prefix.length()))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /**
     * Emit metrics and throw {@link InvariantViolationException} if any invariant is violated.
     * Violated checks carry {@code level=error} — the throw is the trigger, the level is fixed.
     * With {@link Observer.MonitoringMode#ALWAYS}, the held checks are emitted too, tagged
     * {@code outcome=held} and {@code level=info}.
     */
    public void throwWhenInvalid() {
        Set<Constraint<?>> violated = violations();
        // Violations emit at ERROR — the throw is in flight. A held check is not the cause of
        // any pending throw, so ALWAYS mode tags it INFO.
        emitMetrics(Level.ERROR, Level.INFO);
        if (!violated.isEmpty()) {
            throw new InvariantViolationException(scope, violated);
        }
    }

    /**
     * Emit metrics as {@link #throwWhenInvalid()} does, violations at {@link Level#ERROR}, and throw
     * {@code refusal}'s exception instead of {@link InvariantViolationException} if any invariant is violated: for a
     * refusal that keeps its own exception type, such as a wiring defect (the application was assembled without the
     * adapter or strategy a call needs). The supplier runs only on a violation; a null supplier, or one that supplies
     * null, throws {@link InvariantViolationException} instead, so a refusal is never lost:
     *
     * <pre>{@code
     * observer.refused("identify", "visionConfigured")
     *         .throwWhenInvalid(() -> new UnsupportedOperationException("VisionService is not configured"));
     * }</pre>
     */
    public void throwWhenInvalid(Supplier<? extends RuntimeException> refusal) {
        emitMetrics(Level.ERROR, Level.INFO);
        if (isNotValid()) {
            RuntimeException thrown = refusal == null ? null : refusal.get();
            throw thrown != null ? thrown : new InvariantViolationException(scope, violations());
        }
    }

    /**
     * Emit metrics as {@link #throwWhenInvalid()} does, violations at {@link Level#ERROR}, and throw the exception
     * {@code refusal} builds from this observation's scope and violations instead of {@link InvariantViolationException}
     * if any invariant is violated: for a refusal whose exception is a subtype of {@link InvariantViolationException},
     * so the caller can tell the refusal apart and still read every rule it broke (J2). The function runs only on a
     * violation; a null function, or one that answers null, throws {@link InvariantViolationException} instead, so a
     * refusal is never lost:
     *
     * <pre>{@code
     * methodObserver.state(s -> s.isTrue(stored.identification() == null, "notYetIdentified"))
     *         .throwWhenInvalid(AlreadyIdentifiedException::new);
     * }</pre>
     */
    public void throwWhenInvalid(BiFunction<String, Set<Constraint<?>>, ? extends RuntimeException> refusal) {
        emitMetrics(Level.ERROR, Level.INFO);
        Set<Constraint<?>> violated = violations();
        if (!violated.isEmpty()) {
            RuntimeException thrown = refusal == null ? null : refusal.apply(scope, violated);
            throw thrown != null ? thrown : new InvariantViolationException(scope, violated);
        }
    }

    /**
     * Emit metrics at the call site's {@code level} and throw {@code refusal}'s exception if any invariant is
     * violated: for an edge whose framework takes its answer as an exception (Spring Security's
     * {@code UsernameNotFoundException} from a {@code UserDetailsService}). The exception is the framework's
     * control flow, not a failure, so its violations are counted as {@link #observe(Level)} counts them, at
     * {@code level}, once; held checks under {@link Observer.MonitoringMode#ALWAYS} are tagged {@link Level#INFO}.
     * A null {@code level} is {@link Level#INFO}, as in {@link #observe(Level)}. The supplier runs only on a
     * violation; a null supplier, or one that supplies null, throws {@link InvariantViolationException} instead,
     * so a refusal is never lost:
     *
     * <pre>{@code
     * methodObserver.state(i -> i.emailAddress(email, "username"))
     *         .throwWhenInvalid(Level.WARN, () -> new UsernameNotFoundException(username));
     * }</pre>
     */
    public void throwWhenInvalid(Level level, Supplier<? extends RuntimeException> refusal) {
        observe(level);
        if (isNotValid()) {
            RuntimeException thrown = refusal == null ? null : refusal.get();
            throw thrown != null ? thrown : new InvariantViolationException(scope, violations());
        }
    }

    /**
     * Emit metrics without throwing. Every violated check carries {@code level} as its
     * {@code level} tag — only the call site knows whether this observation is informational or a
     * warning, so the call site supplies it. Under {@link Observer.MonitoringMode#ALWAYS} the
     * checks that held are emitted too, tagged {@code outcome=held} and {@link Level#INFO}: a held
     * check is baseline signal, never a warning, whatever level the call site chose for the
     * violations — the same split {@link #throwWhenInvalid()} makes between {@code ERROR} and
     * {@code INFO}. Returns {@code this} so callers can inspect the observation after metric
     * emission:
     *
     * <pre>{@code
     * InvariantObservation obs = observer.entity(e, "created").observe(Level.INFO);
     * if (!obs.violations().isEmpty()) { ... }
     * }</pre>
     */
    public InvariantObservation observe(Level level) {
        Level resolved = level == null ? Level.INFO : level;
        emitMetrics(resolved, Level.INFO);
        return this;
    }

    /**
     * True when any constraint was violated: the guard form of {@link #whenValid}, for an endpoint that refuses
     * early and goes on otherwise:
     *
     * <pre>{@code
     * if (methodObserver.arguments(c -> c.entityName(plantName, "plantName"))
     *         .observe(Level.WARN)
     *         .isNotValid()) {
     *     return notInCatalog(response, model, plantName, "/plants/species");
     * }
     * }</pre>
     *
     * <p>Emits nothing itself: call it after {@link #observe(Level)}, which counts the violations.
     */
    public boolean isNotValid() {
        return constraints.stream().anyMatch(c -> !c.isValid());
    }

    /**
     * The valid half of an answer, read first: the chain returns {@code onValid}'s answer when no constraint was
     * violated, otherwise the answer {@link Answer#otherwise} is given. For a method that answers a value:
     *
     * <pre>{@code
     * return observer.arguments("keyOf", i -> i.namedEntity(entity, "entity"))
     *         .observe(Level.WARN)
     *         .whenValid(() -> String.valueOf(entity.key()))
     *         .otherwise(() -> "no valid entity given");
     * }</pre>
     *
     * <p>Nothing runs until {@code otherwise} is called, so a chain left without it does not compile where an
     * answer is returned. Emits nothing itself: call it after {@link #observe(Level)}, which counts the violations.
     */
    public <T> Answer<T> whenValid(Supplier<? extends T> onValid) {
        return new Answer<>(!isNotValid(), onValid);
    }

    /**
     * The refusal half of an answer, read in guard order: the chain returns {@code onNotValid}'s answer when a
     * constraint was violated, otherwise the answer {@link Answer#otherwise} is given. For an endpoint that refuses:
     *
     * <pre>{@code
     * return methodObserver.state(c -> c.isPresent(plant, "plant"))
     *         .observe(Level.INFO)
     *         .whenNotValid(() -> notInCatalog(response, model, plantName, "/plants/species"))
     *         .otherwise(() -> speciesPage(plantName, plant.get(), response, model));
     * }</pre>
     *
     * <p>Nothing runs until {@code otherwise} is called, as with {@link #whenValid}. Emits nothing itself: call it
     * after {@link #observe(Level)}, which counts the violations.
     */
    public <T> Answer<T> whenNotValid(Supplier<? extends T> onNotValid) {
        return new Answer<>(isNotValid(), onNotValid);
    }

    /** Half an answer, waiting for the other half; see {@link #whenValid} and {@link #whenNotValid}. */
    public static final class Answer<T> {

        private final boolean applies;
        private final Supplier<? extends T> first;

        private Answer(boolean applies, Supplier<? extends T> first) {
            this.applies = applies;
            this.first = first;
        }

        /** Answers the first half when its case applies, otherwise {@code other}'s answer. */
        public T otherwise(Supplier<? extends T> other) {
            return applies ? first.get() : other.get();
        }
    }

    public String scope() {
        return scope;
    }

    /**
     * What this observation looked at — the caller's arguments, the method's acquired state, or
     * an observable's own invariants. Emitted as the {@code kind} tag.
     */
    public ObservationKind kind() {
        return kind;
    }

    private void emitMetrics(Level violationLevel, Level heldLevel) {
        // One increment per inspected constraint, on one meter: ON_FAILURE emits the violated
        // checks only, ALWAYS emits the held checks too. A violation is never counted twice.
        try {
            for (Constraint<?> c : constraints) {
                boolean held = c.isValid();
                if (held && monitoringMode != Observer.MonitoringMode.ALWAYS) {
                    continue;
                }
                Metric.counter(MeterNames.CHECK)
                        .tag(MeterNames.CONSTRAINT, c.getClass().getSimpleName())
                        .tag(MeterNames.CLASS, c.source())
                        .tag(MeterNames.METHOD, c.methodName())
                        .tag(MeterNames.NAME, c.name())
                        .tag(MeterNames.OUTCOME, held ? MeterNames.HELD : MeterNames.VIOLATED)
                        .tag(MeterNames.LEVEL, (held ? heldLevel : violationLevel).tagValue())
                        .tag(MeterNames.KIND, kind.tagValue())
                        .incrementCounter();
            }
        } catch (Exception ignored) {
            // The observability framework must never throw from metric emission.
        }
    }
}
