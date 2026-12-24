package com.naturalist.catalog;

import com.naturalist.ddd.Criteria;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.function.Consumer;

/**
 * Finds the rows that point at an organism, such as its citations or its sightings, by the three columns that store its
 * {@link EntityRef}. Only an organism has a rank, so a reference to anything else, such as a compound, cannot be looked
 * up this way. It is not the key of the rows it finds: one organism may have many.
 *
 * @param domain the slug of the organism's {@link DomainId}
 * @param rank   the organism's rank, which only its own domain can read off the reference's name
 * @param name   the organism's slug
 */
public record OrganismRefCriteria(String domain, String rank, String name) implements Criteria {

    private static final Observer observer = Observer.forClass(OrganismRefCriteria.class);

    public static OrganismRefCriteria of(EntityRef ref, String rank) {
        observer.arguments("of", i -> i
                .valueObject(ref, "ref")
                .notBlank(rank, "rank"))
                .throwWhenInvalid();
        return new OrganismRefCriteria(ref.domain().value(), rank, NamedValues.value(ref.name()));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .kebabFormat(domain, "domain")
                .notBlank(rank, "rank")
                .kebabFormat(name, "name");
    }
}
