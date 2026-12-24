package com.naturalist.catalog;

import com.naturalist.ddd.Criteria;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.function.Consumer;

/**
 * Finds the rows that point at an entity of any domain, such as its citations or its sightings, by the three columns
 * that store an {@link EntityRef}. It is not the key of the rows it finds: one entity may have many.
 *
 * @param domain the {@link DomainId}'s slug
 * @param rank   the stored rank, which only the owning domain can read off the reference's name
 * @param name   the entity's slug
 */
public record EntityRefCriteria(String domain, String rank, String name) implements Criteria {

    private static final Observer observer = Observer.forClass(EntityRefCriteria.class);

    public static EntityRefCriteria of(EntityRef ref, String rank) {
        observer.arguments("of", i -> i
                .valueObject(ref, "ref")
                .notBlank(rank, "rank"))
                .throwWhenInvalid();
        return new EntityRefCriteria(ref.domain().value(), rank, NamedValues.value(ref.name()));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .kebabFormat(domain, "domain")
                .notBlank(rank, "rank")
                .kebabFormat(name, "name");
    }
}
