package com.naturalist.chemistry.compound;

import com.naturalist.chemistry.element.PeriodicElement;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one member of a compound's {@code Set<PeriodicElement>}. The stored reference is
 * the numeric {@code compound_id} (FK-enforced); the DBO carries the compound's {@code name} for
 * the mapper's JOIN projection (read) and nested-select (write). The constituent elements are the
 * {@link PeriodicElement} enum (IUPAC symbols) — not the {@code Element} entity — so the symbol
 * column has NO foreign key to the {@code element} table.
 */
@DboSchema(table = "compound_constituent_element", primaryKey = "compound_id,element_symbol",
        foreignKeys = @Fk(columns = "compound_id", references = "compound(id)"),
        entity = Compound.class)
final class CompoundConstituentElementDbo implements Dbo {
    String compoundName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String elementSymbol;

    private static final Observer observer = Observer.forClass(CompoundConstituentElementDbo.class);

    static CompoundConstituentElementDbo from(CompoundName compoundName, PeriodicElement element) {
        observer.arguments("from", i -> i
                .entityName(compoundName, "compoundName")
                .notNull(element, "element"))
                .throwWhenInvalid();
        CompoundConstituentElementDbo d = new CompoundConstituentElementDbo();
        d.compoundName = NamedValues.value(compoundName);
        d.elementSymbol = element.name();
        return d;
    }

    PeriodicElement toElement() {
        observer.state("toElement", s -> s.observable(this, "row")).observe(Level.WARN);
        return Enums.named(PeriodicElement.class, elementSymbol);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(compoundName, "compoundName")
                .notBlank(elementSymbol, "elementSymbol")
                .maxLength(elementSymbol, 3, "elementSymbol")
                .enumValue(elementSymbol, PeriodicElement.class, "elementSymbol");
    }
}
