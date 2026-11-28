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

import java.util.List;

/**
 * Rewrites {@code x.value()} on a named value ({@code NamedValue}, {@code EntityName},
 * {@code EntityId}) to {@code NamedValues.value(x)}, the null-safe form, so a missing receiver
 * reads as null instead of throwing an uncounted NPE (J1). A blanket rule (Pat, 2026-11-28): the
 * recipe cannot tell which receivers may be null, so it rewrites every call with an explicit
 * receiver. Calls inside the named-value types themselves and in {@code NamedValues} are left
 * alone, and so is a call with no receiver ({@code value()} on {@code this}). JTE templates are not
 * parsed by OpenRewrite and are not covered.
 */
public class NullSafeValue extends Recipe {

    private static final String NAMED_VALUES = "com.naturalist.ddd.NamedValues";

    /** The kernel types the template names, so it attributes without the kernel on the classpath. */
    private static final String[] STUBS = {
            """
                    package com.naturalist.ddd;
                    public interface NamedValue<T> { T value(); }
                    """,
            """
                    package com.naturalist.ddd;
                    public abstract class EntityName { public String value() { return null; } }
                    """,
            """
                    package com.naturalist.ddd;
                    public abstract class EntityId { public java.util.UUID value() { return null; } }
                    """,
            """
                    package com.naturalist.ddd;
                    public final class NamedValues {
                        public static <T> T value(NamedValue<T> value) { return null; }
                        public static String value(EntityName name) { return null; }
                        public static java.util.UUID value(EntityId id) { return null; }
                    }
                    """
    };

    private static final List<String> KINDS = List.of(
            "com.naturalist.ddd.NamedValue",
            "com.naturalist.ddd.EntityName",
            "com.naturalist.ddd.EntityId");

    @Override
    public String getDisplayName() {
        return "Read a named value through NamedValues.value";
    }

    @Override
    public String getDescription() {
        return "Rewrites x.value() on a NamedValue, EntityName or EntityId to NamedValues.value(x), which "
                + "answers null for a null receiver instead of throwing.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J j = super.visitMethodInvocation(method, ctx);
                if (!(j instanceof J.MethodInvocation mi)) {
                    return j;
                }
                if (!"value".equals(mi.getSimpleName()) || !mi.getArguments().stream().allMatch(a -> a instanceof J.Empty)) {
                    return mi;
                }
                Expression receiver = mi.getSelect();
                if (receiver == null || receiver instanceof J.Identifier id && ("this".equals(id.getSimpleName())
                        || "super".equals(id.getSimpleName()))) {
                    return mi;
                }
                if (!isNamedValueKind(receiver.getType()) || insideExcludedType()) {
                    return mi;
                }
                maybeAddImport(NAMED_VALUES, null, false);
                return JavaTemplate.builder("NamedValues.value(#{any()})")
                        .imports(NAMED_VALUES)
                        .javaParser(JavaParser.fromJavaVersion().dependsOn(STUBS))
                        .build()
                        .apply(getCursor(), mi.getCoordinates().replace(), receiver);
            }

            private boolean isNamedValueKind(JavaType type) {
                return type != null && KINDS.stream().anyMatch(k -> TypeUtils.isAssignableTo(k, type));
            }

            private boolean insideExcludedType() {
                J.ClassDeclaration cd = getCursor().firstEnclosing(J.ClassDeclaration.class);
                if (cd == null || cd.getType() == null) {
                    return false;
                }
                String fqn = cd.getType().getFullyQualifiedName();
                return fqn.equals(NAMED_VALUES) || KINDS.contains(fqn);
            }
        };
    }
}
