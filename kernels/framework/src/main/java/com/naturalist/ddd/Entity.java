package com.naturalist.ddd;

/**
 * A domain record identified by a surrogate {@link EntityId} (UUIDv7).
 *
 * <p>Use {@code Entity} for records whose identity is not a natural key —
 * events, observations, measurements, lab analyses. The identifier is a
 * time-ordered UUIDv7 generated at record construction, so the entire identity
 * lifecycle begins in Java and no round-trip to the database is required at
 * insert time.
 *
 * <p>An {@link EntityId} is a typed value in {@code domains/identifiers}, and any
 * domain may hold it, as it may hold an {@link EntityName} (ADR-022, amended
 * 2026-12-14; first case {@code ZoneId}). An {@code Entity} is never referenced
 * by a raw {@code UUID}.
 *
 * @param <ID> the concrete {@link EntityId} subtype for this entity
 */
public interface Entity<ID extends EntityId> extends Named<ID> {
    ID id();

    @Override
    default ID key() {
        return id();
    }
}
