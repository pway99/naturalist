package com.naturalist.observability;

import com.naturalist.ddd.BehavioralCollection;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Named;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * A method-scoped observer that qualifies every observation with the owning
 * class and method name. Produced by {@link Observer#forMethod(String)}.
 *
 * <p>Scope format: {@code ClassName.methodName.label} — three segments that locate
 * the observation in class, method, and variable. This is the recommended entry point
 * for unit tests, where the method name disambiguates observations within the same
 * test class:
 *
 * <pre>{@code
 * private static final Observer observer = Observer.forClass(CompoundTest.class);
 *
 * @Test void compoundIsValid() {
 *     MethodObserver methodObserver = observer.forMethod("compoundIsValid");
 *     Compound c = ...;
 *     InvariantObservation result = methodObserver.observable(c, "c");
 *     assertThat(result.violations()).isEmpty();
 * }
 * }</pre>
 */
public class MethodObserver {

    private final Class<?> referenceClass;
    private final String methodName;
    private final Observer.MonitoringMode monitoringMode;

    MethodObserver(Class<?> referenceClass, String methodName, Observer.MonitoringMode monitoringMode) {
        if (StringUtils.isBlank(methodName)) {
            throw new IllegalArgumentException("methodName must not be null or blank");
        }
        this.referenceClass = referenceClass;
        this.methodName = methodName;
        this.monitoringMode = monitoringMode;
    }

    public String observationPoint() {
        return referenceClass.getSimpleName() + "." + methodName;
    }

    /**
     * Observe an {@link EntityName} within this method scope. Validates the name's
     * kebab-case format and length constraints. Returns an {@link InvariantObservation}
     * the caller can inspect or observe.
     */
    public <E extends EntityName> InvariantObservation entityName(E name, String label) {
        String scope = referenceClass.getSimpleName() + "." + methodName + "." + label;
        Constraints accumulator = new Constraints();
        accumulator.entityName(name, label);
        return new InvariantObservation(scope, flatten(accumulator, scope + "."), monitoringMode, ObservationKind.STATE);
    }

    /**
     * Observe a named entity within this method scope.
     */
    public InvariantObservation namedEntity(Named<?> entity, String label) {
        return observable(entity, label);
    }

    /**
     * Observe any named {@link Observable} within this method scope. A {@code null}
     * observable produces a single failing {@code notNull} constraint.
     */
    public InvariantObservation observable(Observable observable, String label) {
        String scope = referenceClass.getSimpleName() + "." + methodName + "." + label;
        if (observable == null) {
            Constraints accumulator = new Constraints();
            accumulator.notNull(this, ignored -> null, label);
            return new InvariantObservation(scope, flatten(accumulator, scope + "."), monitoringMode, ObservationKind.STATE);
        }
        Constraints accumulator = new Constraints();
        @SuppressWarnings({"unchecked", "rawtypes"})
        Consumer<Constraints> consumer = (Consumer) observable.invariants();
        consumer.accept(accumulator);
        return new InvariantObservation(scope, flatten(accumulator, scope + "."), monitoringMode, ObservationKind.STATE);
    }

    /**
     * Build an {@link InvariantObservation} over argument constraints within this method
     * scope. The method name is already captured — supply only the constraint declarations.
     * For values the method acquires during its own run, use {@link #state(Consumer)}.
     */
    public InvariantObservation arguments(Consumer<? extends Constraints> constraintConsumer) {
        return constraintBatch(constraintConsumer, ObservationKind.ARGUMENT);
    }

    /**
     * Build an {@link InvariantObservation} over state this method acquired during its own run
     * — see {@link Observer#state(String, Consumer)}. Emissions carry {@code kind=state}; the
     * terminal operation is the call site's choice.
     */
    public InvariantObservation state(Consumer<? extends Constraints> constraintConsumer) {
        return constraintBatch(constraintConsumer, ObservationKind.STATE);
    }

    /**
     * A predicate that observes {@code check} on each element as state this method acquired, at {@code level},
     * and answers whether it held: the observe-and-filter form for a consumer that leaves out the invalid
     * elements and carries on with the rest (M14, B1). Each failing element is counted once under this method's
     * scope ({@code Class.method.label}, {@code kind=state}), the same series a hand-written
     * {@code filter(x -> !state(...).observe(level).isNotValid())} emits. A null element fails through the kind
     * constraint itself. The null collection is the caller's own check before the stream (M3).
     *
     * <pre>{@code
     * depicted.stream()
     *         .filter(methodObserver.validState(Level.WARN, (s, n) -> s.entityName(n, "depictedCompound")))
     * }</pre>
     */
    public <T> Predicate<T> validState(Level level, BiConsumer<Constraints, T> check) {
        return element -> !state(s -> check.accept(s, element)).observe(level).isNotValid();
    }

    /**
     * {@link #validState(Level, BiConsumer)} for the elements of a parameter: each failing element is counted
     * with {@code kind=argument} (M2), at {@code level} ({@code INFO} for a caller-sent list, B1).
     */
    public <T> Predicate<T> validArguments(Level level, BiConsumer<Constraints, T> check) {
        return element -> !arguments(s -> check.accept(s, element)).observe(level).isNotValid();
    }

    /**
     * The valid elements of a collection this method acquired, for a consumer that carries on with what is there. Two
     * failures, counted apart at {@code level} with {@code kind=state}: a null collection, once under {@code label},
     * which answers an empty stream; and each element that fails {@code check}, under the label {@code check} gives it,
     * which is left out as {@link #validState(Level, BiConsumer)} does. The elements are checked as the stream is read.
     *
     * <p>A method that cannot go on without the collection checks it itself with {@code throwWhenInvalid()}.
     *
     * <pre>{@code
     * methodObserver.validState(alerts, "alerts", Level.WARN, (s, alert) -> s.namedEntity(alert, "alert"))
     *         .map(...)
     * }</pre>
     */
    public <T> Stream<T> validState(@Nullable Collection<T> elements, String label, Level level,
                                    BiConsumer<Constraints, T> check) {
        return state(s -> s.notNull(elements, label))
                .observe(level)
                .whenValid(() -> elements.stream().filter(validState(level, check)))
                .otherwise(Stream::empty);
    }

    /** {@link #validState(Collection, String, Level, BiConsumer)} for a behavioral collection. */
    public <T extends Observable> Stream<T> validState(@Nullable BehavioralCollection<T> elements, String label,
                                                       Level level, BiConsumer<Constraints, T> check) {
        return state(s -> s.notNull(elements, label))
                .observe(level)
                .whenValid(() -> elements.stream().filter(validState(level, check)))
                .otherwise(Stream::empty);
    }

    /**
     * {@link #validState(Collection, String, Level, BiConsumer)} for a collection that is a parameter: both failures
     * are counted with {@code kind=argument}.
     */
    public <T> Stream<T> validArguments(@Nullable Collection<T> elements, String label, Level level,
                                        BiConsumer<Constraints, T> check) {
        return arguments(i -> i.notNull(elements, label))
                .observe(level)
                .whenValid(() -> elements.stream().filter(validArguments(level, check)))
                .otherwise(Stream::empty);
    }

    /** {@link #validArguments(Collection, String, Level, BiConsumer)} for a behavioral collection. */
    public <T extends Observable> Stream<T> validArguments(@Nullable BehavioralCollection<T> elements, String label,
                                                           Level level, BiConsumer<Constraints, T> check) {
        return arguments(i -> i.notNull(elements, label))
                .observe(level)
                .whenValid(() -> elements.stream().filter(validArguments(level, check)))
                .otherwise(Stream::empty);
    }

    /**
     * Record a decision this method has already made — see {@link Observer#refused(String, String)}. The
     * observation always fails; the call site picks the terminal operation.
     *
     * <pre>{@code
     * methodObserver.refused("notBusy").observe(Level.WARN);
     * return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)...
     * }</pre>
     */
    public InvariantObservation refused(String name) {
        return state(s -> s.isTrue(false, name));
    }

    private InvariantObservation constraintBatch(Consumer<? extends Constraints> constraintConsumer,
                                                 ObservationKind kind) {
        Constraints accumulator = new Constraints();
        @SuppressWarnings({"unchecked", "rawtypes"})
        Consumer<Constraints> consumer = (Consumer) constraintConsumer;
        consumer.accept(accumulator);

        String scope = referenceClass.getSimpleName() + "." + methodName;
        return new InvariantObservation(scope, flatten(accumulator, scope + "."), monitoringMode, kind);
    }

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
     * Notice an error this method caught — see
     * {@link Observer#noticeError(String, String, Throwable, Handling)}. One increment of
     * {@code naturalist.invariant.check} tagged {@code kind=caught}, {@code outcome=violated},
     * {@code level=error}, the exception's simple class name and the catch's {@code handling}. Never
     * throws; the catch keeps its own rethrow, wrap or fallback.
     *
     * <pre>{@code
     * } catch (RuntimeException e) {
     *     methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
     *     throw e;
     * }
     * }</pre>
     */
    public void noticeError(String name, Throwable failure, Handling handling) {
        Observer.countError(referenceClass.getSimpleName(), methodName, name, failure, handling, null);
    }
}
