package com.naturalist.vertebrates.reptile;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonSubTypes.Type;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.annotation.JsonTypeInfo.As;
import com.fasterxml.jackson.annotation.JsonTypeInfo.Id;
import com.naturalist.observability.Constraints;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateFact;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * Whether a rank of reptiles is venomous, from a published source, and what to do near a dangerous one. The
 * {@code advice} is required when the status is {@link VenomStatus#DANGEROUS}.
 * <p>
 * A rank with no record takes one from above only when that one is {@code DANGEROUS}. The other two count for the rank
 * they were recorded for and no other, since either could play down a dangerous relative. A rank left with none is shown
 * as not known, with a warning not to touch.
 */
public record ReptileVenom(
        ReptileVenomId id,
        @JsonTypeInfo(use = Id.NAME, property = "subjectRank", include = As.EXTERNAL_PROPERTY)
        @JsonSubTypes({
                @Type(value = VertebrateOrderName.class, name = "ORDER"),
                @Type(value = VertebrateFamilyName.class, name = "FAMILY"),
                @Type(value = VertebrateGenusName.class, name = "GENUS"),
                @Type(value = VertebrateSpeciesName.class, name = "SPECIES")
        })
        VertebrateRankName subject,
        VenomStatus status,
        @Nullable String advice
) implements VertebrateFact<ReptileVenomId> {

    /** The longest advice the store holds (the {@code reptile_venom.advice} column). */
    public static final Integer MAX_ADVICE_LENGTH = 1000;

    /**
     * Only {@link VenomStatus#DANGEROUS} does. {@code MILD} and {@code NOT_VENOMOUS} count for the rank they were recorded
     * for and no other, since either could play down a dangerous relative.
     */
    @Override
    public boolean holdsBelow() {
        return status == VenomStatus.DANGEROUS;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .identifier(subject, "subject")
                .notNull(status, "status")
                .when(status == VenomStatus.DANGEROUS, w -> w
                        .notBlank(advice, "adviceWhenDangerous"))
                .maxLength(advice, MAX_ADVICE_LENGTH, "advice");
    }
}
