package com.naturalist.observability;

import com.naturalist.observability.constraints.UndeclaredRuleConstraint;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * The rules of an observable a consumer needs for its process, picked from {@link Observable#invariants()} where it
 * makes the check. Only the consumer knows what its process requires, and an object that is wrong elsewhere may still
 * serve it:
 *
 * <pre>{@code
 * i.namedEntity(info, "info", only(CladeInfo::placement))                       // reads the placement alone
 * s.namedEntity(awaiting, "awaiting", except(Sighting::participantsNotEmpty))   // whole but for what is still to come
 * }</pre>
 *
 * <p>A pick matches the rules whose name is the method's, or starts with it and a dot, with everything nested below
 * them. Each is counted under the name a full check gives it. A pick that matches no rule fails as an
 * {@link UndeclaredRuleConstraint}, unless {@code invariants()} skipped a conditional block, which may hold the rule:
 * {@code tooling/observability-review} covers that case.
 */
public final class Rules<T> {

    private static final String UNNAMED = "unnamedRule";

    private static final Rules<Object> ALL = new Rules<>(List.of(), true);

    private final List<Optional<String>> picked;
    private final boolean leftOut;

    private Rules(List<Optional<String>> picked, boolean leftOut) {
        this.picked = picked;
        this.leftOut = leftOut;
    }

    /** The rules picked and no other. */
    @SafeVarargs
    public static <T> Rules<T> only(Rule<? super T> first, Rule<? super T>... more) {
        return new Rules<>(names(first, more), false);
    }

    /** Every rule but those picked, so that a rule the type gains later is checked too. */
    @SafeVarargs
    public static <T> Rules<T> except(Rule<? super T> first, Rule<? super T>... more) {
        return new Rules<>(names(first, more), true);
    }

    /** Every rule: what a check without a pick runs. */
    public static Rules<Object> all() {
        return ALL;
    }

    private static List<Optional<String>> names(Rule<?> first, Rule<?>[] more) {
        List<Optional<String>> names = new ArrayList<>();
        names.add(Rule.nameOf(first));
        for (Rule<?> rule : more) {
            names.add(Rule.nameOf(rule));
        }
        return List.copyOf(names);
    }

    /** These rules of {@code observable}, and one that fails for each pick naming none. */
    public Set<Constraint<?>> of(Observable observable) {
        Constraints declared = new Constraints();
        @SuppressWarnings({"unchecked", "rawtypes"})
        Consumer<Constraints> invariants = (Consumer) observable.invariants();
        invariants.accept(declared);
        Set<Constraint<?>> rules = new LinkedHashSet<>();
        for (Constraint<?> rule : declared.collected()) {
            if (leftOut != picked.stream().anyMatch(name -> names(name, rule))) {
                rules.add(rule);
            }
        }
        for (Optional<String> name : picked) {
            boolean found = declared.collected().stream().anyMatch(rule -> names(name, rule));
            if (name.isEmpty() || !found && !declared.skippedBlock()) {
                rules.add(new UndeclaredRuleConstraint(name.orElse(UNNAMED)));
            }
        }
        return rules;
    }

    private static boolean names(Optional<String> picked, Constraint<?> rule) {
        return picked.isPresent() && (rule.name().equals(picked.get()) || rule.name().startsWith(picked.get() + "."));
    }
}
