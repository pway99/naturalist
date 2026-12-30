package com.naturalist.vertebrates.bird;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonSubTypes.Type;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;
import com.naturalist.observability.Constraints;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateFact;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * How a rank of birds nests: what it lays its eggs in and what its chicks are like when they hatch. Either part may be
 * unknown, and at least one is recorded.
 */
public record BirdNesting(
        BirdNestingId id,
        @JsonTypeInfo(use = Id.NAME, property = "subjectRank", include = As.EXTERNAL_PROPERTY)
        @JsonSubTypes({
                @Type(value = VertebrateOrderName.class, name = "ORDER"),
                @Type(value = VertebrateFamilyName.class, name = "FAMILY"),
                @Type(value = VertebrateGenusName.class, name = "GENUS"),
                @Type(value = VertebrateSpeciesName.class, name = "SPECIES")
        })
        VertebrateRankName subject,
        @Nullable NestType nest,
        @Nullable ChickDevelopment chicks
) implements VertebrateFact<BirdNestingId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(subject, "subject")
                .isTrue(nest != null || chicks != null, "somethingRecorded");
    }
}
