package com.naturalist.chemistry.product;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one entry of a product's {@code Map<String, String> properties} (SKU-scoped
 * attributes: concentration, application window, NPK ratio, …), one row per key. The stored
 * reference is the numeric {@code product_id} (FK-enforced); the DBO carries the product's
 * {@code name} for the mapper's JOIN projection (read) and nested-select (write).
 */
@DboSchema(table = "product_property", primaryKey = "product_id,property_key",
        foreignKeys = @Fk(columns = "product_id", references = "product(id)"),
        entity = Product.class)
final class ProductPropertyDbo implements Dbo {
    String productName;   // JOIN projection (read) / nested-select key (write); not a stored column
    String propertyKey;
    String propertyValue;

    private static final Observer observer = Observer.forClass(ProductPropertyDbo.class);

    static ProductPropertyDbo from(ProductName productName, String key, String value) {
        observer.arguments("from", i -> i
                .entityName(productName, "productName")
                .notBlank(key, "key")
                .notNull(value, "value"))
                .throwWhenInvalid();
        ProductPropertyDbo d = new ProductPropertyDbo();
        d.productName = NamedValues.value(productName);
        d.propertyKey = key;
        d.propertyValue = value;
        return d;
    }

    /**
     * This row's value, as stored; the adapter keys it by {@link #propertyKey} under its product. The
     * row is observed first, so a blank key or a missing value already stored is counted here (J4).
     */
    String toValue() {
        observer.state("toValue", s -> s.observable(this, "row")).observe(Level.WARN);
        return propertyValue;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .kebabFormat(productName, "productName")
                .notBlank(propertyKey, "propertyKey")
                .maxLength(propertyKey, Product.MAX_PROPERTY_KEY_LENGTH, "propertyKey")
                .notNull(propertyValue, "propertyValue");
    }
}
