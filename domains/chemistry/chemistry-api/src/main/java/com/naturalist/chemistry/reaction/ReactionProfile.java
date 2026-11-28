package com.naturalist.chemistry.reaction;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.observability.Constraints;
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
        observer.state("isBiologicallyCatalyzed", s -> s
                .valueObject(conditions, "conditions"))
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
                .valueObject(conditions, "conditions");
    }
}
