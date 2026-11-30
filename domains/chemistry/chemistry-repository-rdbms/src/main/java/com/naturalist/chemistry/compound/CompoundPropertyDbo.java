package com.naturalist.chemistry.compound;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one entry of a compound's {@code Map<String, String> properties} — the normalized
 * form of the free-form key/value bag (one row per key). The stored reference is the numeric
 * {@code compound_id} (FK-enforced); the DBO carries the compound's {@code name} for the mapper's
 * JOIN projection (read) and nested-select (write).
 */
@DboSchema(table = "compound_property", primaryKey = "compound_id,property_key",
        foreignKeys = @Fk(columns = "compound_id", references = "compound(id)"),
        entity = Compound.class)
final class CompoundPropertyDbo implements Dbo {
    String compoundName;  // JOIN projection (read) / nested-select key (write); not a stored column
    String propertyKey;
    String propertyValue;

    private static final Observer observer = Observer.forClass(CompoundPropertyDbo.class);

    static CompoundPropertyDbo from(CompoundName compoundName, String key, String value) {
        observer.arguments("from", i -> i
                .entityName(compoundName, "compoundName")
                .notBlank(key, "key")
                .notNull(value, "value"))
                .throwWhenInvalid();
        CompoundPropertyDbo d = new CompoundPropertyDbo();
        d.compoundName = NamedValues.value(compoundName);
        d.propertyKey = key;
        d.propertyValue = value;
        return d;
    }

    /**
     * This row's value, as stored; the adapter keys it by {@link #propertyKey} under its compound. The
     * row is observed first, so a blank key or a missing value already stored is counted here (J4).
     */
    String toValue() {
        observer.state("toValue", s -> s.observable(this, "row")).observe(Level.WARN);
        return propertyValue;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(compoundName, "compoundName")
                .notBlank(propertyKey, "propertyKey")
                .maxLength(propertyKey, Compound.MAX_PROPERTY_KEY_LENGTH, "propertyKey")
                .notNull(propertyValue, "propertyValue");
    }
}
