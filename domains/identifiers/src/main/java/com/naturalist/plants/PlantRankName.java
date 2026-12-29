package com.naturalist.plants;

import com.naturalist.ddd.Enums;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.taxonomy.RankName;
import org.jspecify.annotations.Nullable;

/**
 * Sealed marker type for the four plant-side Linnaean rank names —
 * {@link PlantOrderName}, {@link PlantFamilyName}, {@link PlantGenusName},
 * {@link PlantSpeciesName}.
 *
 * <p>Used as the subject reference on records that may attach to any rank: a planting
 * whose variety is known only to genus, a phytochemical constituent recorded for a whole
 * genus, an observation identified to family. A single polymorphic field replaces one
 * nullable column per rank, and a later refinement — "this Salvia is <i>Salvia
 * officinalis</i>" — becomes a single-field update rather than a migration between
 * columns.
 *
 * <p>Four permits — the full chain plants catalogues. Only a rank with a record behind it
 * earns one, and plants has no {@code PlantSubspeciesName}: infraspecific specificity is
 * expressed as a {@code Cultivar}, a different axis entirely.
 *
 * <h2>Cultivar is not a permit</h2>
 *
 * A cultivated variety is a horticultural selection <em>within</em> a species, not a
 * rank below it. {@code CultivarName} therefore stays off this type, and a consumer
 * needing both carries them as two components — the same shape as an insect rank entity
 * carrying {@code name} alongside {@code placedIn}:
 *
 * <pre>{@code
 * Planting(PlantRankName subject, @Nullable CultivarName cultivarName, ...)
 * }</pre>
 *
 * Admitting it here would force {@link #rank()} to return null for one permit, and —
 * because a sealed type's permits must share a package in the unnamed module —
 * would drag {@code CultivarName} out of {@code com.naturalist.plants.cultivar}. Both
 * costs are the type reporting that the concept does not belong. See section D of
 * {@code docs/plans/organism-domain-blueprint.md}.
 *
 * <h2>Equality across permits</h2>
 *
 * Class-qualified, inherited from {@link com.naturalist.ddd.EntityName#equals(Object)}:
 * a {@code PlantGenusName} holding {@code "citrus"} never equals a {@code PlantSpeciesName}
 * holding the same string. That matters here more than on the insect side, because
 * plants' catalog has genuinely carried the same slug at two ranks.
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
 *     @Type(value = PlantOrderName.class,   name = "ORDER"),
 *     @Type(value = PlantFamilyName.class,  name = "FAMILY"),
 *     @Type(value = PlantGenusName.class,   name = "GENUS"),
 *     @Type(value = PlantSpeciesName.class, name = "SPECIES")
 * })
 * PlantRankName subject
 * }</pre>
 *
 * producing flat JSON with the discriminator as a sibling field:
 *
 * <pre>{@code
 * { "subjectRank": "GENUS", "subject": "salvia" }
 * }</pre>
 */
public sealed interface PlantRankName extends RankName
        permits PlantOrderName, PlantFamilyName, PlantGenusName, PlantSpeciesName {

    Observer observer = Observer.forClass(PlantRankName.class);

    /**
     * Creates the appropriate permit for the given slug and Linnaean rank. Only the
     * four ranks plants catalogues — order, family, genus, species — are supported.
     * A slug that is not kebab-case, a null rank, or any other rank is observed and
     * refused with an {@link com.naturalist.exception.InvariantViolationException}.
     */
    static PlantRankName of(String slug, LinealRank rank) {
        observer.arguments("of", i -> i
                .kebabFormat(slug, "slug")
                .notNull(rank, "rank")
                .isTrue(isPlantRank(rank), "plantRank"))
                .throwWhenInvalid();
        return switch (rank) {
            case ORDER -> PlantOrderName.of(slug);
            case FAMILY -> PlantFamilyName.of(slug);
            case GENUS -> PlantGenusName.of(slug);
            case SPECIES -> PlantSpeciesName.of(slug);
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
    static @Nullable PlantRankName read(@Nullable String rank, @Nullable String slug) {
        LinealRank linealRank = Enums.named(LinealRank.class, rank);
        if (!isPlantRank(linealRank)) {
            return null;
        }
        return switch (linealRank) {
            case ORDER -> PlantOrderName.of(slug);
            case FAMILY -> PlantFamilyName.of(slug);
            case GENUS -> PlantGenusName.of(slug);
            case SPECIES -> PlantSpeciesName.of(slug);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
        };
    }

    /**
     * Whether {@code rank} is one of the four ranks the plants catalogue names; null is not.
     * Every {@link LinealRank} is listed, so a new rank stops this compiling until it is placed.
     */
    static boolean isPlantRank(LinealRank rank) {
        return rank != null && switch (rank) {
            case ORDER, FAMILY, GENUS, SPECIES -> true;
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> false;
        };
    }
}
