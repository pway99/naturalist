package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;

class RefusedDecisionTest implements RewriteTest {

    private static final String LEVEL = """
            package com.naturalist.observability;
            public enum Level { INFO, WARN, ERROR }
            """;
    private static final String CONSTRAINTS = """
            package com.naturalist.observability;
            public class Constraints {
                public Constraints isTrue(boolean condition, String name) { return this; }
                public Constraints notNull(Object value, String name) { return this; }
            }
            """;
    private static final String INVARIANT_OBSERVATION = """
            package com.naturalist.observability;
            public class InvariantObservation {
                public InvariantObservation observe(Level level) { return this; }
                public void throwWhenInvalid() { }
            }
            """;
    private static final String METHOD_OBSERVER = """
            package com.naturalist.observability;
            import java.util.function.Consumer;
            public class MethodObserver {
                public InvariantObservation state(Consumer<? extends Constraints> c) { return null; }
                public InvariantObservation arguments(Consumer<? extends Constraints> c) { return null; }
                public InvariantObservation refused(String name) { return null; }
            }
            """;
    private static final String OBSERVER = """
            package com.naturalist.observability;
            import java.util.function.Consumer;
            public class Observer {
                public InvariantObservation state(String m, Consumer<? extends Constraints> c) { return null; }
                public InvariantObservation refused(String m, String name) { return null; }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new RefusedDecision());
    }

    private void run(String before, String after) {
        rewriteRun(java(LEVEL), java(CONSTRAINTS), java(INVARIANT_OBSERVATION), java(METHOD_OBSERVER), java(OBSERVER),
                after == null ? srcMainJava(java(before)) : srcMainJava(java(before, after)));
    }

    @Test
    void rewritesAMethodObserverDecision() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver) {
                        methodObserver.state(i -> i
                                .isTrue(false, "notBusy"))
                                .observe(Level.WARN);
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver) {
                        methodObserver.refused("notBusy")
                                .observe(Level.WARN);
                    }
                }
                """);
    }

    @Test
    void rewritesAnObserverDecision_keepingItsTerminal() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Observer;
                class C {
                    Observer observer;
                    void fetch(String check) {
                        observer.state("fetch", s -> s.isTrue(false, check)).throwWhenInvalid();
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.Observer;
                class C {
                    Observer observer;
                    void fetch(String check) {
                        observer.refused("fetch", check).throwWhenInvalid();
                    }
                }
                """);
    }

    @Test
    void leavesChecksAndArgumentsAlone() {
        run("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void m(MethodObserver methodObserver, Object o, boolean ok) {
                        methodObserver.state(s -> s.isTrue(false, "a").notNull(o, "o")).observe(Level.WARN);
                        methodObserver.state(s -> s.isTrue(ok, "ok")).observe(Level.WARN);
                        methodObserver.arguments(s -> s.isTrue(false, "capturedAt")).observe(Level.INFO);
                    }
                }
                """, null);
    }
}
