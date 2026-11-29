package com.naturalist.rewrite;

import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;

import java.util.Set;

/**
 * Marks a {@code noticeError} name that reads as a past-tense result instead of the call that failed (J3 of
 * {@code docs/observability-standards.md}): a name ending in {@code -ed} or {@code -able}, or one of the irregular
 * past tenses the code base has used ({@code found}, {@code built}, {@code read}, ...). On a dashboard
 * {@code inserted} reads as a count of successes; {@code sqlInsert} names what failed.
 *
 * <p>The name is {@code MethodObserver.noticeError}'s first argument and {@code Observer.noticeError}'s second.
 * Only a string literal is checked.
 *
 * <p>Marks, never rewrites: the name is the metric's {@code name} tag, so the author picks the call's name and
 * moves every alert and dashboard that reads the old one in the same change. Applies to main and test sources
 * alike.
 */
public class NoticeNameNamesTheCall extends Recipe {

    private static final String OBSERVER = "com.naturalist.observability.Observer";
    private static final String METHOD_OBSERVER = "com.naturalist.observability.MethodObserver";

    /** Irregular past tenses, and past participles the suffix test does not catch. */
    static final Set<String> PAST_TENSE = Set.of("built", "found", "read", "sent", "written", "thrown",
            "kept", "lost", "made", "taken");

    static String message(String name) {
        return "notices as \"" + name + "\", a past-tense result: name the call that failed (sqlInsert, fileRead, "
                + "jsonSerialize) (J3)";
    }

    /** True when {@code name} reads as a result rather than a call. */
    static boolean pastTense(String name) {
        return name.endsWith("ed") || name.endsWith("able") || PAST_TENSE.contains(name);
    }

    @Override
    public String getDisplayName() {
        return "A noticeError name names the call that failed";
    }

    @Override
    public String getDescription() {
        return "Marks a `noticeError` name literal ending in `-ed` or `-able`, or an irregular past tense such as "
                + "`found`: a caught failure is named after the call that failed (J3).";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(invocation, ctx);
                JavaType.Method type = mi.getMethodType();
                if (type == null || !"noticeError".equals(mi.getSimpleName())) {
                    return mi;
                }
                int position;
                if (TypeUtils.isOfClassType(type.getDeclaringType(), METHOD_OBSERVER)) {
                    position = 0;
                } else if (TypeUtils.isOfClassType(type.getDeclaringType(), OBSERVER)) {
                    position = 1;
                } else {
                    return mi;
                }
                if (mi.getArguments().size() <= position) {
                    return mi;
                }
                Expression argument = mi.getArguments().get(position);
                if (!(argument instanceof J.Literal literal) || !(literal.getValue() instanceof String name)
                        || !pastTense(name)) {
                    return mi;
                }
                return SearchResult.found(mi, message(name));
            }
        };
    }
}
