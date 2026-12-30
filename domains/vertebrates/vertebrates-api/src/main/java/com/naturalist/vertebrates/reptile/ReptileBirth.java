package com.naturalist.vertebrates.reptile;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonSubTypes.Type;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;
import com.naturalist.observability.Constraints;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.VertebrateFact;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.VertebrateSpeciesName;

import java.util.function.Consumer;

/**
 * Whether a rank of reptiles lays eggs or gives birth to live young.
 */
public record ReptileBirth(
        ReptileBirthId id,
        @JsonTypeInfo(use = Id.NAME, property = "subjectRank", include = As.EXTERNAL_PROPERTY)
        @JsonSubTypes({
                @Type(value = VertebrateOrderName.class, name = "ORDER"),
                @Type(value = VertebrateFamilyName.class, name = "FAMILY"),
                @Type(value = VertebrateGenusName.class, name = "GENUS"),
                @Type(value = VertebrateSpeciesName.class, name = "SPECIES")
        })
        VertebrateRankName subject,
        BirthMode mode
) implements VertebrateFact<ReptileBirthId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(subject, "subject")
                .notNull(mode, "mode");
    }
}
