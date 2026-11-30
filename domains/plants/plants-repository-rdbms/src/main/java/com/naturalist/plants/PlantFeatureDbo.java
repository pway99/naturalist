package com.naturalist.plants;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

/**
 * Persistence view of {@link PlantFeature} — a surrogate-UUID {@code Entity} keyed by
 * {@link PlantFeatureId}, whose UUIDv7 identity stores as the native {@code uuid} PK. MyBatis has
 * no UUID type handler and the ACL forbids adding one, so the id travels as text and the mapper
 * casts it in SQL ({@code ::uuid}).
 *
 * <p>{@code value} is the normalised field mark. {@link PlantFeature}'s compact constructor has
 * already trimmed and case-folded it, so it is stored verbatim — the DBO must not re-normalise or
 * a round-trip could diverge from what the uniqueness constraint indexed.
 */
@DboSchema(table = "plant_feature", primaryKey = "id", unique = {"value"}, entity = PlantFeature.class)
final class PlantFeatureDbo implements Dbo {
    String id;     // the PlantFeatureId's UUID as text; the mapper casts it to uuid (::uuid)
    String value;  // normalised diagnostic text — already trimmed+lowercased by PlantFeature's ctor

    private static final Observer observer = Observer.forClass(PlantFeatureDbo.class);

    static PlantFeatureDbo from(PlantFeature feature) {
        observer.arguments("from", i -> i
                .namedEntity(feature, "feature"))
                .throwWhenInvalid();
        PlantFeatureDbo d = new PlantFeatureDbo();
        d.id = NamedValues.value(feature.id()).toString();
        d.value = feature.value();   // store as-is; the record already normalised it
        return d;
    }

    PlantFeature toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new PlantFeature(NamedValues.read(PlantFeatureId.class, id), value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(PlantFeatureId.class, id) != null, "id")
                .notBlank(value, "value")
                .maxLength(value, PlantFeature.MAX_VALUE_LENGTH, "value");
    }
}
