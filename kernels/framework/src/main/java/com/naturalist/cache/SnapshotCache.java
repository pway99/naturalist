package com.naturalist.cache;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import com.naturalist.ddd.DomainEvent;
import com.naturalist.events.DomainEvents;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MeterNames;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observable;
import com.naturalist.observability.Observer;

/**
 * A snapshot of one value, built at start and built again when any of the {@code refreshOn} events is published.
 * A build runs off to the side and is swapped in with one reference write, so a read never waits: {@link #get()}
 * answers the current snapshot. Events that arrive while a build runs are absorbed by it and cost one more build at
 * most. Where the bus delivers events one by one, sequential events each rebuild on the bus thread. A build that
 * fails is noticed and the snapshot before it keeps answering; a first build that fails (the database unreachable at
 * startup) leaves the {@code empty} value and schedules one retry {@link #RETRY_DELAY} later, which any successful
 * build before it makes unneeded.
 * <p>
 * Events published during the first build are not delivered: the cache subscribes after that build, and no publisher
 * runs during construction. It meters itself under its {@link CacheName}: builds by outcome, the entries the snapshot
 * holds, and the age of the last successful build.
 * <p>
 * The cache answers only valid values. It checks {@code empty} when it starts and every build's value before swapping
 * it in, and refuses one that breaks its own invariants as it refuses a failed build. A cached type must be immutable,
 * so the value stays as valid as it was when checked. A reader of {@link #get()} therefore does not observe the value
 * again (the P2 exception in docs/observability-standards.md, Pat's ruling of 2026-12-16): the check runs once per
 * build, not once per read on the hot paths a snapshot serves.
 */
public final class SnapshotCache<T extends Observable> {

    private static final Observer observer = Observer.forClass(SnapshotCache.class);

    /** How long after a failed first build its one retry runs. */
    public static final Duration RETRY_DELAY = Duration.ofMinutes(1);

    private final CacheName name;
    /** The class that owns the cache: a failed build is noticed in its scope ({@code Owner.rebuild.build}). */
    private final Class<?> owner;
    private final Supplier<T> build;
    private final ToIntFunction<T> entries;

    private final AtomicReference<T> snapshot;
    /** Set by every event; a build clears it before it reads, so an event during a build asks for one more. */
    private final AtomicBoolean dirty = new AtomicBoolean();
    /** Held by the one thread building; any other thread only marks the snapshot dirty. */
    private final AtomicBoolean building = new AtomicBoolean();
    /** Set by the first build that succeeds. */
    private final AtomicBoolean built = new AtomicBoolean();
    /** The one retry of a failed first build while it is pending; null once it ran, or a build succeeded. */
    private final AtomicReference<CompletableFuture<Void>> retry = new AtomicReference<>();
    /** {@link System#nanoTime()} of the last successful build; meaningful once {@link #built}. */
    private volatile long builtAtNanos;

    private SnapshotCache(CacheName name, Class<?> owner, T empty, Supplier<T> build, ToIntFunction<T> entries,
                          DomainEvents events, List<Class<? extends DomainEvent>> refreshOn, Duration retryDelay) {
        this.name = name;
        this.owner = owner;
        this.build = build;
        this.entries = entries;
        this.snapshot = new AtomicReference<>(empty);
        // refresh first: no publisher runs during construction, and subscribing first would let `this` escape to the
        // delivery thread mid-constructor
        refresh();
        for (Class<? extends DomainEvent> type : refreshOn) {
            events.subscribe(type, changed -> refresh());
        }
        if (!built.get()) {
            // once, not a loop: the retry schedules nothing, and a build that succeeds first cancels it
            retry.set(CompletableFuture.runAsync(this::retryFirstBuild,
                    CompletableFuture.delayedExecutor(retryDelay.toMillis(), TimeUnit.MILLISECONDS)));
            if (built.get()) {
                cancelRetry();
            }
        }
    }

    /**
     * Builds the snapshot now, subscribes to each of {@code refreshOn}, and registers the cache's meters.
     *
     * @param owner the class that owns the cache, for the meter-name clash check
     * @param empty what {@link #get()} answers until a build succeeds; it must pass its own invariants
     * @param entries how many entries a snapshot holds, for the {@code entries} gauge
     */
    public static <T extends Observable> SnapshotCache<T> start(CacheName name, Class<?> owner, T empty, Supplier<T> build,
                                                                ToIntFunction<T> entries, DomainEvents events,
                                                                List<Class<? extends DomainEvent>> refreshOn) {
        return start(name, owner, empty, build, entries, events, refreshOn, RETRY_DELAY);
    }

    static <T extends Observable> SnapshotCache<T> start(CacheName name, Class<?> owner, T empty, Supplier<T> build,
                                                         ToIntFunction<T> entries, DomainEvents events,
                                                         List<Class<? extends DomainEvent>> refreshOn, Duration retryDelay) {
        observer.arguments("start", i -> i
                .namedValue(name, "name")
                .notNull(owner, "owner")
                .observable(empty, "empty")
                .notNull(build, "build")
                .notNull(entries, "entries")
                .notNull(events, "events")
                .notNull(refreshOn, "refreshOn")
                .notNull(retryDelay, "retryDelay")).throwWhenInvalid();
        // before the first build, so a first build that fails is an increase over zero, not a new series
        CacheMeters.builds(name);
        SnapshotCache<T> cache = new SnapshotCache<>(name, owner, empty, build, entries, events, refreshOn,
                retryDelay);
        CacheMeters.gauge(MeterNames.CACHE_ENTRIES, name, MeterNames.SNAPSHOT, owner, cache,
                SnapshotCache::entriesCount);
        CacheMeters.gauge(MeterNames.CACHE_AGE, name, MeterNames.SNAPSHOT, owner, cache, SnapshotCache::ageSeconds);
        return cache;
    }

    /** The current snapshot, which passed its own invariants when it was built; never waits for a build. */
    public T get() {
        return snapshot.get();
    }

    /** The {@code entries} gauge's value, read at every scrape; a caller's {@code entries} that throws reads NaN. */
    private double entriesCount() {
        try {
            return entries.applyAsInt(get());
        } catch (RuntimeException e) {
            observer.noticeError("entriesCount", "entries", e, Handling.SWALLOWED);
            return Double.NaN;
        }
    }

    /** The {@code age} gauge's value, read at every scrape; NaN until a build succeeds, or if reading it throws. */
    private double ageSeconds() {
        try {
            return built.get() ? (System.nanoTime() - builtAtNanos) / 1_000_000_000.0 : Double.NaN;
        } catch (RuntimeException e) {
            observer.noticeError("ageSeconds", "clockRead", e, Handling.SWALLOWED);
            return Double.NaN;
        }
    }

    /**
     * The one retry of a failed first build: builds unless a build has succeeded since. It runs at most once, whether
     * the timer fires it or a test does; a later call finds nothing pending.
     */
    public void retryFirstBuild() {
        CompletableFuture<Void> pending = retry.getAndSet(null);
        if (pending == null) {
            return;
        }
        pending.cancel(false);
        if (!built.get()) {
            refresh();
        }
    }

    /** True while the retry of a failed first build waits to run. */
    public boolean retryPending() {
        return retry.get() != null;
    }

    private void cancelRetry() {
        CompletableFuture<Void> pending = retry.getAndSet(null);
        if (pending != null) {
            pending.cancel(false);
        }
    }

    /**
     * Marks the snapshot dirty and, unless another thread is building, builds until it is clean. The outer loop
     * catches an event that marked it dirty after the last build cleared the flag but before this thread let go.
     */
    private void refresh() {
        dirty.set(true);
        while (dirty.get() && building.compareAndSet(false, true)) {
            try {
                while (dirty.getAndSet(false)) {
                    rebuild();
                }
            } finally {
                building.set(false);
            }
        }
    }

    /**
     * Builds a new snapshot and swaps it in; a build that fails, answers null or answers a value that breaks its own
     * invariants is noticed in the owner's scope and the current snapshot stays.
     */
    private void rebuild() {
        MethodObserver methodObserver = Observer.forClass(owner).forMethod("rebuild");
        T next;
        try {
            next = build.get();
        } catch (RuntimeException e) {
            CacheMeters.build(name, false);
            methodObserver.noticeError("build", e, Handling.SWALLOWED);
            return;
        }
        // a build that answers null, or a value that breaks its own rules, is counted once, at WARN, and the current
        // snapshot stays: nothing invalid enters the cache, so its readers need not observe what get() answers
        if (methodObserver.state(s -> s.observable(next, "candidate")).observe(Level.WARN).isNotValid()) {
            CacheMeters.build(name, false);
            return;
        }
        snapshot.set(next);
        builtAtNanos = System.nanoTime();
        built.set(true);
        // counted after the swap, outside the try: a meter that fails cannot count a good build as failed
        CacheMeters.build(name, true);
        cancelRetry();
    }
}
