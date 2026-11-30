package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.java.Assertions.srcTestJava;

class ObserverFieldStaticFinalTest implements RewriteTest {

    private static final String OBSERVER = """
            package com.naturalist.observability;
            public final class Observer {
                public enum MonitoringMode { ON_FAILURE, ALWAYS }
                public static Observer forClass(Class<?> c) { return new Observer(); }
                public static Observer forClass(Class<?> c, MonitoringMode mode) { return new Observer(); }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ObserverFieldStaticFinal());
    }

    private static SourceSpecs[] withObserver(SourceSpecs subject) {
        return new SourceSpecs[]{java(OBSERVER), subject};
    }

    @Test
    void leavesAStaticFinalObserverField() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        final class A {
                            private static final Observer observer = Observer.forClass(A.class);
                        }
                        """))));
    }

    @Test
    void marksAnInstanceObserverField() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        final class A {
                            private final Observer observer = Observer.forClass(getClass(), Observer.MonitoringMode.ALWAYS);
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        final class A {
                            /*~~(%s)~~>*/private final Observer observer = Observer.forClass(getClass(), Observer.MonitoringMode.ALWAYS);
                        }
                        """.formatted(ObserverFieldStaticFinal.notStaticFinal("observer"))))));
    }

    @Test
    void marksAStaticObserverFieldThatIsNotFinal() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static Observer observer = Observer.forClass(A.class);
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            /*~~(%s)~~>*/private static Observer observer = Observer.forClass(A.class);
                        }
                        """.formatted(ObserverFieldStaticFinal.notStaticFinal("observer"))))));
    }

    @Test
    void marksAnInjectedObserverField() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            private final Observer observer;
                            A(Observer observer) {
                                this.observer = observer;
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            /*~~(%s)~~>*/private final Observer observer;
                            A(Observer observer) {
                                this.observer = observer;
                            }
                        }
                        """.formatted(ObserverFieldStaticFinal.notStaticFinal("observer"))))));
    }

    @Test
    void leavesAnAbstractBaseThatTagsTheConcreteSubclass() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        abstract class Base {
                            private final Observer observer = Observer.forClass(getClass());
                            protected Observer observer() { return observer; }
                        }
                        """))));
    }

    @Test
    void leavesAnAbstractBaseThatBuildsItsSubclassObserverInTheConstructor() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        abstract class Base {
                            private final Observer observer;
                            protected Base(Observer.MonitoringMode mode) {
                                this.observer = Observer.forClass(getClass(), mode);
                            }
                            protected Observer observer() { return observer; }
                        }
                        """))));
    }

    @Test
    void marksAnAbstractBaseFieldThatIsNotTaggedWithTheSubclass() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        abstract class Base {
                            private final Observer observer = Observer.forClass(Base.class);
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        abstract class Base {
                            /*~~(%s)~~>*/private final Observer observer = Observer.forClass(Base.class);
                        }
                        """.formatted(ObserverFieldStaticFinal.notStaticFinal("observer"))))));
    }

    @Test
    void marksAnAbstractBaseFieldThatIsNotFinal() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        abstract class Base {
                            private Observer observer = Observer.forClass(getClass());
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        abstract class Base {
                            /*~~(%s)~~>*/private Observer observer = Observer.forClass(getClass());
                        }
                        """.formatted(ObserverFieldStaticFinal.notStaticFinal("observer"))))));
    }

    @Test
    void leavesAnInterfaceConstantWhichIsStaticFinalImplicitly() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        interface Contract {
                            Observer observer = Observer.forClass(Contract.class);
                        }
                        """))));
    }

    @Test
    void leavesALocalObserverAlone() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            void serve() {
                                Observer observer = Observer.forClass(A.class);
                            }
                        }
                        """))));
    }

    @Test
    void leavesTestSources() {
        rewriteRun(withObserver(srcTestJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class ATest {
                            private final Observer observer = Observer.forClass(ATest.class);
                        }
                        """))));
    }

    @Test
    void marksAnObserverFieldOfANestedClass() {
        rewriteRun(withObserver(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            static final class Inner {
                                private final Observer observer = Observer.forClass(Inner.class);
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            static final class Inner {
                                /*~~(%s)~~>*/private final Observer observer = Observer.forClass(Inner.class);
                            }
                        }
                        """.formatted(ObserverFieldStaticFinal.notStaticFinal("observer"))))));
    }
}
