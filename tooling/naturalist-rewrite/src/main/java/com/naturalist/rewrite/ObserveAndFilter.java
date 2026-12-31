package com.naturalist.rewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Observe-and-filter (M14 of {@code docs/observability-standards.md}): a consumer that leaves out the invalid
 * elements filters with {@code validState} / {@code validArguments}, not a hand-written negated observation.
 *
 * <p>Rewrites the one-constraint shape only:
 * {@code .filter(x -> !mo.state(s -> s.K(x, "l")).observe(L).isNotValid())} becomes
 * {@code .filter(mo.validState(L, (s, x) -> s.K(x, "l")))}, {@code observer.state("m", ...)} becomes
 * {@code observer.validState("m", L, ...)}, and {@code arguments} becomes {@code validArguments}. The series is the
 * same ({@code Class.method.label}, the same kind and level), so no dashboard moves.
 *
 * <p>Every other {@code filter} lambda that tests an observation's {@code isNotValid()} (several constraints, a
 * block lambda, a typed parameter) is marked for a hand edit to the same predicate. So is a for-each loop that does the
 * same with {@code continue}: see {@link CheckAndSkipLoop} for which loops those are.
 */
public class ObserveAndFilter extends Recipe {

    static final String OBSERVER = "com.naturalist.observability.Observer";
    static final String METHOD_OBSERVER = "com.naturalist.observability.MethodObserver";
    private static final String INVARIANT_OBSERVATION = "com.naturalist.observability.InvariantObservation";
    private static final String LEVEL = "com.naturalist.observability.Level";

    static final String MESSAGE = "observes and filters by hand: filter with validState / validArguments (M14)";

    static final String LOOP_MESSAGE = "checks and skips by hand: filter the elements with validState / validArguments (M14)";

    /** The kernel types the templates name, so they attribute without the kernel on the classpath. */
    private static final String[] STUBS = {
            """
                    package com.naturalist.observability;
                    public enum Level { INFO, WARN, ERROR }
                    """,
            """
                    package com.naturalist.observability;
                    public class Constraints { }
                    """,
            """
                    package com.naturalist.observability;
                    import java.util.function.BiConsumer;
                    import java.util.function.Predicate;
                    public class MethodObserver {
                        public <T> Predicate<T> validState(Level level, BiConsumer<Constraints, T> check) { return null; }
                        public <T> Predicate<T> validArguments(Level level, BiConsumer<Constraints, T> check) { return null; }
                    }
                    """,
            """
                    package com.naturalist.observability;
                    import java.util.function.BiConsumer;
                    import java.util.function.Predicate;
                    public class Observer {
                        public <T> Predicate<T> validState(String m, Level level, BiConsumer<Constraints, T> check) { return null; }
                        public <T> Predicate<T> validArguments(String m, Level level, BiConsumer<Constraints, T> check) { return null; }
                    }
                    """
    };

    @Override
    public String getDisplayName() {
        return "Observe and filter with validState / validArguments";
    }

    @Override
    public String getDescription() {
        return "Rewrites filter(x -> !mo.state(s -> s.K(x, \"l\")).observe(L).isNotValid()) to "
                + "filter(mo.validState(L, (s, x) -> s.K(x, \"l\"))), and arguments to validArguments; marks every "
                + "other filter lambda that tests isNotValid(), and every for-each loop that only checks its elements and "
                + "skips the invalid ones with continue, for a hand edit.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitLambda(J.Lambda lambda, ExecutionContext ctx) {
                J j = super.visitLambda(lambda, ctx);
                if (!(j instanceof J.Lambda outer) || !isFilterArgument()) {
                    return j;
                }
                J rewritten = rewrite(outer);
                if (rewritten != null) {
                    return rewritten;
                }
                return testsIsNotValid(outer) ? SearchResult.found(outer, MESSAGE) : outer;
            }

            @Override
            public J visitForEachLoop(J.ForEachLoop forEach, ExecutionContext ctx) {
                J j = super.visitForEachLoop(forEach, ctx);
                return j instanceof J.ForEachLoop loop && CheckAndSkipLoop.matches(loop)
                        ? SearchResult.found(loop, LOOP_MESSAGE) : j;
            }

            private boolean isFilterArgument() {
                Object parent = getCursor().getParentTreeCursor().getValue();
                return parent instanceof J.MethodInvocation mi && "filter".equals(mi.getSimpleName())
                        && mi.getArguments().size() == 1;
            }

            /** The predicate form of the one-constraint shape, else null. */
            private J rewrite(J.Lambda outer) {
                String element = soleImplicitParameter(outer);
                if (element == null || !(outer.getBody() instanceof J.Unary not)
                        || not.getOperator() != J.Unary.Type.Not
                        || !(not.getExpression() instanceof J.MethodInvocation isNotValid)
                        || !"isNotValid".equals(isNotValid.getSimpleName())
                        || !isNotValid.getArguments().stream().allMatch(J.Empty.class::isInstance)
                        || !(isNotValid.getSelect() instanceof J.MethodInvocation observe)
                        || !"observe".equals(observe.getSimpleName()) || observe.getArguments().size() != 1
                        || !(observe.getSelect() instanceof J.MethodInvocation observation)
                        || observation.getSelect() == null || observation.getMethodType() == null) {
                    return null;
                }
                String factory = switch (observation.getSimpleName()) {
                    case "state" -> "validState";
                    case "arguments" -> "validArguments";
                    default -> null;
                };
                JavaType.FullyQualified owner = observation.getMethodType().getDeclaringType();
                boolean onMethodObserver = TypeUtils.isOfClassType(owner, METHOD_OBSERVER)
                        && observation.getArguments().size() == 1;
                boolean onObserver = TypeUtils.isOfClassType(owner, OBSERVER) && observation.getArguments().size() == 2;
                if (factory == null || (!onMethodObserver && !onObserver)
                        || !(observation.getArguments().getLast() instanceof J.Lambda inner)) {
                    return null;
                }
                String constraints = soleImplicitParameter(inner);
                if (constraints == null || !(inner.getBody() instanceof J.MethodInvocation constraint)
                        || !(constraint.getSelect() instanceof J.Identifier receiver)
                        || !receiver.getSimpleName().equals(constraints)) {
                    return null;
                }
                String predicate = "(" + constraints + ", " + element + ") -> #{any()}";
                Expression level = observe.getArguments().getFirst();
                if (onMethodObserver) {
                    return JavaTemplate.builder("#{any(" + METHOD_OBSERVER + ")}." + factory + "(#{any(" + LEVEL + ")}, "
                            + predicate + ")")
                            .contextSensitive()
                            .javaParser(JavaParser.fromJavaVersion().dependsOn(STUBS))
                            .build()
                            .apply(getCursor(), outer.getCoordinates().replace(), observation.getSelect(), level,
                                    constraint);
                }
                return JavaTemplate.builder("#{any(" + OBSERVER + ")}." + factory + "(#{any(java.lang.String)}, #{any("
                        + LEVEL + ")}, " + predicate + ")")
                        .contextSensitive()
                        .javaParser(JavaParser.fromJavaVersion().dependsOn(STUBS))
                        .build()
                        .apply(getCursor(), outer.getCoordinates().replace(), observation.getSelect(),
                                observation.getArguments().getFirst(), level, constraint);
            }
        };
    }

    /** The name of a lambda's one untyped parameter, else null. */
    private static String soleImplicitParameter(J.Lambda lambda) {
        if (lambda.getParameters().getParameters().size() != 1
                || !(lambda.getParameters().getParameters().getFirst() instanceof J.VariableDeclarations parameter)
                || parameter.getTypeExpression() != null) {
            return null;
        }
        return parameter.getVariables().getFirst().getSimpleName();
    }

    /** True when the lambda calls {@code isNotValid()} on an observation anywhere in its body. */
    private static boolean testsIsNotValid(J.Lambda lambda) {
        AtomicBoolean found = new AtomicBoolean();
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation, AtomicBoolean seen) {
                JavaType.Method type = invocation.getMethodType();
                if ("isNotValid".equals(invocation.getSimpleName()) && type != null
                        && TypeUtils.isOfClassType(type.getDeclaringType(), INVARIANT_OBSERVATION)) {
                    seen.set(true);
                }
                return super.visitMethodInvocation(invocation, seen);
            }
        }.visit(lambda.getBody(), found);
        return found.get();
    }
}
