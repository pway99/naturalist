package com.naturalist.insects;

import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * One insect rank's background description, written as a unit by {@link InsectRankDescriptionTransaction}: the rank
 * (exactly one of an order, a family, a genus or a species) with its new description, and the features that description gave it,
 * in the writer's order.
 */
record DescribedInsectRank(@Nullable InsectOrderInfo order, @Nullable InsectFamilyInfo family,
                           @Nullable InsectGenusInfo genus, @Nullable InsectSpeciesInfo species,
                           List<String> features) implements Aggregate {

    static DescribedInsectRank of(InsectOrderInfo order, List<String> features) {
        return new DescribedInsectRank(order, null, null, null, features);
    }

    static DescribedInsectRank of(InsectFamilyInfo family, List<String> features) {
        return new DescribedInsectRank(null, family, null, null, features);
    }

    static DescribedInsectRank of(InsectGenusInfo genus, List<String> features) {
        return new DescribedInsectRank(null, null, genus, null, features);
    }

    static DescribedInsectRank of(InsectSpeciesInfo species, List<String> features) {
        return new DescribedInsectRank(null, null, null, species, features);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntityOrNull(order, "order")
                .namedEntityOrNull(family, "family")
                .namedEntityOrNull(genus, "genus")
                .namedEntityOrNull(species, "species")
                .isTrue(exactlyOneRank(), "exactlyOneRank")
                .notNull(features, "features")
                .noNullElements(features, "features");
    }

    private boolean exactlyOneRank() {
        return (order != null ? 1 : 0) + (family != null ? 1 : 0) + (genus != null ? 1 : 0)
                + (species != null ? 1 : 0) == 1;
    }
}
