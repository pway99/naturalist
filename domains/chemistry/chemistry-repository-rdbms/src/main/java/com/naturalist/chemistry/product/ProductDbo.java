package com.naturalist.chemistry.product;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Parent row of the {@link Product} SKU, anchored on a numeric {@code id} (PK) with
 * {@code name} and {@code display_name} unique — the same numeric-id rule as compound and
 * element. Its two multi-valued members — the {@code Set<CompoundName>} formulation and the
 * {@code Map<String, String> properties} — normalize into {@link ProductCompoundDbo} and
 * {@link ProductPropertyDbo}, both keyed on this row's {@code id}; the adapter reassembles
 * them via {@link #toEntity(Set, Map)}.
 */
@DboSchema(table = "product", primaryKey = "id", unique = {"name", "display_name"}, entity = Product.class)
final class ProductDbo implements Dbo {
    Long id;              // numeric identity anchor (BIGINT IDENTITY); null before insert.
    String name;
    String displayName;

    private static final Observer observer = Observer.forClass(ProductDbo.class);

    static ProductDbo from(Product p) {
        observer.arguments("from", i -> i
                .namedEntity(p, "p"))
                .throwWhenInvalid();
        ProductDbo d = new ProductDbo();
        d.name = NamedValues.value(p.name());
        d.displayName = p.displayName();
        return d;
    }

    Product toEntity(Set<CompoundName> compounds, Map<String, String> properties) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        Set<CompoundName> compoundsOrNone = methodObserver.arguments(i -> i
                .notNull(compounds, "compounds"))
                .observe(Level.WARN)
                .whenValid(() -> compounds)
                .otherwise(Set::of);
        Map<String, String> propertiesOrNone = methodObserver.arguments(i -> i
                .notNull(properties, "properties"))
                .observe(Level.WARN)
                .whenValid(() -> properties)
                .otherwise(Map::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new Product(ProductName.of(name), displayName, compoundsOrNone, propertiesOrNone);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(name, "name")
                .maxLength(name, ProductName.MAX_LENGTH, "name")
                .notBlank(displayName, "displayName")
                .maxLength(displayName, Product.MAX_DISPLAY_NAME_LENGTH, "displayName");
    }
}
