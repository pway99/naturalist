package com.naturalist.chemistry.reaction;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.function.Consumer;

/**
 * A documented chemical reaction with its reactants, products,
 * conditions, and significance to the garden's management context.
 * <p>
 * Reaction instances are loaded from reactions.json at startup.
 * This class defines the schema — the JSON defines specific reactions.
 * <p>
 * No specific reactions (gypsum dissolution, sulfur oxidation etc)
 * are hardcoded here.
 */
public record ReactionProfile(
        ReactionName name,
        String title,
        String equation,
        List<CompoundName> reactants,
        List<CompoundName> products,
        ReactionType type,
        ReactionConditions conditions,
        String significance
) implements NamedEntity<ReactionName> {

    private static final Observer observer = Observer.forClass(ReactionProfile.class);

    public boolean involves(CompoundName compoundName) {
        observer.arguments("involves", i -> i
                .entityName(compoundName, "compoundName"))
                .throwWhenInvalid();
        return reactants.contains(compoundName) || products.contains(compoundName);
    }

    public boolean isBiologicallyCatalyzed() {
        // reads one part of conditions: refuse only what would break here; its full rules are in invariants()
        MethodObserver methodObserver = observer.forMethod("isBiologicallyCatalyzed");
        methodObserver.state(s -> s
                .notNull(conditions, "conditions"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .notNull(conditions, ReactionConditions::requiresBiologicalCatalyst, "requiresBiologicalCatalyst"))
                .throwWhenInvalid();
        return conditions.requiresBiologicalCatalyst();
    }

    public boolean isTemperatureDependent() {
        return conditions.isTemperatureDependent();
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityName(name, "name")
                .notBlank(title, "title")
                .notBlank(equation, "equation")
                .notEmpty(reactants, "reactants")
                .entityNameCollection(reactants, "reactants")
                .entityNameCollection(products, "products")   // may be empty: a volatilization yields no new compound
                .notNull(type, "type")
                .valueObject(conditions, "conditions")
                .notBlank(significance, "significance");
    }
}
