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
    /**
     * The SQLState of the first {@link java.sql.SQLException} in a caught failure's cause chain
     * ({@code 23503}: a foreign key; {@code 23505}: a unique key), or {@link #NONSTANDARD} when it is
     * not five letters or digits; present only when the chain holds one.
     */
    public static final String SQL_STATE = "sqlstate";
    /** The {@link #SQL_STATE} of a driver's value that is not a standard five-character SQLState. */
    public static final String NONSTANDARD = "nonstandard";
    /** What a catch did next ({@link Handling}). */
    public static final String HANDLING = "handling";
    /** The event type a {@code DomainEvents} handler failed on; present only on that caught failure. */
    public static final String EVENT = "event";
    public static final String LEVEL = "level";
    /** {@link #HELD} or {@link #VIOLATED}. */
    public static final String OUTCOME = "outcome";

    public static final String HELD = "held";
    public static final String VIOLATED = "violated";

    /** Entries a named cache holds right now ({@code com.naturalist.cache}). */
    public static final String CACHE_ENTRIES = "naturalist.cache.entries";
    /** Seconds since a named cache last rebuilt successfully. */
    public static final String CACHE_AGE = "naturalist.cache.age";
    /** Cache builds, tagged {@link #OUTCOME} {@link #SUCCEEDED} or {@link #FAILED}. */
    public static final String CACHE_BUILDS = "naturalist.cache.builds";
    /** The cache's {@code CacheName}. */
    public static final String CACHE = "cache";
    /** {@link #SNAPSHOT} or {@link #KEYED}. */
    public static final String CACHE_TYPE = "type";
    public static final String SNAPSHOT = "snapshot";
    public static final String KEYED = "keyed";
    public static final String SUCCEEDED = "succeeded";
    public static final String FAILED = "failed";

    private MeterNames() {
    }
}
