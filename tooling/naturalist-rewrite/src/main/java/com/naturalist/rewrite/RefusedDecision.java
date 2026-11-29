package com.naturalist.rewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

/**
 * Rewrites a decision recorded as a constraint that can never hold into {@code refused} (PL-21):
 * {@code methodObserver.state(s -> s.isTrue(false, name))} becomes {@code methodObserver.refused(name)}, and
 * {@code observer.state("m", s -> s.isTrue(false, name))} becomes {@code observer.refused("m", name)}. The
 * terminal operation that follows is kept. It is the same {@code naturalist.invariant.check} series, so the
 * metric does not change. Only a lambda whose whole body is that one {@code isTrue(false, ...)} on its own
 * parameter is rewritten; a chain with other constraints is a check, not a decision, and is left alone. So is
 * {@code arguments(...)}: {@code refused} is tagged {@code kind=state}, and moving an argument refusal there would
 * change its tag.
 */
public class RefusedDecision extends Recipe {

    private static final String OBSERVER = "com.naturalist.observability.Observer";
    private static final String METHOD_OBSERVER = "com.naturalist.observability.MethodObserver";

    /** The kernel types the templates name, so they attribute without the kernel on the classpath. */
    private static final String[] STUBS = {
            """
                    package com.naturalist.observability;
                    public class InvariantObservation { }
                    """,
            """
                    package com.naturalist.observability;
                    public class MethodObserver {
                        public InvariantObservation refused(String name) { return null; }
                    }
                    """,
            """
                    package com.naturalist.observability;
                    public class Observer {
                        public InvariantObservation refused(String methodName, String name) { return null; }
                    }
                    """
    };

    @Override
    public String getDisplayName() {
        return "Record a decision with refused, not a constraint that can never hold";
    }

    @Override
    public String getDescription() {
        return "Rewrites state(s -> s.isTrue(false, name)) on an Observer or MethodObserver to refused(name), "
                + "which emits the same series.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J j = super.visitMethodInvocation(method, ctx);
                if (!(j instanceof J.MethodInvocation mi) || !"state".equals(mi.getSimpleName())
                        || mi.getSelect() == null || mi.getMethodType() == null) {
                    return j;
                }
                JavaType.FullyQualified owner = mi.getMethodType().getDeclaringType();
                boolean onMethodObserver = TypeUtils.isOfClassType(owner, METHOD_OBSERVER)
                        && mi.getArguments().size() == 1;
                boolean onObserver = TypeUtils.isOfClassType(owner, OBSERVER) && mi.getArguments().size() == 2;
                if (!onMethodObserver && !onObserver) {
                    return mi;
                }
                Expression name = forcedViolationName(mi.getArguments().getLast());
                if (name == null) {
                    return mi;
                }
                if (onMethodObserver) {
                    return JavaTemplate.builder("#{any(" + METHOD_OBSERVER + ")}.refused(#{any(java.lang.String)})")
                            .javaParser(JavaParser.fromJavaVersion().dependsOn(STUBS))
                            .build()
                            .apply(getCursor(), mi.getCoordinates().replace(), mi.getSelect(), name);
                }
                return JavaTemplate.builder("#{any(" + OBSERVER + ")}.refused(#{any(java.lang.String)}, #{any(java.lang.String)})")
                        .javaParser(JavaParser.fromJavaVersion().dependsOn(STUBS))
                        .build()
                        .apply(getCursor(), mi.getCoordinates().replace(), mi.getSelect(),
                                mi.getArguments().getFirst(), name);
            }
        };
    }

    /** The {@code name} of a lambda {@code s -> s.isTrue(false, name)}, else null. */
    private static Expression forcedViolationName(Expression argument) {
        if (!(argument instanceof J.Lambda lambda) || lambda.getParameters().getParameters().size() != 1
                || !(lambda.getParameters().getParameters().getFirst() instanceof J.VariableDeclarations parameter)
                || !(lambda.getBody() instanceof J.MethodInvocation call)) {
            return null;
        }
        String parameterName = parameter.getVariables().getFirst().getSimpleName();
        boolean onParameter = call.getSelect() instanceof J.Identifier id && id.getSimpleName().equals(parameterName);
        if (!onParameter || !"isTrue".equals(call.getSimpleName()) || call.getArguments().size() != 2
                || !(call.getArguments().getFirst() instanceof J.Literal literal)
                || !Boolean.FALSE.equals(literal.getValue())) {
            return null;
        }
        return call.getArguments().get(1);
    }
}
