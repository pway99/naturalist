package com.naturalist.rewrite;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Marks a throw nothing counts (J1 of {@code docs/observability-standards.md}): a {@code throw} statement or an
 * {@code orElseThrow(...)} call in {@code src/main} that no observation directly precedes, and a {@code catch} that
 * swallows its failure without noticing it.
 *
 * <p>A throw is observed when a statement before the one holding it, in its block or an enclosing block of the same
 * method, calls {@code throwWhenInvalid(...)}, {@code noticeError(...)} or {@code observe(Level.WARN)} /
 * {@code observe(Level.ERROR)}; when the condition of an enclosing {@code if} makes such a call; or, for a throw inside
 * a {@code catch}, when that catch calls {@code noticeError(...)} (an observation before the {@code try} did not see
 * what the catch caught); or when it throws what a helper handed the caller's observer returns, or calls
 * {@code orElseThrow} on it, since that helper observes on the caller's behalf. A {@code catch} is fine when it
 * rethrows (the throw is then checked on its own), notices, observes, or returns an answer.
 *
 * <p>Exempt, as the standards agree:
 * <ul>
 *     <li>test sources, and JUnit test types in {@code src/main} (the {@code *EntityRepositoryTest} contracts);</li>
 *     <li>{@code com.naturalist.observability}, which cannot observe through itself;</li>
 *     <li>a private exception a class throws and catches as its own control flow ({@code Malformed});</li>
 *     <li>a method or constructor carrying {@code @SuppressUnobservedThrow("why")} with a reason;</li>
 *     <li>for the throw rule only: the test-infrastructure modules, which never run in production, and startup
 *     assembly, whose throw fails the boot or the run in front of whoever started it ({@code @Configuration} and
 *     {@code @ConfigurationProperties} types, {@code *Assembly} and {@code *RdbmsSeed} types, and
 *     {@code apps/test-db-seeder}). A catch there that carries on past a failure still notices it.</li>
 * </ul>
 *
 * <p>Marks, never rewrites: what to observe, and under which name, is the author's call. A lexical check: it cannot
 * prove the observation names the failure, only that one is there.
 */
public class NoUnobservedThrow extends Recipe {

    static final String THROW_MESSAGE = "throws with nothing counted first: precede it with a throwWhenInvalid() "
            + "check, a decision observed at WARN, or noticeError in its catch (J1)";
    static final String OR_ELSE_THROW_MESSAGE = "orElseThrow with nothing counted first: check the value with "
            + "state(...).throwWhenInvalid() before it (J1)";
    static final String CATCH_MESSAGE = "catches and carries on without noticing: call noticeError(name, e, "
            + "Handling.SWALLOWED), rethrow, or answer (J1, J3)";

    private static final String OBSERVABILITY_PACKAGE = "com.naturalist.observability";
    private static final String METHOD_OBSERVER = "com.naturalist.observability.MethodObserver";
    private static final String OBSERVER = "com.naturalist.observability.Observer";
    private static final String SUPPRESSION = "com.naturalist.observability.SuppressUnobservedThrow";

    /** Modules of test infrastructure that never run in production: their throws fail a test in front of its author. */
    private static final List<String> TEST_INFRASTRUCTURE = List.of("kernels/framework-test/",
            "kernels/persistence-test/", "kernels/observation-test/", "adapters/spring-console-test/");

    /** A one-shot tool run by hand: a failure stops the run with a stack trace in front of whoever started it. */
    private static final List<String> STARTUP_MODULES = List.of("apps/test-db-seeder/");

    private static final Set<String> STARTUP_ANNOTATIONS = Set.of(
            "org.springframework.context.annotation.Configuration",
            "org.springframework.boot.context.properties.ConfigurationProperties");

    private static final Set<String> COUNTING_LEVELS = Set.of("WARN", "ERROR");

    @Override
    public String getDisplayName() {
        return "Every throw is observed first";
    }

    @Override
    public String getDescription() {
        return "Marks a `throw` or `orElseThrow` in main sources that no `throwWhenInvalid()`, WARN decision or "
                + "`noticeError` directly precedes, and a `catch` that carries on without noticing its failure (J1).";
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
                    if (!isMain || inObservabilityPackage(source)) {
                        return (J) tree;
                    }
                }
                return super.visit(tree, ctx);
            }

            @Override
            public J.Throw visitThrow(J.Throw thrown, ExecutionContext ctx) {
                J.Throw t = super.visitThrow(thrown, ctx);
                if (throwRuleApplies(getCursor()) && !inClassControlFlow(t) && !handedTheObserver(t.getException())
                        && !observedBefore(getCursor())) {
                    return SearchResult.found(t, THROW_MESSAGE);
                }
                return t;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(invocation, ctx);
                if ("orElseThrow".equals(mi.getSimpleName()) && throwRuleApplies(getCursor())
                        && !handedTheObserver(mi.getSelect()) && !observedBefore(getCursor())) {
                    return SearchResult.found(mi, OR_ELSE_THROW_MESSAGE);
                }
                return mi;
            }

            @Override
            public J.Try.Catch visitCatch(J.Try.Catch katch, ExecutionContext ctx) {
                J.Try.Catch c = super.visitCatch(katch, ctx);
                if (!exempt(getCursor()) && !handles(katch.getBody())) {
                    return SearchResult.found(c, CATCH_MESSAGE);
                }
                return c;
            }
        };
    }

    private static boolean inObservabilityPackage(JavaSourceFile source) {
        if (!(source instanceof J.CompilationUnit cu) || cu.getPackageDeclaration() == null) {
            return false;
        }
        String pkg = cu.getPackageDeclaration().getPackageName();
        return pkg.equals(OBSERVABILITY_PACKAGE) || pkg.startsWith(OBSERVABILITY_PACKAGE + ".");
    }

    private static String sourcePath(Cursor cursor) {
        JavaSourceFile source = cursor.firstEnclosing(JavaSourceFile.class);
        return source == null ? "" : source.getSourcePath().toString().replace('\\', '/');
    }

    private static boolean underModule(String path, List<String> modules) {
        for (String module : modules) {
            if (path.startsWith(module) || path.contains("/" + module)) {
                return true;
            }
        }
        return false;
    }

    /** Exempt from both rules: a JUnit test type, or a site under a suppression with a reason. */
    private static boolean exempt(Cursor cursor) {
        for (Cursor c = cursor; c != null; c = c.getParent()) {
            Object value = c.getValue();
            if (value instanceof J.MethodDeclaration method && suppressed(method)) {
                return true;
            }
            if (value instanceof J.ClassDeclaration type && isJUnitType(type)) {
                return true;
            }
        }
        return false;
    }

    /** The throw rule: not exempt, and not test infrastructure or startup assembly. */
    private static boolean throwRuleApplies(Cursor cursor) {
        if (exempt(cursor)) {
            return false;
        }
        String path = sourcePath(cursor);
        if (underModule(path, TEST_INFRASTRUCTURE) || underModule(path, STARTUP_MODULES)) {
            return false;
        }
        for (Cursor c = cursor; c != null; c = c.getParent()) {
            if (c.getValue() instanceof J.ClassDeclaration type && isStartupType(type)) {
                return false;
            }
        }
        return true;
    }

    private static boolean suppressed(J.MethodDeclaration method) {
        for (J.Annotation annotation : method.getLeadingAnnotations()) {
            if (!isAnnotation(annotation, SUPPRESSION) || annotation.getArguments() == null) {
                continue;
            }
            for (Expression argument : annotation.getArguments()) {
                Expression value = argument instanceof J.Assignment assignment ? assignment.getAssignment() : argument;
                if (value instanceof J.Literal literal && literal.getValue() instanceof String reason
                        && !reason.isBlank()) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isAnnotation(J.Annotation annotation, String fqn) {
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(annotation.getType());
        if (type != null) {
            return fqn.equals(type.getFullyQualifiedName());
        }
        return fqn.endsWith("." + annotation.getSimpleName());
    }

    private static boolean isJUnitType(J.ClassDeclaration type) {
        for (Statement statement : type.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration method) {
                for (J.Annotation annotation : method.getLeadingAnnotations()) {
                    JavaType.FullyQualified annotationType = TypeUtils.asFullyQualified(annotation.getType());
                    if (annotationType != null && annotationType.getFullyQualifiedName().startsWith("org.junit.")) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isStartupType(J.ClassDeclaration type) {
        String name = type.getSimpleName();
        if (name.endsWith("Assembly") || name.endsWith("RdbmsSeed")) {
            return true;
        }
        for (J.Annotation annotation : type.getLeadingAnnotations()) {
            for (String startup : STARTUP_ANNOTATIONS) {
                if (isAnnotation(annotation, startup)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** A private exception type the same top-level class declares: its own control flow, counted where it is caught. */
    private static boolean inClassControlFlow(J.Throw thrown) {
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(thrown.getException().getType());
        if (type == null || !(type instanceof JavaType.Class declared) || !declared.hasFlags(Flag.Private)) {
            return false;
        }
        return type.getOwningClass() != null;
    }

    /**
     * A helper handed the caller's observer observes on the caller's behalf (M4): {@code throw refusal(methodObserver,
     * ...)} or {@code known(methodObserver, name).orElseThrow(...)}.
     */
    private static boolean handedTheObserver(@Nullable Expression expression) {
        if (!(expression instanceof J.MethodInvocation helper)) {
            return false;
        }
        for (Expression argument : helper.getArguments()) {
            if (TypeUtils.isOfClassType(argument.getType(), METHOD_OBSERVER)
                    || TypeUtils.isOfClassType(argument.getType(), OBSERVER)) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when an observation comes before the statement holding the site, in that statement's block or an enclosing
     * one, up to the method; a throw inside a {@code catch} looks no further than the catch.
     */
    private static boolean observedBefore(Cursor site) {
        Object child = site.getValue();
        for (Cursor c = site.getParentTreeCursor(); !(c.getValue() instanceof SourceFile);
             c = c.getParentTreeCursor()) {
            Object value = c.getValue();
            if (value instanceof J.MethodDeclaration || value instanceof J.ClassDeclaration) {
                return false;
            }
            if (value instanceof J.NewClass newClass && newClass.getBody() == child) {
                return false;
            }
            if (value instanceof J.Block block) {
                List<Statement> statements = block.getStatements();
                int at = indexOf(statements, child);
                for (int i = 0; i < at; i++) {
                    if (!(statements.get(i) instanceof J.Case) && counts(statements.get(i))) {
                        return true;
                    }
                }
            } else if (value instanceof J.If conditional) {
                if (conditional.getIfCondition() != child && counts(conditional.getIfCondition())) {
                    return true;
                }
            } else if (value instanceof J.Try.Catch katch) {
                // what the catch caught is noticed inside it; nothing before the try observed it
                return notices(katch.getBody());
            }
            child = value;
        }
        return false;
    }

    private static int indexOf(List<Statement> statements, Object child) {
        for (int i = 0; i < statements.size(); i++) {
            if (statements.get(i) == child) {
                return i;
            }
        }
        return -1;
    }

    /** True when the tree calls throwWhenInvalid, noticeError, or observe at WARN or ERROR. */
    private static boolean counts(J tree) {
        return contains(tree, mi -> switch (mi.getSimpleName()) {
            case "throwWhenInvalid", "noticeError" -> true;
            case "observe" -> mi.getArguments().size() == 1
                    && COUNTING_LEVELS.contains(levelName(mi.getArguments().get(0)));
            default -> false;
        });
    }

    private static boolean notices(J tree) {
        return contains(tree, mi -> "noticeError".equals(mi.getSimpleName()));
    }

    /** A catch handles its failure when it rethrows, notices, observes at any level, or answers. */
    private static boolean handles(J.Block body) {
        AtomicBoolean handled = new AtomicBoolean(false);
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Throw visitThrow(J.Throw thrown, AtomicBoolean found) {
                found.set(true);
                return thrown;
            }

            @Override
            public J.Return visitReturn(J.Return answer, AtomicBoolean found) {
                if (answer.getExpression() != null) {
                    found.set(true);
                }
                return answer;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation mi, AtomicBoolean found) {
                switch (mi.getSimpleName()) {
                    case "noticeError", "observe", "throwWhenInvalid" -> found.set(true);
                    default -> {
                    }
                }
                return super.visitMethodInvocation(mi, found);
            }
        }.visit(body, handled);
        return handled.get();
    }

    private static String levelName(Expression argument) {
        if (argument instanceof J.FieldAccess access) {
            return access.getSimpleName();
        }
        if (argument instanceof J.Identifier identifier) {
            return identifier.getSimpleName();
        }
        return "";
    }

    private interface InvocationTest {
        boolean matches(J.MethodInvocation invocation);
    }

    private static boolean contains(J tree, InvocationTest test) {
        AtomicBoolean found = new AtomicBoolean(false);
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation mi, AtomicBoolean hit) {
                if (test.matches(mi)) {
                    hit.set(true);
                }
                return super.visitMethodInvocation(mi, hit);
            }
        }.visit(tree, found);
        return found.get();
    }
}
