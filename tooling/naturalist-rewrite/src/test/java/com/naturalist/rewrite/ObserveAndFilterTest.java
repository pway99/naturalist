package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;

class ObserveAndFilterTest implements RewriteTest {

    private static final String LEVEL = """
            package com.naturalist.observability;
            public enum Level { INFO, WARN, ERROR }
            """;
    private static final String CONSTRAINTS = """
            package com.naturalist.observability;
            public class Constraints {
                public Constraints isTrue(boolean condition, String name) { return this; }
                public Constraints notNull(Object value, String name) { return this; }
                public Constraints notBlank(String value, String name) { return this; }
            }
            """;
    private static final String INVARIANT_OBSERVATION = """
            package com.naturalist.observability;
            public class InvariantObservation {
                public InvariantObservation observe(Level level) { return this; }
                public boolean isNotValid() { return false; }
            }
            """;
    private static final String METHOD_OBSERVER = """
            package com.naturalist.observability;
            import java.util.function.BiConsumer;
            import java.util.function.Consumer;
            import java.util.function.Predicate;
            public class MethodObserver {
                public InvariantObservation state(Consumer<? extends Constraints> c) { return null; }
                public InvariantObservation arguments(Consumer<? extends Constraints> c) { return null; }
                public <T> Predicate<T> validState(Level level, BiConsumer<Constraints, T> check) { return null; }
                public <T> Predicate<T> validArguments(Level level, BiConsumer<Constraints, T> check) { return null; }
            }
            """;
    private static final String OBSERVER = """
            package com.naturalist.observability;
            import java.util.function.BiConsumer;
            import java.util.function.Consumer;
            import java.util.function.Predicate;
            public class Observer {
                public InvariantObservation state(String m, Consumer<? extends Constraints> c) { return null; }
                public InvariantObservation arguments(String m, Consumer<? extends Constraints> c) { return null; }
                public <T> Predicate<T> validState(String m, Level level, BiConsumer<Constraints, T> check) { return null; }
                public <T> Predicate<T> validArguments(String m, Level level, BiConsumer<Constraints, T> check) { return null; }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ObserveAndFilter());
    }

    private void run(String before, String after) {
        rewriteRun(java(LEVEL), java(CONSTRAINTS), java(INVARIANT_OBSERVATION), java(METHOD_OBSERVER), java(OBSERVER),
                after == null ? srcMainJava(java(before)) : srcMainJava(java(before, after)));
    }

    @Test
    void rewritesAMethodObserverStateFilter() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.List;
                class C {
                    List<String> list(MethodObserver methodObserver, List<String> depicted) {
                        return depicted.stream()
                                .filter(n -> !methodObserver.state(s -> s
                                        .notBlank(n, "depictedCompound"))
                                        .observe(Level.WARN)
                                        .isNotValid())
                                .toList();
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.List;
                class C {
                    List<String> list(MethodObserver methodObserver, List<String> depicted) {
                        return depicted.stream()
                                .filter(methodObserver.validState(Level.WARN, (s, n) -> s
                                        .notBlank(n, "depictedCompound")))
                                .toList();
                    }
                }
                """);
    }

    @Test
    void rewritesAnObserverStateFilter_keepingItsMethodName() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.Observer;
                import java.util.List;
                class C {
                    Observer observer;
                    List<String> compoundEntities(List<String> compounds) {
                        return compounds.stream()
                                .filter(compound -> !observer.state("compoundEntities", s -> s.notBlank(compound, "compound"))
                                        .observe(Level.WARN)
                                        .isNotValid())
                                .toList();
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.Observer;
                import java.util.List;
                class C {
                    Observer observer;
                    List<String> compoundEntities(List<String> compounds) {
                        return compounds.stream()
                                .filter(observer.validState("compoundEntities", Level.WARN, (s, compound) -> s.notBlank(compound, "compound")))
                                .toList();
                    }
                }
                """);
    }

    @Test
    void rewritesAnArgumentsFilterToValidArguments() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.List;
                class C {
                    List<String> accept(MethodObserver methodObserver, List<String> names) {
                        return names.stream()
                                .filter(n -> !methodObserver.arguments(i -> i.notBlank(n, "name")).observe(Level.INFO).isNotValid())
                                .toList();
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.List;
                class C {
                    List<String> accept(MethodObserver methodObserver, List<String> names) {
                        return names.stream()
                                .filter(methodObserver.validArguments(Level.INFO, (i, n) -> i.notBlank(n, "name")))
                                .toList();
                    }
                }
                """);
    }

    @Test
    void marksSeveralConstraintsAndABlockLambda() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.List;
                class C {
                    void m(MethodObserver methodObserver, List<String> names) {
                        names.stream()
                                .filter(n -> !methodObserver.state(s -> s.notBlank(n, "name").isTrue(n.length() < 9, "short"))
                                        .observe(Level.WARN)
                                        .isNotValid())
                                .toList();
                        names.stream()
                                .filter(n -> {
                                    return !methodObserver.state(s -> s.notBlank(n, "name")).observe(Level.WARN).isNotValid();
                                })
                                .toList();
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.List;
                class C {
                    void m(MethodObserver methodObserver, List<String> names) {
                        names.stream()
                                .filter(/*~~(%1$s)~~>*/n -> !methodObserver.state(s -> s.notBlank(n, "name").isTrue(n.length() < 9, "short"))
                                        .observe(Level.WARN)
                                        .isNotValid())
                                .toList();
                        names.stream()
                                .filter(/*~~(%1$s)~~>*/n -> {
                                    return !methodObserver.state(s -> s.notBlank(n, "name")).observe(Level.WARN).isNotValid();
                                })
                                .toList();
                    }
                }
                """.formatted(ObserveAndFilter.MESSAGE));
    }

    @Test
    void leavesThePredicateFormAndOtherFiltersAlone() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.List;
                class C {
                    void m(MethodObserver methodObserver, List<String> names) {
                        names.stream()
                                .filter(methodObserver.validState(Level.WARN, (s, n) -> s.notBlank(n, "name")))
                                .filter(n -> !n.isBlank())
                                .toList();
                    }
                }
                """, null);
    }
}
