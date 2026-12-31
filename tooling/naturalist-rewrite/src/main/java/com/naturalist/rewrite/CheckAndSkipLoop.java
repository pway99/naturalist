package com.naturalist.rewrite;

import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Recognises a for-each loop that filters its elements by hand: its body opens with observations whose only
 * consequence is {@code continue}, so the same elements reach the rest of the body through
 * {@code filter(methodObserver.validState(...))}.
 *
 * <p>A loop is one of these only when filtering first cannot change what it does:
 * <ul>
 *     <li>before and between the checks stand only lookups: {@code map.get(...)}, a record's component, a map
 *     entry's key or value;</li>
 *     <li>after the checks the loop neither skips nor stops;</li>
 *     <li>after the checks the loop only reads what the checks read. Any other use of it (a {@code seen} set added
 *     to, a map handed to a method) may change the answer for the next element.</li>
 * </ul>
 */
final class CheckAndSkipLoop {

    /** Calls that only read the collection or map they are made on. */
    private static final Set<String> READS = Set.of("get", "getOrDefault", "contains", "containsKey", "size", "isEmpty");

    private CheckAndSkipLoop() {
    }

    static boolean matches(J.ForEachLoop loop) {
        if (!(loop.getBody() instanceof J.Block body)) {
            return false;
        }
        List<Statement> statements = body.getStatements();
        int rest = 0;
        for (int index = 0; index < statements.size(); index++) {
            if (skipCondition(statements.get(index)) != null) {
                rest = index + 1;
            } else if (!isLookup(statements.get(index))) {
                break;
            }
        }
        if (rest == 0) {
            return false;
        }
        Set<String> read = outerVariablesRead(loop, statements.subList(0, rest));
        return statements.subList(rest, statements.size()).stream()
                .noneMatch(statement -> skipsOrStops(statement) || mayChange(statement, read));
    }

    /** The constraints of {@code if (observer.state(...).observe(level).isNotValid()) continue;}, else null. */
    private static Expression skipCondition(Statement statement) {
        if (!(statement instanceof J.If check) || check.getElsePart() != null || !onlyContinues(check.getThenPart())
                || !(check.getIfCondition().getTree() instanceof J.MethodInvocation isNotValid)
                || !"isNotValid".equals(isNotValid.getSimpleName())
                || !(isNotValid.getSelect() instanceof J.MethodInvocation observe)
                || !"observe".equals(observe.getSimpleName())
                || !(observe.getSelect() instanceof J.MethodInvocation observation)
                || !("state".equals(observation.getSimpleName()) || "arguments".equals(observation.getSimpleName()))
                || observation.getMethodType() == null) {
            return null;
        }
        JavaType.FullyQualified owner = observation.getMethodType().getDeclaringType();
        return TypeUtils.isOfClassType(owner, ObserveAndFilter.METHOD_OBSERVER)
                || TypeUtils.isOfClassType(owner, ObserveAndFilter.OBSERVER)
                ? observation.getArguments().getLast() : null;
    }

    private static boolean onlyContinues(Statement then) {
        Statement only = then instanceof J.Block block && block.getStatements().size() == 1
                ? block.getStatements().getFirst() : then;
        return only instanceof J.Continue skip && skip.getLabel() == null;
    }

    private static boolean isLookup(Statement statement) {
        return statement instanceof J.VariableDeclarations declaration && declaration.getVariables().size() == 1
                && isLookup(declaration.getVariables().getFirst().getInitializer());
    }

    private static boolean isLookup(Expression value) {
        if (value instanceof J.MethodInvocation call && "get".equals(call.getSimpleName())
                && call.getSelect() instanceof J.Identifier map && TypeUtils.isAssignableTo("java.util.Map", map.getType())) {
            return isPath(call.getArguments().getFirst());
        }
        return isPath(value);
    }

    /** A variable, or a chain of components read from one. */
    private static boolean isPath(Expression value) {
        if (value instanceof J.Identifier) {
            return true;
        }
        if (!(value instanceof J.MethodInvocation call) || call.getMethodType() == null
                || !call.getArguments().stream().allMatch(J.Empty.class::isInstance)) {
            return false;
        }
        JavaType.FullyQualified owner = call.getMethodType().getDeclaringType();
        boolean component = owner.getKind() == JavaType.FullyQualified.Kind.Record
                || TypeUtils.isOfClassType(owner, "java.util.Map$Entry");
        return component && isPath(call.getSelect());
    }

    /** The variables the checks and lookups read, less the element and the loop's own locals. */
    private static Set<String> outerVariablesRead(J.ForEachLoop loop, List<Statement> checks) {
        Set<String> read = new HashSet<>();
        Set<String> declared = new HashSet<>();
        JavaIsoVisitor<Integer> names = new JavaIsoVisitor<Integer>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                if (identifier.getFieldType() != null) {
                    read.add(identifier.getSimpleName());
                }
                return identifier;
            }

            @Override
            public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable,
                                                                      Integer p) {
                declared.add(variable.getSimpleName());
                return super.visitVariable(variable, p);
            }
        };
        names.visit(loop.getControl().getVariable(), 0);
        for (Statement statement : checks) {
            Expression constraints = skipCondition(statement);
            names.visit(constraints == null ? statement : constraints, 0);
        }
        read.removeAll(declared);
        return read;
    }

    /** True when the statement can end this element's turn, or the loop, before the body's end. */
    private static boolean skipsOrStops(Statement statement) {
        AtomicBoolean found = new AtomicBoolean();
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Continue visitContinue(J.Continue skip, AtomicBoolean seen) {
                if (skip.getLabel() != null || !insideNested(false)) {
                    seen.set(true);
                }
                return skip;
            }

            @Override
            public J.Break visitBreak(J.Break stop, AtomicBoolean seen) {
                if (stop.getLabel() != null || !insideNested(true)) {
                    seen.set(true);
                }
                return stop;
            }

            @Override
            public J.Return visitReturn(J.Return exit, AtomicBoolean seen) {
                seen.set(true);
                return exit;
            }

            @Override
            public J.Throw visitThrow(J.Throw exit, AtomicBoolean seen) {
                seen.set(true);
                return exit;
            }

            @Override
            public J.Lambda visitLambda(J.Lambda lambda, AtomicBoolean seen) {
                return lambda; // its exits are its own
            }

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration local, AtomicBoolean seen) {
                return local;
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass created, AtomicBoolean seen) {
                return created;
            }

            private boolean insideNested(boolean orSwitch) {
                return getCursor().getPathAsStream().anyMatch(tree -> tree instanceof J.ForEachLoop
                        || tree instanceof J.ForLoop || tree instanceof J.WhileLoop || tree instanceof J.DoWhileLoop
                        || orSwitch && tree instanceof J.Switch);
            }
        }.visit(statement, found);
        return found.get();
    }

    /** True when the statement does anything with one of the variables but read an entry of it. */
    private static boolean mayChange(Statement statement, Set<String> variables) {
        AtomicBoolean found = new AtomicBoolean();
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, AtomicBoolean seen) {
                if (identifier.getFieldType() != null && variables.contains(identifier.getSimpleName())
                        && !(getCursor().getParentTreeCursor().getValue() instanceof J.MethodInvocation call
                        && call.getSelect() == identifier && READS.contains(call.getSimpleName()))) {
                    seen.set(true);
                }
                return identifier;
            }
        }.visit(statement, found);
        return found.get();
    }
}
