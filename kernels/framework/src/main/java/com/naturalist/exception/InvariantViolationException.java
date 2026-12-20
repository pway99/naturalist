package com.naturalist.exception;

import com.naturalist.observability.Constraint;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import org.apache.commons.lang3.StringUtils;

/**
 * Thrown when one or more invariants are violated during argument validation or entity
 * state observation. Carries the complete set of violations so the caller sees every
 * failure in a single pass — no iterative error discovery.
 *
 * <p>{@link #getMessage()} serialises scope and all violation names into a single readable
 * string. {@link #violations()} exposes the raw {@link Constraint} instances for programmatic
 * inspection.
 */
public class InvariantViolationException extends RuntimeException {

    private static final Observer observer = Observer.forClass(InvariantViolationException.class);

    private final String scope;
    private final List<Constraint<?>> violations;

    public InvariantViolationException(String scope, Collection<? extends Constraint<?>> violations) {
        super(buildMessage(scope, present(violations)));
        this.scope = scope;
        this.violations = present(violations);
    }

    public String scope() {
        return scope;
    }

    public List<Constraint<?>> violations() {
        return violations;
    }

    /** The violations that are there: an exception's constructor never throws, so a null one is left out. */
    private static List<Constraint<?>> present(Collection<? extends Constraint<?>> violations) {
        return observer.arguments("present", i -> i
                .notNull(violations, "violations")
                .noNullElements(violations, "violations"))
                .observe(Level.WARN)
                .<List<Constraint<?>>>whenValid(() -> List.copyOf(violations))
                .otherwise(() -> violations == null ? List.of() : violations.stream()
                        .filter(Objects::nonNull)
                        .<Constraint<?>>map(violation -> violation)
                        .toList());
    }

    private static String buildMessage(String scope, List<Constraint<?>> violations) {
        String where = observer.arguments("buildMessage", i -> i
                .notBlank(scope, "scope")
                .noNullElements(violations, "violations"))
                .observe(Level.WARN)
                .whenValid(() -> scope)
                .otherwise(() -> "no scope given");
        if (violations.isEmpty()) {
            return where + ": invariant violation";
        }
        StringBuilder sb = new StringBuilder(where)
                .append(": ")
                .append(violations.size())
                .append(" invariant violation(s)");
        for (Constraint<?> v : violations) {
            sb.append("\n  - ")
                    .append(v.getClass().getSimpleName())
                    .append(" [").append(v.name()).append("]");
            String err = v.errorMessage();
            if (StringUtils.isNotEmpty(err)) {
                sb.append(": ").append(err);
            }
        }
        return sb.toString();
    }
}