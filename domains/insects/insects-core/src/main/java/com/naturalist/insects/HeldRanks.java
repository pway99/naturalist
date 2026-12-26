package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

import static com.naturalist.observability.Rules.only;

/**
 * The ranks of one identification the catalogue held when it was prepared, each null when it held none: the write
 * inserts those and leaves the others as they are, without reading them again.
 *
 * <p>Only the name of a held rank is judged: a stored rank that breaks another of its rules is still the parent. A
 * placement a new rank takes from it is judged with that new rank, before it is inserted.
 */
public record HeldRanks(
        @Nullable InsectOrderInfo order,
        @Nullable InsectFamilyInfo family,
        @Nullable InsectGenusInfo genus,
        @Nullable InsectSpeciesInfo species
) implements ValueObject {

    /** Every rank is new to the catalogue. */
    static final HeldRanks NONE = new HeldRanks(null, null, null, null);

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntityOrNull(order, "order", only(InsectOrderInfo::name))
                .namedEntityOrNull(family, "family", only(InsectFamilyInfo::name))
                .namedEntityOrNull(genus, "genus", only(InsectGenusInfo::name))
                .namedEntityOrNull(species, "species", only(InsectSpeciesInfo::name));
    }
}
