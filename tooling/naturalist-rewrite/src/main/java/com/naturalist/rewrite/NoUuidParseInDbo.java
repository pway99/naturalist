package com.naturalist.rewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.J;
import org.openrewrite.marker.SearchResult;

/**
 * Marks {@code UUID.fromString} inside a {@code *Dbo} class. A Dbo reads a stored id with
 * {@code NamedValues.read(<Id>.class, text)}, which answers null for text that is not a UUID, and
 * its invariants count that ({@code idIsUuid}); {@code UUID.fromString} throws on the same text,
 * uncounted (J1, J4). Report-only until every domain's Dbos are clean; it then joins
 * {@code EnforceArchitecture}.
 */
public class NoUuidParseInDbo extends Recipe {
    public static final String MESSAGE = "parses a stored id with UUID.fromString, which throws uncounted; read it with NamedValues.read (J4)";

    private static final MethodMatcher MATCHER = new MethodMatcher("java.util.UUID fromString(String)");

    @Override
    public String getDisplayName() {
        return "Dbos read stored ids through NamedValues.read";
    }

    @Override
    public String getDescription() {
        return "A Dbo hands on what it read: NamedValues.read answers null for text that is not a UUID, "
                + "and the row's invariants count it. UUID.fromString throws on the same text, uncounted.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(MATCHER), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                if (!MATCHER.matches(mi)) {
                    return mi;
                }
                J.ClassDeclaration cd = getCursor().firstEnclosing(J.ClassDeclaration.class);
                if (cd == null || !cd.getSimpleName().endsWith("Dbo")) {
                    return mi;
                }
                return SearchResult.found(mi, MESSAGE);
            }
        });
    }
}
