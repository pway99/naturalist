package com.naturalist.featuresearch;

import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Finds existing features whose text is similar to a candidate value — a
 * per-domain, per-entity-id search seam. The in-memory {@link InMemoryFeatureSearch}
 * backs tests and the dev runtime; a production Solr/Postgres adapter implements the
 * same port later. Each domain wires its own instance over its own features; insect
 * and plant features never share a search.
 */
public interface FeatureSearch<ID extends EntityId> {

    /** Existing features similar to {@code value}, best first, at most {@code limit}. */
    List<FeatureMatch<ID>> findSimilar(String value, int limit);

    record FeatureMatch<ID extends EntityId>(ID id, String value, double score) implements ReadModel {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityId(id, "id")
                    .notBlank(value, "value")
                    .atLeast(score, 0.0, "score");
        }
    }

    /** {@link #findSimilar} for many values in one pass over the features, keyed by value in the given order. */
    Map<String, List<FeatureMatch<ID>>> findSimilarToEach(Collection<String> values, int limit);
}
