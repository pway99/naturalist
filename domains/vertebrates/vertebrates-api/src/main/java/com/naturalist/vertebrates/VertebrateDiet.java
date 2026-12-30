package com.naturalist.vertebrates;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonSubTypes.Type;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;
import com.naturalist.observability.Constraints;

import java.util.Set;
import java.util.function.Consumer;

/**
 * What a rank of vertebrates eats, at least one {@link VertebrateFood}. A diet nobody has recorded is a missing record, never an
 * empty set.
 */
public record VertebrateDiet(
        VertebrateDietId id,
        @JsonTypeInfo(use = Id.NAME, property = "subjectRank", include = As.EXTERNAL_PROPERTY)
        @JsonSubTypes({
                @Type(value = VertebrateOrderName.class, name = "ORDER"),
                @Type(value = VertebrateFamilyName.class, name = "FAMILY"),
                @Type(value = VertebrateGenusName.class, name = "GENUS"),
                @Type(value = VertebrateSpeciesName.class, name = "SPECIES")
        })
        VertebrateRankName subject,
        Set<VertebrateFood> foods
) implements VertebrateFact<VertebrateDietId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(subject, "subject")
                .notEmpty(foods, "foods")
                .noNullElements(foods, "foodsRecognised");
    }
}
