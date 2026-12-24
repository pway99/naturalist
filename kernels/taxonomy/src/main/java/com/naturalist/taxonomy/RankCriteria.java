package com.naturalist.taxonomy;

import com.naturalist.ddd.Criteria;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.function.Consumer;

/**
 * Finds the rows that belong to a taxonomic rank, such as its images or its life stages, by the two columns that store
 * a {@link RankName}. It is not the key of the rows it finds: one rank may have many.
 *
 * @param rank the {@link LinealRank} constant's name
 * @param name the rank's slug
 */
public record RankCriteria(String rank, String name) implements Criteria {

    private static final Observer observer = Observer.forClass(RankCriteria.class);

    public static RankCriteria of(RankName rankName) {
        observer.arguments("of", i -> i.identifier(rankName, "rankName")).throwWhenInvalid();
        return new RankCriteria(rankName.rank().name(), rankName.value());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(rank, "rank")
                .enumValue(rank, LinealRank.class, "rank")
                .kebabFormat(name, "name");
    }
}
