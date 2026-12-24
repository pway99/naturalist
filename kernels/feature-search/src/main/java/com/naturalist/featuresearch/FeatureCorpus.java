package com.naturalist.featuresearch;

import com.naturalist.ddd.EntityId;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Supplies the current set of a domain's features to an in-memory search. The
 * domain implements this by streaming its features (batched — never a per-element
 * select). The production adapter has its own index and ignores this SPI.
 */
@FunctionalInterface
public interface FeatureCorpus<ID extends EntityId> {

    Stream<Indexed<ID>> load();

    record Indexed<ID extends EntityId>(ID id, String value) implements ReadModel {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityId(id, "id")
                    .notBlank(value, "value");
        }
    }
}
