package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.util.function.Consumer;

/**
 * Persistence view of {@link InsectFeature} — a surrogate-UUID {@code Entity} keyed by
 * {@link InsectFeatureId}, whose UUIDv7 identity stores as the native {@code uuid} PK. MyBatis has
 * no UUID type handler and the ACL forbids adding one, so the id travels as text and the mapper
 * casts it in SQL ({@code ::uuid}).
 *
 * <p>{@code value} is the normalised field mark. {@link InsectFeature}'s compact constructor has
 * already trimmed and case-folded it, so it is stored verbatim — the DBO must not re-normalise or
 * a round-trip could diverge from what the uniqueness constraint indexed.
 */
@DboSchema(table = "insect_feature", primaryKey = "id", unique = {"value"}, entity = InsectFeature.class)
final class InsectFeatureDbo implements Dbo {
    String id;     // the InsectFeatureId's UUID as text; the mapper casts it to uuid (::uuid)
    String value;  // normalised diagnostic text — already trimmed+lowercased by InsectFeature's ctor

    private static final Observer observer = Observer.forClass(InsectFeatureDbo.class);

    static InsectFeatureDbo from(InsectFeature feature) {
        observer.arguments("from", i -> i
                .namedEntity(feature, "feature"))
                .throwWhenInvalid();
        InsectFeatureDbo d = new InsectFeatureDbo();
        d.id = NamedValues.value(feature.id()).toString();
        d.value = feature.value();   // store as-is; the record already normalised it
        return d;
    }

    InsectFeature toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new InsectFeature(NamedValues.read(InsectFeatureId.class, id), value);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .notBlank(value, "value")
                .maxLength(value, InsectFeature.MAX_VALUE_LENGTH, "value")
                .isTrue(NamedValues.read(InsectFeatureId.class, id) != null, "idIsUuid");
    }
}
