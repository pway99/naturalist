package com.naturalist.ddd;

import com.naturalist.observability.Observable;

/**
 * What a lookup looks for: the key, filter, position or page a query, a repository or a mapper is asked with. It may
 * hold a primary key.
 * <p>
 * A {@code Criteria} is an immutable record, equal by value. It says what to find and nothing about what is found: a
 * match, or none, is the answer's to tell. It is never stored, and never asks for a change.
 * <p>
 * Its {@link #invariants()} say whether the question can be asked. The lookup checks them before it reads.
 * <p>
 * Contrast with {@link ValueObject}, which describes something in the domain and must not identify an entity
 * (ADR-013), and with {@link ReadModel}, which is what a lookup answers.
 *
 * @see ValueObject
 * @see ReadModel
 */
public interface Criteria extends Observable {
}
