package com.naturalist.chemistry.element;

import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * An atomic element with its physical and chemical properties.
 * <p>
 * Element instances are loaded from elements.json at startup.
 * This class defines the schema — the JSON defines the data.
 * <p>
 * No specific elements (Ca, Mg, K etc) are hardcoded here.
 */
public record Element(
        ElementName name,
        String symbol,
        AtomicWeight atomicWeight,
        String ionicForm,
        Integer ionicCharge
) implements NamedEntity<ElementName> {

    /** The longest symbol the store holds (the {@code element.symbol} column). */
    public static final Integer MAX_SYMBOL_LENGTH = 8;

    /** The longest ionic form the store holds (the {@code element.ionic_form} column). */
    public static final Integer MAX_IONIC_FORM_LENGTH = 64;

    private static final Observer observer = Observer.forClass(Element.class);

    public boolean isCation() {
        observer.state("isCation", s -> s
                .notNull(ionicCharge, "ionicCharge"))
                .throwWhenInvalid();
        return ionicCharge > 0;
    }

    public boolean isAnion() {
        observer.state("isAnion", s -> s
                .notNull(ionicCharge, "ionicCharge"))
                .throwWhenInvalid();
        return ionicCharge < 0;
    }

    public boolean isDivalent() {
        observer.state("isDivalent", s -> s
                .notNull(ionicCharge, "ionicCharge"))
                .throwWhenInvalid();
        return Math.abs(ionicCharge) == 2;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Element e)) return false;
        return name.equals(e.name);
    }

    @Override
    public int hashCode() {
        return Objects.hash(name);
    }

    @Override
    public String toString() {
        return symbol;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .notBlank(symbol, "symbol")
                .maxLength(symbol, MAX_SYMBOL_LENGTH, "symbol")
                .maxLength(ionicForm, MAX_IONIC_FORM_LENGTH, "ionicForm")
                .namedValue(atomicWeight, "atomicWeight")
                .notNull(ionicCharge, "ionicCharge");
    }
}
