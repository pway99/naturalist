package com.naturalist.biogeography;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;
import java.util.Optional;

/**
 * A named biogeographical area used to record where an organism is native,
 * where a field observation was made, or where a heritage selection program
 * is rooted.
 * <p>
 * Bioregions are a small, curated, controlled vocabulary — a sealed type
 * permitting only the regions the application explicitly recognises. Adding
 * a new bioregion is a deliberate code change rather than free-text data
 * entry, which keeps the catalog cartographically meaningful and prevents
 * variant spellings of the same place.
 * <p>
 * The naming and extent of each region tracks the EPA Level III ecoregion
 * boundaries where they coincide with vernacular usage; the vocabulary is
 * bioregional in intent (naturalist-friendly, watershed-and-community based)
 * but ecoregion-precise in geometry. If formal EPA codes ever become useful
 * for reporting, they can be added as a component on individual permits
 * without disturbing consumers.
 * <p>
 * Each permit carries a four-level Durrell {@link Description} so the
 * application can speak about a place at any audience level — preschool
 * through university.
 * <p>
 * The hierarchy is intentionally flat. A nested parent ({@code parent()}
 * returning a containing region) can be added when the application has a
 * concrete need to reason about containment, not before.
 *
 * <h2>Jackson</h2>
 * Serialised as the {@link #slug()} string ({@link JsonValue}); deserialised
 * via {@link #of(String)} ({@link JsonCreator}). An unknown slug answers null,
 * counted at {@code WARN}; a caller probing a slug that may not be a bioregion
 * uses {@link #find(String)}.
 */
public sealed interface Bioregion
        permits SacramentoValley,
        SouthernCascades,
        KlamathMountains,
        CoastRanges,
        SierraNevada,
        ModocPlateau {

    Observer observer = Observer.forClass(Bioregion.class);

    @JsonValue
    String slug();

    String displayName();

    Description description();

    /**
     * The bioregion whose slug is {@code slug}, or null, counted at {@code WARN}, when no bioregion
     * has it (a blank or null slug included). Jackson reads {@code nativeBioregions} through this, so
     * a stale slug in a catalog file builds the record with a null element and its consumer decides
     * (C1, J4), instead of failing the whole load. {@link #find(String)} asks the same question
     * without counting.
     */
    @JsonCreator
    static @Nullable Bioregion of(String slug) {
        MethodObserver methodObserver = observer.forMethod("of");
        if (methodObserver.arguments(i -> i
                .notBlank(slug, "slug"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        Optional<Bioregion> found = find(slug);
        if (methodObserver.state(s -> s
                .isPresent(found, "bioregion"))
                .observe(Level.WARN)
                .isNotValid()) {
            return null;
        }
        return found.get();
    }

    /**
     * The bioregion whose slug is {@code slug}, or empty when no bioregion has it (null included).
     * For a caller that asks whether a slug names a bioregion; {@link #of(String)} is for a slug that must.
     */
    static Optional<Bioregion> find(String slug) {
        if (slug == null) {
            return Optional.empty();
        }
        Bioregion bioregion = switch (slug) {
            case "sacramento-valley" -> new SacramentoValley();
            case "southern-cascades" -> new SouthernCascades();
            case "klamath-mountains" -> new KlamathMountains();
            case "coast-ranges" -> new CoastRanges();
            case "sierra-nevada" -> new SierraNevada();
            case "modoc-plateau" -> new ModocPlateau();
            default -> null;
        };
        return Optional.ofNullable(bioregion);
    }
}
