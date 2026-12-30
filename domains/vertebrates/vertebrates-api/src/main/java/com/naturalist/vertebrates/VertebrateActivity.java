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
 * When a rank of vertebrates is up and about, at least one {@link ActivityTime}. Times nobody has recorded are a missing
 * record, never an empty set.
 */
public record VertebrateActivity(
        VertebrateActivityId id,
        @JsonTypeInfo(use = Id.NAME, property = "subjectRank", include = As.EXTERNAL_PROPERTY)
        @JsonSubTypes({
                @Type(value = VertebrateOrderName.class, name = "ORDER"),
                @Type(value = VertebrateFamilyName.class, name = "FAMILY"),
                @Type(value = VertebrateGenusName.class, name = "GENUS"),
                @Type(value = VertebrateSpeciesName.class, name = "SPECIES")
        })
        VertebrateRankName subject,
        Set<ActivityTime> times
) implements VertebrateFact<VertebrateActivityId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(subject, "subject")
                .notEmpty(times, "times")
                .noNullElements(times, "timesRecognised");
    }
}
