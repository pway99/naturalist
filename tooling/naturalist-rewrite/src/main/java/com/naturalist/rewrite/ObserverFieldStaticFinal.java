package com.naturalist.rewrite;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;

/**
 * Marks an {@code Observer} field that is not {@code static final}, as M8 of
 * {@code docs/observability-standards.md} requires: one Observer per class, built once, so the class's counts are
 * tagged by the class and no instance carries an Observer of its own.
 *
 * <p>Left alone:
 * <ul>
 *     <li>an interface's field, which is {@code static final} implicitly;</li>
 *     <li>the abstract-base shape M8 allows: in an {@code abstract} class, a {@code final} instance field built with
 *     {@code Observer.forClass(getClass(), …)}, at its declaration or in a constructor, so the base's observations
 *     are tagged with the concrete subclass ({@code AbstractEntityRepository}, {@code BehavioralCollection});</li>
 *     <li>test sources, which the standards leave out of scope, and locals.</li>
 * </ul>
 * A mark is not fixed automatically: making the field static changes a {@code getClass()} tag to a class literal,
 * and an injected Observer must be rebuilt in the class. Fix it by hand:
 * {@code private static final Observer observer = Observer.forClass(Foo.class)}.
 */
public class ObserverFieldStaticFinal extends Recipe {

    private static final String OBSERVER = "com.naturalist.observability.Observer";

    static String notStaticFinal(String name) {
        return "Observer field " + name + " is not static final: declare it private static final Observer observer = "
                + "Observer.forClass(<this class>.class) (M8)";
    }

    @Override
    public String getDisplayName() {
        return "Observer fields are static final";
    }

    @Override
    public String getDescription() {
        return "Marks an `Observer` field in main sources that is not `static final` (M8), except the instance field "
                + "an abstract base builds with `Observer.forClass(getClass())` to tag its concrete subclass.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {

            @Override
            public @Nullable J visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof JavaSourceFile source) {
                    boolean isMain = source.getMarkers()
                            .findFirst(JavaSourceSet.class)
                            .map(s -> "main".equals(s.getName()))
                            .orElse(false);
                    if (!isMain) {
                        return (J) tree;
                    }
                }
                return super.visit(tree, ctx);
            }

            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations declarations,
                                                                    ExecutionContext ctx) {
                J.VariableDeclarations vd = super.visitVariableDeclarations(declarations, ctx);
                if (!TypeUtils.isOfClassType(vd.getType(), OBSERVER)) {
                    return vd;
                }
                J.ClassDeclaration owner = owningClass(getCursor());
                if (owner == null || owner.getKind() == J.ClassDeclaration.Kind.Type.Interface
                        || owner.getKind() == J.ClassDeclaration.Kind.Type.Annotation) {
                    return vd;
                }
                boolean isStatic = vd.hasModifier(J.Modifier.Type.Static);
                boolean isFinal = vd.hasModifier(J.Modifier.Type.Final);
                if (isStatic && isFinal) {
                    return vd;
                }
                if (!isStatic && isFinal && owner.hasModifier(J.Modifier.Type.Abstract)
                        && vd.getVariables().stream().allMatch(v -> taggedWithSubclass(owner, v))) {
                    return vd;
                }
                return SearchResult.found(vd, notStaticFinal(vd.getVariables().getFirst().getSimpleName()));
            }
        };
    }

    /** The class whose body declares the variables at {@code cursor}, else null (a local or a parameter). */
    private static J.@Nullable ClassDeclaration owningClass(Cursor cursor) {
        Cursor parent = cursor.getParentTreeCursor();
        if (!(parent.getValue() instanceof J.Block)) {
            return null;
        }
        Cursor grandparent = parent.getParentTreeCursor();
        return grandparent.getValue() instanceof J.ClassDeclaration cd ? cd : null;
    }

    /**
     * True when {@code field} is built with {@code Observer.forClass(getClass(), …)}: at its declaration, or by an
     * assignment in one of {@code owner}'s constructors.
     */
    private static boolean taggedWithSubclass(J.ClassDeclaration owner, J.VariableDeclarations.NamedVariable field) {
        if (field.getInitializer() != null) {
            return isForClassOfGetClass(field.getInitializer());
        }
        JavaType.Variable fieldType = field.getVariableType();
        boolean[] tagged = {false};
        for (Statement statement : owner.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration method && method.isConstructor() && method.getBody() != null) {
                new JavaIsoVisitor<Integer>() {
                    @Override
                    public J.Assignment visitAssignment(J.Assignment assignment, Integer p) {
                        if (assigns(assignment.getVariable(), field.getSimpleName(), fieldType)
                                && isForClassOfGetClass(assignment.getAssignment())) {
                            tagged[0] = true;
                        }
                        return assignment;
                    }
                }.visit(method.getBody(), 0);
            }
        }
        return tagged[0];
    }

    private static boolean assigns(Expression target, String name, JavaType.@Nullable Variable fieldType) {
        J.Identifier identifier = target instanceof J.FieldAccess access ? access.getName()
                : target instanceof J.Identifier id ? id : null;
        return identifier != null && name.equals(identifier.getSimpleName())
                && (fieldType == null || fieldType.equals(identifier.getFieldType()));
    }

    /** True for {@code Observer.forClass(getClass(), …)} or {@code Observer.forClass(this.getClass(), …)}. */
    private static boolean isForClassOfGetClass(Expression expression) {
        if (!(expression instanceof J.MethodInvocation invocation) || !"forClass".equals(invocation.getSimpleName())
                || invocation.getMethodType() == null
                || !TypeUtils.isOfClassType(invocation.getMethodType().getDeclaringType(), OBSERVER)
                || invocation.getArguments().isEmpty()) {
            return false;
        }
        return invocation.getArguments().getFirst() instanceof J.MethodInvocation first
                && "getClass".equals(first.getSimpleName())
                && first.getArguments().stream().allMatch(a -> a instanceof J.Empty)
                && (first.getSelect() == null
                || first.getSelect() instanceof J.Identifier self && "this".equals(self.getSimpleName()));
    }
}
