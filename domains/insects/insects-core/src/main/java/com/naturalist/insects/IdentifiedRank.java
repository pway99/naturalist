package com.naturalist.insects;

import com.naturalist.ddd.Aggregate;
import com.naturalist.observability.Constraints;

import java.util.function.Consumer;

/**
 * The rank that was identified from a photograph — a sealed sum type
 * carrying whichever Linnaean rank the vision service and authority validation
 * confirmed. The transaction uses pattern matching to dispatch to the
 * appropriate command for persistence.
 *
 * <p>It is not an entity itself: each permit is an aggregate that wraps its rank entity and exposes the polymorphic
 * {@link InsectRankName} for FK validation in the {@link CatalogIdentification}
 * aggregate's invariants.
 */
public sealed interface IdentifiedRank extends Aggregate {

    /** The polymorphic rank name for FK validation. */
    InsectRankName rankName();

    record Species(InsectSpeciesInfo species) implements IdentifiedRank {
        @Override
        public InsectRankName rankName() {
            return species == null ? null : species.name();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.namedEntity(species, "species");
        }
    }

    record Genus(InsectGenusInfo genus) implements IdentifiedRank {
        @Override
        public InsectRankName rankName() {
            return genus == null ? null : genus.name();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.namedEntity(genus, "genus");
        }
    }

    record Family(InsectFamilyInfo family) implements IdentifiedRank {
        @Override
        public InsectRankName rankName() {
            return family == null ? null : family.name();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.namedEntity(family, "family");
        }
    }

    record Order(InsectOrderInfo order) implements IdentifiedRank {
        @Override
        public InsectRankName rankName() {
            return order == null ? null : order.name();
        }

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i.namedEntity(order, "order");
        }
    }
}
