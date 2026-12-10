package com.naturalist.observability;

/**
 * The meter the {@link Observer} writes every observation to, and its tag names and fixed values.
 * The writers ({@link InvariantObservation}, {@link Observer}) and the reader
 * ({@code com.naturalist.observability.metrics}) both spell them from here, so a renamed tag
 * cannot quietly leave a reader asking for nothing.
 */
public final class MeterNames {

    /** Every argument, state and caught-failure observation (ADR-017). */
    public static final String CHECK = "naturalist.invariant.check";

    public static final String CLASS = "class";
    public static final String METHOD = "method";
    /** {@code Class.method.label}: the observation point. */
    public static final String NAME = "name";
    /** The constraint's class; absent on a caught failure. */
    public static final String CONSTRAINT = "constraint";
    /** {@code argument}, {@code state} or {@code caught} ({@link ObservationKind}). */
    public static final String KIND = "kind";
    /** A caught failure's exception class; absent on a constraint. */
    public static final String EXCEPTION = "exception";
    /** What a catch did next ({@link Handling}). */
    public static final String HANDLING = "handling";
    /** The event type a {@code DomainEvents} handler failed on; present only on that caught failure. */
    public static final String EVENT = "event";
    public static final String LEVEL = "level";
    /** {@link #HELD} or {@link #VIOLATED}. */
    public static final String OUTCOME = "outcome";

    public static final String HELD = "held";
    public static final String VIOLATED = "violated";

    private MeterNames() {
    }
}
