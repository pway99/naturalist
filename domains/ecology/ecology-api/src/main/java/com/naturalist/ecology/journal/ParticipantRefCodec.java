package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import org.jspecify.annotations.Nullable;

/**
 * Composition-root seam for translating a participant's cross-domain {@link EntityRef} to and from its flat
 * stored form: the {@code *_domain} / {@code *_rank} / {@code *_name} columns of the journal's participant,
 * interaction and found rows.
 *
 * <p>An {@code EntityRef} pairs an open {@link com.naturalist.catalog.DomainId} with a <em>typed</em>
 * {@link com.naturalist.ddd.EntityName}. Reading the rank off that name, and rebuilding the typed name from its
 * slugs, needs the owning domain's factory, which {@code ecology-repository-rdbms} may not import (it depends on
 * its own api, persistence and the framework only). This port injects that knowledge from the one place allowed
 * to hold it: the composition root, which depends on every domain a participant may come from. It mirrors
 * {@code com.naturalist.library.EntityRefResolver}, which does the same for citation subjects. The domain slug
 * and the name slug are read straight off the {@link EntityRef} by the adapter; only the rank passes through
 * {@link #rankOf}.
 *
 * <p>The in-memory mock stack ships its own api-only implementation in {@code ecology-repository-test}.
 */
public interface ParticipantRefCodec {

    /**
     * Whether the reference belongs to a domain this codec can store a participant from. It never throws: a
     * null or invalid reference is counted and answers false. A caller offering choices
     * (the participant picker) uses it to leave the others out.
     */
    boolean supports(EntityRef ref);

    /**
     * The stored rank discriminator (for example {@code "SPECIES"}) of a participant's reference. This is the
     * write path: a reference no registered domain owns cannot be stored, so an implementation refuses it,
     * counted, by throwing.
     *
     * @throws com.naturalist.exception.InvariantViolationException if no registered domain owns the reference
     */
    String rankOf(EntityRef ref);

    /**
     * Rebuilds the typed reference from its stored slugs. This is the read path, and it never throws on what it
     * reads: when {@code domain} or {@code rank} names no registered domain or rank, or {@code name} is
     * malformed, an implementation counts it at {@code WARN} and answers null. The participant built around a
     * null reference fails its own invariants, and its consumer decides what to do.
     *
     * @return the typed reference, or null when the slugs name none
     */
    @Nullable
    EntityRef resolve(String domain, String rank, String name);
}
