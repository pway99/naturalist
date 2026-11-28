package com.naturalist.rewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.marker.SearchResult;

import java.util.List;

/**
 * Fails the dry run on a subclass that overrides {@code Transaction.execute} or
 * {@code TestEntitySource.save}. Each is the checking base method in front of a protected hook
 * ({@code doExecute}, {@code doSave}), which J7 exempts from checking its own arguments because the
 * base checks them first. The base method would be {@code final} to keep that guarantee, but a
 * CGLIB proxy must override it ({@code @Transactional}), so this recipe stands in for
 * {@code final}.
 */
public class NoProxiedBaseOverride extends Recipe {
    public static final String MESSAGE = "overrides a checking base method that a proxy keeps non-final; override its protected hook instead (J7)";

    private static final List<String> BASES = List.of(
            "com.naturalist.data.Transaction",
            "com.naturalist.data.TestEntitySource");

    private static final List<MethodMatcher> MATCHERS = List.of(
            new MethodMatcher("com.naturalist.data.Transaction execute(..)", true),
            new MethodMatcher("com.naturalist.data.TestEntitySource save(..)", true));

    @Override
    public String getDisplayName() {
        return "Never override Transaction.execute or TestEntitySource.save";
    }

    @Override
    public String getDescription() {
        return "Transaction.execute and TestEntitySource.save check their arguments before calling the "
                + "protected hook a subclass implements. They cannot be final because a proxy overrides them, "
                + "so a subclass must not override them either (J7).";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);
                J.ClassDeclaration cd = getCursor().firstEnclosing(J.ClassDeclaration.class);
                if (cd == null || cd.getType() == null || BASES.contains(cd.getType().getFullyQualifiedName())) {
                    return md;
                }
                JavaType.Method type = md.getMethodType();
                if (type == null) {
                    return md;
                }
                for (MethodMatcher matcher : MATCHERS) {
                    if (matcher.matches(md, cd)) {
                        return SearchResult.found(md, MESSAGE);
                    }
                }
                return md;
            }
        };
    }
}
