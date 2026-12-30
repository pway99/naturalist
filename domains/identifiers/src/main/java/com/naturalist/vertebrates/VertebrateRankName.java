package com.naturalist.vertebrates;

import com.naturalist.ddd.Enums;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.RankName;
import org.jspecify.annotations.Nullable;

/**
 * Sealed marker type for the four vertebrate-side Linnaean rank names —
 * {@link VertebrateOrderName}, {@link VertebrateFamilyName}, {@link VertebrateGenusName},
 * {@link VertebrateSpeciesName}.
 *
 * <p>Used as the subject reference on records that may attach to any rank: an observation
 * identified only to family, an image of a genus. A single polymorphic field replaces one
 * nullable column per rank, and a later refinement — "this Crotalus is <i>Crotalus
 * oreganus</i>" — becomes a single-field update rather than a migration between columns.
 *
 * <p>Four permits — the full chain vertebrates catalogues. Only a rank with a record behind
 * it earns one, and vertebrates has no subspecies name.
 *
 * <h2>Equality across permits</h2>
 *
 * Class-qualified, inherited from {@link com.naturalist.ddd.EntityName#equals(Object)}:
 * a {@code VertebrateFamilyName} holding {@code "corvidae"} never equals a
 * {@code VertebrateGenusName} holding the same string.
 *
 * <h2>JSON</h2>
 *
 * Jackson polymorphic dispatch is configured <em>at the consuming field</em>, never on
 * this interface, so leaf-class serialization stays a plain slug via the
 * {@code @JsonValue} on {@code value()}. A consumer declares it on its component:
 *
 * <pre>{@code
 * @JsonTypeInfo(use = Id.NAME, property = "subjectRank", include = As.EXTERNAL_PROPERTY)
 * @JsonSubTypes({
 *     @Type(value = VertebrateOrderName.class,   name = "ORDER"),
 *     @Type(value = VertebrateFamilyName.class,  name = "FAMILY"),
 *     @Type(value = VertebrateGenusName.class,   name = "GENUS"),
 *     @Type(value = VertebrateSpeciesName.class, name = "SPECIES")
 * })
 * VertebrateRankName subject
 * }</pre>
 */
public sealed interface VertebrateRankName extends RankName
        permits VertebrateOrderName, VertebrateFamilyName, VertebrateGenusName, VertebrateSpeciesName {

    Observer observer = Observer.forClass(VertebrateRankName.class);

    /**
     * Creates the appropriate permit for the given slug and Linnaean rank. Only the
     * four ranks vertebrates catalogues — order, family, genus, species — are supported.
     * A slug that is not kebab-case, a null rank, or any other rank is observed and
     * refused with an {@link com.naturalist.exception.InvariantViolationException}.
     */
    static VertebrateRankName of(String slug, LinealRank rank) {
        observer.arguments("of", i -> i
                .kebabFormat(slug, "slug")
                .notNull(rank, "rank")
                .isTrue(isVertebrateRank(rank), "vertebrateRank"))
                .throwWhenInvalid();
        return switch (rank) {
            case ORDER -> VertebrateOrderName.of(slug);
            case FAMILY -> VertebrateFamilyName.of(slug);
            case GENUS -> VertebrateGenusName.of(slug);
            case SPECIES -> VertebrateSpeciesName.of(slug);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> throw new IllegalStateException("unreachable: " + rank);
        };
    }

    /**
     * The name a stored row spells, read without throwing: null when {@code rank} is blank, names no
     * {@link LinealRank}, or is not one of this catalogue's ranks; otherwise the permit for that rank, holding
     * {@code slug} as given, so a malformed slug stays invalid for the consumer to observe. A Dbo's
     * {@code toEntity} reads its rank columns through this; {@link #of} is the checked factory. It does not
     * count: the row's own invariants already observe its rank and name columns.
     */
    static @Nullable VertebrateRankName read(@Nullable String rank, @Nullable String slug) {
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (!isVertebrateRank(linealRank)) {
            return null;
        }
        return switch (linealRank) {
            case ORDER -> VertebrateOrderName.of(slug);
            case FAMILY -> VertebrateFamilyName.of(slug);
            case GENUS -> VertebrateGenusName.of(slug);
            case SPECIES -> VertebrateSpeciesName.of(slug);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
        };
    }

    /**
     * Whether {@code rank} is one of the four ranks the vertebrates catalogue names; null is not.
     * Every {@link LinealRank} is listed, so a new rank stops this compiling until it is placed.
     */
    static boolean isVertebrateRank(LinealRank rank) {
        return rank != null && switch (rank) {
            case ORDER, FAMILY, GENUS, SPECIES -> true;
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> false;
        };
    }
}
