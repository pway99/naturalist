package com.naturalist.insects.lifestage;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * The stage's role in its species's chemistry story (e.g. Battus philenor:
 * larva ACQUISITION, pupa RETENTION, adult EXPRESSION, egg MATERNAL_TRANSFER).
 * Cross-stage consistency enforced on the InsectSpeciesInfo aggregate root.
 * <p>
 * {@code compounds} names the chemistry-domain compounds the stage carries (Battus philenor:
 * aristolochic acids I and II at every stage). A catalog entry that omits them reads as none, counted at WARN.
 */
public record StageChemistryRole(
        Role role,
        @Nullable String notes,
        List<CompoundName> compounds
) implements ValueObject {

    private static final Observer observer = Observer.forClass(StageChemistryRole.class);

    public StageChemistryRole {
        List<CompoundName> given = compounds;
        compounds = observer.arguments("constructor", i -> i
                .notNull(given, "compounds"))
                .observe(Level.WARN)
                .whenValid(() -> given)
                .otherwise(List::of);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(role, "role")
                .entityNameCollection(compounds, "compounds");
    }

    public enum Role {
        ACQUISITION,
        RETENTION,
        EXPRESSION,
        MATERNAL_TRANSFER
    }
}
