package com.naturalist.chemistry.element;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.math.BigDecimal;
import java.util.function.Consumer;

/**
 * Flat persistence view of {@link Element} — a slug-identified {@code NamedEntity}
 * with no owned value objects, so it maps one-to-one onto a single {@code element} row
 * exactly as the naturalist DBOs do. The {@link AtomicWeight} numeric value-type is
 * unwrapped to a bare {@code BigDecimal} column. Fields are camelCase; MyBatis translates
 * the snake_case columns across on read ({@code atomic_weight} -> {@code atomicWeight}).
 */
@DboSchema(table = "element", primaryKey = "id", unique = {"name"}, entity = Element.class)
final class ElementDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String symbol;
    BigDecimal atomicWeight;
    String ionicForm;
    Integer ionicCharge;

    private static final Observer observer = Observer.forClass(ElementDbo.class);

    static ElementDbo from(Element e) {
        observer.arguments("from", i -> i
                .namedEntity(e, "e"))
                .throwWhenInvalid();
        ElementDbo d = new ElementDbo();
        d.name = NamedValues.value(e.name());
        d.symbol = e.symbol();
        d.atomicWeight = NamedValues.value(e.atomicWeight());
        d.ionicForm = e.ionicForm();
        d.ionicCharge = e.ionicCharge();
        return d;
    }

    Element toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new Element(
                ElementName.of(name),
                symbol,
                AtomicWeight.of(atomicWeight),
                ionicForm,
                ionicCharge);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, 64, "name")
                .notBlank(symbol, "symbol")
                .maxLength(symbol, Element.MAX_SYMBOL_LENGTH, "symbol")
                .notNull(atomicWeight, "atomicWeight")
                .maxLength(ionicForm, Element.MAX_IONIC_FORM_LENGTH, "ionicForm")   // nullable — not every element has an ionic form
                .notNull(ionicCharge, "ionicCharge");
    }
}
