package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The species' chemical defence as a whole, in the catalogue's words.
 *
 * @param sourceCompounds where the defence comes from ("aristolochic acids I and II, from Aristolochia californica")
 * @param warningSignal   how the species shows it to a predator
 */
public record InsectCardDefence(String mechanism, @Nullable String sourceCompounds, @Nullable String warningSignal)
        implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i.notBlank(mechanism, "mechanism");
    }
}
