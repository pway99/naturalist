package com.naturalist.chemistry.product;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.UniqueValue;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A commercial product that contains one or more {@link com.naturalist.chemistry.compound.Compound}
 * formulations.
 * <p>
 * Products are catalog SKUs (e.g. {@code "Apiguard (Véto-pharma)"},
 * {@code "TPS Nutrients CalMag OAC"}). The product authoritatively defines its ingredient
 * list — the reverse lookup ("which products contain compound X?") is a query, not a
 * stored field on {@code Compound}.
 * <p>
 * Lives in its own subpackage so it can graduate to a standalone {@code product} domain
 * without disturbing chemistry consumers.
 */
public record Product(
        ProductName name,
        @UniqueValue String displayName,
        Set<CompoundName> compounds,
        Map<String, String> properties
) implements NamedEntity<ProductName> {

    /** The longest display name the store holds (the {@code product.display_name} column). */
    public static final Integer MAX_DISPLAY_NAME_LENGTH = 128;

    /** The longest property key the store holds (the {@code product_property.property_key} column). */
    public static final Integer MAX_PROPERTY_KEY_LENGTH = 64;

    private static final Observer observer = Observer.forClass(Product.class);

    public Optional<String> property(String key) {
        observer.arguments("property", i -> i
                .notBlank(key, "key"))
                .throwWhenInvalid();
        return Optional.ofNullable(properties.get(key));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .notBlank(displayName, "displayName")
                .maxLength(displayName, MAX_DISPLAY_NAME_LENGTH, "displayName")
                .notEmpty(compounds, "compounds")
                .entityNameCollection(compounds, "compounds")
                .notNull(properties, "properties")
                .isTrue(propertyKeysWithinMaxLength(), "propertyKeysWithinMaxLength");
    }

    /** Every property key fits {@link #MAX_PROPERTY_KEY_LENGTH}; a missing map fails in {@code notNull} instead. */
    private boolean propertyKeysWithinMaxLength() {
        return properties == null
                || properties.keySet().stream().allMatch(key -> key == null || key.length() <= MAX_PROPERTY_KEY_LENGTH);
    }
}
