package com.naturalist.rewrite;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.RenameVariable;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.SearchResult;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Names the observer variables as M13 of {@code docs/observability-standards.md} does:
 * <ul>
 *     <li>a class's {@code Observer} field is {@code observer} (not {@code OBSERVER});</li>
 *     <li>a class's single {@code MethodObserver} field is {@code methodObserver} (not {@code m} or
 *     {@code OBSERVER});</li>
 *     <li>a method's {@code MethodObserver} local is {@code methodObserver} (not {@code m}, {@code mo}, or the
 *     method's name);</li>
 *     <li>a helper's {@code MethodObserver} parameter is {@code methodObserver} too, unless the helper has a
 *     {@code MethodObserver} local of its own: the parameter, which carries the caller's scope, is then
 *     {@code <caller>Observer}.</li>
 * </ul>
 * Every reference follows the rename. A variable rename changes no metric: the {@code naturalist.invariant.check}
 * series is named by the strings the observer is given, never by the variable that holds it.
 *
 * <p>Marks instead of renaming when the rename is not safe or not decidable: a non-private {@code Observer} or
 * {@code MethodObserver} field (another file may read it), a new name another variable or field in scope already
 * takes (for a {@code MethodObserver} field: a method declaring a {@code methodObserver} of its own that reads the
 * field without {@code this.}), a method with two {@code MethodObserver} locals, or a parameter whose caller is not
 * the one method in the same file that calls the helper. A class with two {@code MethodObserver} fields is left
 * alone. The modifiers are not touched (M8 is its own rule), and neither is a lambda parameter, which M13 does not
 * name. Applies to main and test sources alike.
 */
public class ObserverVariableName extends Recipe {

    private static final String OBSERVER = "com.naturalist.observability.Observer";
    private static final String METHOD_OBSERVER = "com.naturalist.observability.MethodObserver";

    static final String FIELD = "observer";
    static final String LOCAL = "methodObserver";

    static String notPrivate(String name) {
        return "Observer field " + name + " is not private, so another file may read it: rename it to " + FIELD
                + " by hand (M13)";
    }

    static String notPrivateMethodObserver(String name) {
        return "MethodObserver field " + name + " is not private, so another file may read it: rename it to " + LOCAL
                + " by hand (M13)";
    }

    static String taken(String name, String wanted) {
        return name + " is not renamed to " + wanted + ": that name is already taken in scope (M13)";
    }

    static String twoLocals(String name) {
        return name + " is one of two MethodObserver locals in this method: name them by hand (M13)";
    }

    static String undecidedCaller(String name) {
        return name + " carries a caller's scope beside the helper's own methodObserver, and no single caller in this "
                + "file names it: name it <caller>Observer by hand (M13)";
    }

    @Override
    public String getDisplayName() {
        return "Observer variables are named observer and methodObserver";
    }

    @Override
    public String getDescription() {
        return "Renames an `Observer` field to `observer`, a `MethodObserver` local to `methodObserver`, and a "
                + "helper's `MethodObserver` parameter to `methodObserver` or `<caller>Observer`, and a class's single "
                + "`MethodObserver` field to `methodObserver` (M13); marks a rename it cannot make safely.";
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaIsoVisitor<ExecutionContext>() {

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = renameObserverField(super.visitClassDeclaration(classDecl, ctx), ctx);
                return renameMethodObserverField(cd, ctx);
            }

            private J.ClassDeclaration renameMethodObserverField(J.ClassDeclaration cd, ExecutionContext ctx) {
                List<J.VariableDeclarations.NamedVariable> fields = new ArrayList<>();
                for (Statement statement : cd.getBody().getStatements()) {
                    if (statement instanceof J.VariableDeclarations declarations
                            && TypeUtils.isOfClassType(declarations.getType(), METHOD_OBSERVER)) {
                        fields.addAll(declarations.getVariables());
                    }
                }
                if (fields.size() != 1 || LOCAL.equals(fields.getFirst().getSimpleName())) {
                    return cd;
                }
                J.VariableDeclarations.NamedVariable field = fields.getFirst();
                String name = field.getSimpleName();
                J.VariableDeclarations declarations = declarationOf(cd, field);
                if (declarations == null) {
                    return cd;
                }
                String refusal = !declarations.hasModifier(J.Modifier.Type.Private) ? notPrivateMethodObserver(name)
                        : shadowed(cd, field) ? taken(name, LOCAL) : null;
                if (refusal != null) {
                    return markDeclaration(cd, declarations, refusal);
                }
                return (J.ClassDeclaration) new RenameVariable<ExecutionContext>(field, LOCAL)
                        .visitNonNull(cd, ctx, getCursor().getParentOrThrow());
            }

            private J.ClassDeclaration renameObserverField(J.ClassDeclaration cd, ExecutionContext ctx) {
                List<J.VariableDeclarations.NamedVariable> fields = new ArrayList<>();
                for (Statement statement : cd.getBody().getStatements()) {
                    if (statement instanceof J.VariableDeclarations declarations
                            && TypeUtils.isOfClassType(declarations.getType(), OBSERVER)) {
                        fields.addAll(declarations.getVariables());
                    }
                }
                if (fields.size() != 1 || FIELD.equals(fields.getFirst().getSimpleName())) {
                    return cd;
                }
                J.VariableDeclarations.NamedVariable field = fields.getFirst();
                String name = field.getSimpleName();
                J.VariableDeclarations declarations = declarationOf(cd, field);
                if (declarations == null) {
                    return cd;
                }
                boolean isPrivate = declarations.hasModifier(J.Modifier.Type.Private);
                String refusal = !isPrivate ? notPrivate(name)
                        : declaredNames(cd).contains(FIELD) ? taken(name, FIELD) : null;
                if (refusal != null) {
                    return markDeclaration(cd, declarations, refusal);
                }
                return (J.ClassDeclaration) new RenameVariable<ExecutionContext>(field, FIELD)
                        .visitNonNull(cd, ctx, getCursor().getParentOrThrow());
            }

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);
                if (md.getBody() == null) {
                    return md;
                }
                List<J.VariableDeclarations.NamedVariable> parameters = new ArrayList<>();
                for (Statement parameter : md.getParameters()) {
                    if (parameter instanceof J.VariableDeclarations declarations
                            && TypeUtils.isOfClassType(declarations.getType(), METHOD_OBSERVER)) {
                        parameters.addAll(declarations.getVariables());
                    }
                }
                List<J.VariableDeclarations.NamedVariable> locals = methodObserverLocals(md.getBody());
                Set<String> taken = new HashSet<>(declaredNames(md));
                taken.addAll(enclosingFieldNames(getCursor()));

                Map<J.VariableDeclarations.NamedVariable, String> renames = new LinkedHashMap<>();
                Map<J.VariableDeclarations.NamedVariable, String> marks = new LinkedHashMap<>();
                for (J.VariableDeclarations.NamedVariable parameter : parameters) {
                    String name = parameter.getSimpleName();
                    if (locals.isEmpty() && parameters.size() == 1) {
                        plan(parameter, LOCAL, taken, renames, marks);
                    } else if (!locals.isEmpty() && (LOCAL.equals(name) || !name.endsWith("Observer"))) {
                        String caller = soleCaller(md);
                        if (caller == null) {
                            marks.put(parameter, undecidedCaller(name));
                        } else {
                            plan(parameter, caller + "Observer", taken, renames, marks);
                        }
                    }
                }
                if (locals.size() > 1) {
                    for (J.VariableDeclarations.NamedVariable local : locals) {
                        if (!LOCAL.equals(local.getSimpleName())) {
                            marks.put(local, twoLocals(local.getSimpleName()));
                        }
                    }
                } else if (locals.size() == 1) {
                    parameters.stream()
                            .filter(p -> LOCAL.equals(p.getSimpleName()) && renames.containsKey(p))
                            .findFirst()
                            .ifPresent(freed -> taken.remove(LOCAL));
                    boolean parameterStaysLocal = parameters.stream()
                            .anyMatch(p -> LOCAL.equals(p.getSimpleName()) && !renames.containsKey(p));
                    J.VariableDeclarations.NamedVariable local = locals.getFirst();
                    if (parameterStaysLocal && !LOCAL.equals(local.getSimpleName())) {
                        marks.put(local, taken(local.getSimpleName(), LOCAL));
                    } else {
                        plan(local, LOCAL, taken, renames, marks);
                    }
                }

                Cursor parent = getCursor().getParentOrThrow();
                for (Map.Entry<J.VariableDeclarations.NamedVariable, String> rename : renames.entrySet()) {
                    md = (J.MethodDeclaration) new RenameVariable<ExecutionContext>(rename.getKey(), rename.getValue())
                            .visitNonNull(md, ctx, parent);
                }
                if (!marks.isEmpty()) {
                    md = (J.MethodDeclaration) new JavaIsoVisitor<ExecutionContext>() {
                        @Override
                        public J.VariableDeclarations.NamedVariable visitVariable(
                                J.VariableDeclarations.NamedVariable variable, ExecutionContext c) {
                            J.VariableDeclarations.NamedVariable v = super.visitVariable(variable, c);
                            String message = marks.get(variable);
                            return message == null ? v : SearchResult.found(v, message);
                        }
                    }.visitNonNull(md, ctx, parent);
                }
                return md;
            }

            /** The one method of this file that calls {@code helper}, else null. */
            private @Nullable String soleCaller(J.MethodDeclaration helper) {
                JavaType.Method type = helper.getMethodType();
                J.CompilationUnit file = getCursor().firstEnclosing(J.CompilationUnit.class);
                if (type == null || file == null) {
                    return null;
                }
                Set<String> callers = new HashSet<>();
                new JavaIsoVisitor<Set<String>>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation invocation, Set<String> found) {
                        J.MethodInvocation mi = super.visitMethodInvocation(invocation, found);
                        if (TypeUtils.isOfType(mi.getMethodType(), type)) {
                            J.MethodDeclaration enclosing = getCursor().firstEnclosing(J.MethodDeclaration.class);
                            found.add(enclosing == null ? "" : enclosing.getSimpleName());
                        }
                        return mi;
                    }
                }.visit(file, callers);
                if (callers.size() != 1) {
                    return null;
                }
                String caller = callers.iterator().next();
                return caller.isEmpty() || caller.equals(helper.getSimpleName()) ? null : caller;
            }
        };
    }

    /**
     * True when renaming {@code field} to {@code methodObserver} would change what a reference means: another field of
     * {@code cd} already takes the name, or a method of {@code cd} declares a {@code methodObserver} of its own and reads
     * the field without {@code this.} (a constructor's {@code this.m = methodObserver} stays apart).
     */
    private static boolean shadowed(J.ClassDeclaration cd, J.VariableDeclarations.NamedVariable field) {
        for (Statement statement : cd.getBody().getStatements()) {
            if (statement instanceof J.VariableDeclarations declarations
                    && declarations.getVariables().stream().anyMatch(v -> LOCAL.equals(v.getSimpleName()))) {
                return true;
            }
        }
        JavaType.Variable fieldType = field.getVariableType();
        boolean[] shadowed = {false};
        new JavaIsoVisitor<Integer>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, Integer p) {
                if (declaredNames(method).contains(LOCAL) && readsUnqualified(method, field.getSimpleName(), fieldType)) {
                    shadowed[0] = true;
                }
                return super.visitMethodDeclaration(method, p);
            }
        }.visit(cd.getBody(), 0);
        return shadowed[0];
    }

    /** True when {@code method} names {@code field} by its simple name alone, not as {@code this.field}. */
    private static boolean readsUnqualified(J.MethodDeclaration method, String name, JavaType.@Nullable Variable fieldType) {
        boolean[] reads = {false};
        new JavaIsoVisitor<Integer>() {
            @Override
            public J.FieldAccess visitFieldAccess(J.FieldAccess fieldAccess, Integer p) {
                visit(fieldAccess.getTarget(), p); // the accessed name is qualified; only the target may read it bare
                return fieldAccess;
            }

            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                if (name.equals(identifier.getSimpleName())
                        && (fieldType == null || fieldType.equals(identifier.getFieldType()))) {
                    reads[0] = true;
                }
                return identifier;
            }
        }.visit(method.getBody(), 0);
        return reads[0];
    }

    /** Renames {@code variable} to {@code wanted} unless it is named so already, or marks it when the name is taken. */
    private static void plan(J.VariableDeclarations.NamedVariable variable, String wanted, Set<String> taken,
                             Map<J.VariableDeclarations.NamedVariable, String> renames,
                             Map<J.VariableDeclarations.NamedVariable, String> marks) {
        String name = variable.getSimpleName();
        if (name.equals(wanted)) {
            return;
        }
        if (taken.contains(wanted)) {
            marks.put(variable, taken(name, wanted));
            return;
        }
        renames.put(variable, wanted);
        taken.add(wanted);
    }

    /** The {@code MethodObserver} locals declared in {@code body}, lambdas included, not in a nested class. */
    private static List<J.VariableDeclarations.NamedVariable> methodObserverLocals(J.Block body) {
        List<J.VariableDeclarations.NamedVariable> locals = new ArrayList<>();
        new JavaIsoVisitor<List<J.VariableDeclarations.NamedVariable>>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl,
                                                            List<J.VariableDeclarations.NamedVariable> found) {
                return classDecl; // a nested class's methods are methods of their own
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, List<J.VariableDeclarations.NamedVariable> found) {
                newClass.getArguments().forEach(argument -> visit(argument, found));
                return newClass; // an anonymous class's methods are methods of their own
            }

            @Override
            public J.Lambda visitLambda(J.Lambda lambda, List<J.VariableDeclarations.NamedVariable> found) {
                visit(lambda.getBody(), found); // a lambda parameter is not a local M13 names
                return lambda;
            }

            @Override
            public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations declarations,
                                                                    List<J.VariableDeclarations.NamedVariable> found) {
                if (TypeUtils.isOfClassType(declarations.getType(), METHOD_OBSERVER)) {
                    found.addAll(declarations.getVariables());
                }
                return super.visitVariableDeclarations(declarations, found);
            }
        }.visit(body, locals);
        return locals;
    }

    /** Every variable name declared anywhere inside {@code tree}. */
    private static Set<String> declaredNames(J tree) {
        Set<String> names = new HashSet<>();
        new JavaIsoVisitor<Set<String>>() {
            @Override
            public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable,
                                                                      Set<String> found) {
                found.add(variable.getSimpleName());
                return super.visitVariable(variable, found);
            }
        }.visit(tree, names);
        return names;
    }

    /** The field names of every class enclosing the cursor, and the names declared in every enclosing method. */
    private static Set<String> enclosingFieldNames(Cursor cursor) {
        Set<String> names = new HashSet<>();
        for (Cursor c = cursor; c != null; c = c.getParent()) {
            if (c != cursor && c.getValue() instanceof J.MethodDeclaration outer) {
                // an anonymous or local class's method: the enclosing method's names are in scope too
                names.addAll(declaredNames(outer));
            }
            if (c.getValue() instanceof J.ClassDeclaration cd) {
                for (Statement statement : cd.getBody().getStatements()) {
                    if (statement instanceof J.VariableDeclarations declarations) {
                        declarations.getVariables().forEach(v -> names.add(v.getSimpleName()));
                    }
                }
            }
        }
        return names;
    }

    /** The declaration in {@code cd}'s body that declares {@code field}, else null. */
    private static J.@Nullable VariableDeclarations declarationOf(J.ClassDeclaration cd, J.VariableDeclarations.NamedVariable field) {
        for (Statement statement : cd.getBody().getStatements()) {
            if (statement instanceof J.VariableDeclarations declarations && declarations.getVariables().contains(field)) {
                return declarations;
            }
        }
        return null;
    }

    private static J.ClassDeclaration markDeclaration(J.ClassDeclaration cd, J.VariableDeclarations declarations,
                                                      String message) {
        return cd.withBody(cd.getBody().withStatements(cd.getBody().getStatements().stream()
                .map(s -> s == declarations ? SearchResult.found(s, message) : s)
                .toList()));
    }
}
