package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.java.Assertions.srcTestJava;

class ObserverVariableNameTest implements RewriteTest {

    private static final String OBSERVER = """
            package com.naturalist.observability;
            public final class Observer {
                public static Observer forClass(Class<?> c) { return new Observer(); }
                public MethodObserver forMethod(String methodName) { return new MethodObserver(); }
            }
            """;
    private static final String METHOD_OBSERVER = """
            package com.naturalist.observability;
            public final class MethodObserver {
                public void refused(String name) { }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new ObserverVariableName());
    }

    private static SourceSpecs[] withObservers(SourceSpecs subject) {
        return new SourceSpecs[]{java(OBSERVER), java(METHOD_OBSERVER), subject};
    }

    @Test
    void renamesTheObserverFieldAndEveryReference() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer OBSERVER = Observer.forClass(A.class);
                            void serve() {
                                OBSERVER.forMethod("serve");
                                Runnable r = () -> A.OBSERVER.forMethod("serve");
                            }
                            static class Inner {
                                void run() {
                                    OBSERVER.forMethod("run");
                                }
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            void serve() {
                                observer.forMethod("serve");
                                Runnable r = () -> A.observer.forMethod("serve");
                            }
                            static class Inner {
                                void run() {
                                    observer.forMethod("run");
                                }
                            }
                        }
                        """))));
    }

    @Test
    void keepsAnAbstractBasesInstanceField() {
        rewriteRun(withObservers(srcMainJava(java(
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
    void marksANonPrivateObserverField() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        interface Contract {
                            Observer OBSERVER = Observer.forClass(Contract.class);
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        interface Contract {
                            /*~~(%s)~~>*/Observer OBSERVER = Observer.forClass(Contract.class);
                        }
                        """.formatted(ObserverVariableName.notPrivate("OBSERVER"))))));
    }

    @Test
    void marksAFieldRenameAVariableInTheClassWouldShadow() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer OBSERVER = Observer.forClass(A.class);
                            void serve(Object observer) {
                                OBSERVER.forMethod("serve");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            /*~~(%s)~~>*/private static final Observer OBSERVER = Observer.forClass(A.class);
                            void serve(Object observer) {
                                OBSERVER.forMethod("serve");
                            }
                        }
                        """.formatted(ObserverVariableName.taken("OBSERVER", "observer"))))));
    }

    @Test
    void renamesAMethodObserverLocalInMainAndTestSources() {
        rewriteRun(java(OBSERVER), java(METHOD_OBSERVER), srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            void serve() {
                                MethodObserver mo = observer.forMethod("serve");
                                mo.refused("busy");
                                Runnable r = () -> mo.refused("late");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            void serve() {
                                MethodObserver methodObserver = observer.forMethod("serve");
                                methodObserver.refused("busy");
                                Runnable r = () -> methodObserver.refused("late");
                            }
                        }
                        """)),
                srcTestJava(java(
                        """
                                package com.naturalist.x;
                                import com.naturalist.observability.MethodObserver;
                                import com.naturalist.observability.Observer;
                                class ATest {
                                    void serves() {
                                        MethodObserver serves = Observer.forClass(ATest.class).forMethod("serves");
                                        serves.refused("busy");
                                    }
                                }
                                """,
                        """
                                package com.naturalist.x;
                                import com.naturalist.observability.MethodObserver;
                                import com.naturalist.observability.Observer;
                                class ATest {
                                    void serves() {
                                        MethodObserver methodObserver = Observer.forClass(ATest.class).forMethod("serves");
                                        methodObserver.refused("busy");
                                    }
                                }
                                """)));
    }

    @Test
    void marksTwoMethodObserverLocalsInOneMethod() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            void serve(Observer observer) {
                                MethodObserver m = observer.forMethod("serve");
                                MethodObserver other = observer.forMethod("other");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            void serve(Observer observer) {
                                MethodObserver /*~~(%s)~~>*/m = observer.forMethod("serve");
                                MethodObserver /*~~(%s)~~>*/other = observer.forMethod("other");
                            }
                        }
                        """.formatted(ObserverVariableName.twoLocals("m"), ObserverVariableName.twoLocals("other"))))));
    }

    @Test
    void marksALocalWhoseNewNameIsTaken() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private final String methodObserver = "taken";
                            void serve(Observer observer) {
                                MethodObserver m = observer.forMethod("serve");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private final String methodObserver = "taken";
                            void serve(Observer observer) {
                                MethodObserver /*~~(%s)~~>*/m = observer.forMethod("serve");
                            }
                        }
                        """.formatted(ObserverVariableName.taken("m", "methodObserver"))))));
    }

    @Test
    void renamesAHelpersParameterToMethodObserver() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        class A {
                            private final MethodObserver m;
                            A(MethodObserver m) {
                                this.m = m;
                            }
                            private static void keep(MethodObserver buildObserver) {
                                buildObserver.refused("kept");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        class A {
                            private final MethodObserver methodObserver;
                            A(MethodObserver methodObserver) {
                                this.methodObserver = methodObserver;
                            }
                            private static void keep(MethodObserver methodObserver) {
                                methodObserver.refused("kept");
                            }
                        }
                        """))));
    }

    @Test
    void namesTheParameterAfterItsCallerBesideTheHelpersOwn() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            void identify() {
                                MethodObserver methodObserver = observer.forMethod("identify");
                                reserve(methodObserver);
                            }
                            private void reserve(MethodObserver methodObserver) {
                                MethodObserver mo = observer.forMethod("reserve");
                                methodObserver.refused("withinBudget");
                                mo.refused("stored");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            void identify() {
                                MethodObserver methodObserver = observer.forMethod("identify");
                                reserve(methodObserver);
                            }
                            private void reserve(MethodObserver identifyObserver) {
                                MethodObserver methodObserver = observer.forMethod("reserve");
                                identifyObserver.refused("withinBudget");
                                methodObserver.refused("stored");
                            }
                        }
                        """))));
    }

    @Test
    void keepsACallerNamedParameterAndMarksAnUndecidedOne() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            void identify() {
                                reserve(observer.forMethod("identify"));
                                check(observer.forMethod("identify"));
                            }
                            void retry() {
                                check(observer.forMethod("retry"));
                            }
                            private void reserve(MethodObserver identifyObserver) {
                                MethodObserver methodObserver = observer.forMethod("reserve");
                            }
                            private void check(MethodObserver m) {
                                MethodObserver methodObserver = observer.forMethod("check");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            void identify() {
                                reserve(observer.forMethod("identify"));
                                check(observer.forMethod("identify"));
                            }
                            void retry() {
                                check(observer.forMethod("retry"));
                            }
                            private void reserve(MethodObserver identifyObserver) {
                                MethodObserver methodObserver = observer.forMethod("reserve");
                            }
                            private void check(MethodObserver /*~~(%s)~~>*/m) {
                                MethodObserver methodObserver = observer.forMethod("check");
                            }
                        }
                        """.formatted(ObserverVariableName.undecidedCaller("m"))))));
    }

    @Test
    void leavesALocalInAnAnonymousClassToItsOwnMethod() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            Runnable task() {
                                MethodObserver methodObserver = observer.forMethod("task");
                                return new Runnable() {
                                    @Override
                                    public void run() {
                                        MethodObserver m = observer.forMethod("run");
                                    }
                                };
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class A {
                            private static final Observer observer = Observer.forClass(A.class);
                            Runnable task() {
                                MethodObserver methodObserver = observer.forMethod("task");
                                return new Runnable() {
                                    @Override
                                    public void run() {
                                        MethodObserver /*~~(%s)~~>*/m = observer.forMethod("run");
                                    }
                                };
                            }
                        }
                        """.formatted(ObserverVariableName.taken("m", "methodObserver"))))));
    }

    @Test
    void renamesASingleMethodObserverFieldAndEveryReference() {
        rewriteRun(java(OBSERVER), java(METHOD_OBSERVER), srcTestJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class ATest {
                            private static final MethodObserver OBSERVER =
                                    Observer.forClass(ATest.class).forMethod("observe");
                            void held() {
                                OBSERVER.refused("held");
                                Runnable r = () -> ATest.OBSERVER.refused("lambda");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class ATest {
                            private static final MethodObserver methodObserver =
                                    Observer.forClass(ATest.class).forMethod("observe");
                            void held() {
                                methodObserver.refused("held");
                                Runnable r = () -> ATest.methodObserver.refused("lambda");
                            }
                        }
                        """)));
    }

    @Test
    void renamesAMethodObserverFieldThatAConstructorAssignsFromASameNamedParameter() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        final class Walk {
                            private final MethodObserver m;
                            private Walk(MethodObserver methodObserver) {
                                this.m = methodObserver;
                            }
                            static Walk of(MethodObserver methodObserver) {
                                return new Walk(methodObserver);
                            }
                            void skip() {
                                m.refused("junk");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        final class Walk {
                            private final MethodObserver methodObserver;
                            private Walk(MethodObserver methodObserver) {
                                this.methodObserver = methodObserver;
                            }
                            static Walk of(MethodObserver methodObserver) {
                                return new Walk(methodObserver);
                            }
                            void skip() {
                                methodObserver.refused("junk");
                            }
                        }
                        """))));
    }

    @Test
    void marksANonPrivateMethodObserverField() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        class Walk {
                            final MethodObserver m;
                            Walk(MethodObserver given) {
                                this.m = given;
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        class Walk {
                            /*~~(%s)~~>*/final MethodObserver m;
                            Walk(MethodObserver methodObserver) {
                                this.m = methodObserver;
                            }
                        }
                        """.formatted(ObserverVariableName.notPrivateMethodObserver("m"))))));
    }

    @Test
    void marksAMethodObserverFieldThatAMethodsOwnMethodObserverWouldShadow() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        final class Walk {
                            private final MethodObserver m;
                            private Walk(MethodObserver given) {
                                this.m = given;
                            }
                            void skip(MethodObserver methodObserver) {
                                m.refused("junk");
                                methodObserver.refused("other");
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        final class Walk {
                            /*~~(%s)~~>*/private final MethodObserver m;
                            private Walk(MethodObserver methodObserver) {
                                this.m = methodObserver;
                            }
                            void skip(MethodObserver methodObserver) {
                                m.refused("junk");
                                methodObserver.refused("other");
                            }
                        }
                        """.formatted(ObserverVariableName.taken("m", "methodObserver"))))));
    }

    @Test
    void leavesTwoMethodObserverFieldsAlone() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        import com.naturalist.observability.Observer;
                        class Walk {
                            private static final MethodObserver READ = Observer.forClass(Walk.class).forMethod("read");
                            private static final MethodObserver WRITE = Observer.forClass(Walk.class).forMethod("write");
                        }
                        """))));
    }
}
