package com.naturalist.observability.constraints;

import com.naturalist.observability.Constraint;

/**
 * Fails always: a consumer picked a rule its observable does not declare ({@link com.naturalist.observability.Rules}),
 * so nothing was checked by that pick. The code that picks is wrong, not the value. {@code unnamedRule} stands for a
 * pick that is no method reference.
 */
public record UndeclaredRuleConstraint(String name) implements Constraint<String> {

    @Override
    public String value() {
        return name;
    }

    @Override
    public boolean isValid() {
        return false;
    }

    @Override
    public UndeclaredRuleConstraint withName(String name) {
        return new UndeclaredRuleConstraint(name);
    }

    @Override
    public String errorMessage() {
        return name + " names no rule in the observable's invariants()";
    }
}
