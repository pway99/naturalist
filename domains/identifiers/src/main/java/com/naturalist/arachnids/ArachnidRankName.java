package com.naturalist.arachnids;

import com.naturalist.ddd.Enums;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.RankName;
import org.jspecify.annotations.Nullable;

/**
 * Sealed marker type for the four arachnid-side Linnaean rank names —
 * {@link ArachnidOrderName}, {@link ArachnidFamilyName}, {@link ArachnidGenusName},
 * {@link ArachnidSpeciesName}.
 *
 * <p>Used as the subject reference on records that may attach to any rank: an observation
 * identified only to family, an image of a genus. A single polymorphic field replaces one
 * nullable column per rank, and a later refinement — "this Latrodectus is <i>Latrodectus
 * mactans</i>" — becomes a single-field update rather than a migration between columns.
 *
 * <p>Four permits — the full chain arachnids catalogues. Only a rank with a record behind
 * it earns one, and arachnids has no subspecies name.
 *
 * <h2>Equality across permits</h2>
 *
 * Class-qualified, inherited from {@link com.naturalist.ddd.EntityName#equals(Object)}:
 * an {@code ArachnidFamilyName} holding {@code "thomisidae"} never equals an
 * {@code ArachnidGenusName} holding the same string.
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
 *     @Type(value = ArachnidOrderName.class,   name = "ORDER"),
 *     @Type(value = ArachnidFamilyName.class,  name = "FAMILY"),
 *     @Type(value = ArachnidGenusName.class,   name = "GENUS"),
 *     @Type(value = ArachnidSpeciesName.class, name = "SPECIES")
 * })
 * ArachnidRankName subject
 * }</pre>
 */
public sealed interface ArachnidRankName extends RankName
        permits ArachnidOrderName, ArachnidFamilyName, ArachnidGenusName, ArachnidSpeciesName {

    Observer observer = Observer.forClass(ArachnidRankName.class);

    /**
     * Creates the appropriate permit for the given slug and Linnaean rank. Only the
     * four ranks arachnids catalogues — order, family, genus, species — are supported.
     * A slug that is not kebab-case, a null rank, or any other rank is observed and
     * refused with an {@link com.naturalist.exception.InvariantViolationException}.
     */
    static ArachnidRankName of(String slug, LinealRank rank) {
        observer.arguments("of", i -> i
                .kebabFormat(slug, "slug")
                .notNull(rank, "rank")
                .isTrue(isArachnidRank(rank), "arachnidRank"))
                .throwWhenInvalid();
        return switch (rank) {
            case ORDER -> ArachnidOrderName.of(slug);
            case FAMILY -> ArachnidFamilyName.of(slug);
            case GENUS -> ArachnidGenusName.of(slug);
            case SPECIES -> ArachnidSpeciesName.of(slug);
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
    static @Nullable ArachnidRankName read(@Nullable String rank, @Nullable String slug) {
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (!isArachnidRank(linealRank)) {
            return null;
        }
        return switch (linealRank) {
            case ORDER -> ArachnidOrderName.of(slug);
            case FAMILY -> ArachnidFamilyName.of(slug);
            case GENUS -> ArachnidGenusName.of(slug);
            case SPECIES -> ArachnidSpeciesName.of(slug);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
        };
    }

    /**
     * Whether {@code rank} is one of the four ranks the arachnids catalogue names; null is not.
     * Every {@link LinealRank} is listed, so a new rank stops this compiling until it is placed.
     */
    static boolean isArachnidRank(LinealRank rank) {
        return rank != null && switch (rank) {
            case ORDER, FAMILY, GENUS, SPECIES -> true;
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> false;
        };
    }
}
