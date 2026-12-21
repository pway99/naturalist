package com.naturalist.insects;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * How many broods a year the species raises.
 *
 * @param pattern the voltinism pattern in words: "Univoltine", "Indeterminate"
 */
public record InsectCardBroods(String pattern, @Nullable String notes) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i.notBlank(pattern, "pattern");
    }
}
