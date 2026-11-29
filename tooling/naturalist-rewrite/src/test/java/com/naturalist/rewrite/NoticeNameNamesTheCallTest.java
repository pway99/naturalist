package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.java.Assertions.srcTestJava;

class NoticeNameNamesTheCallTest implements RewriteTest {

    private static final String OBSERVER = """
            package com.naturalist.observability;
            public final class Observer {
                public void noticeError(String methodName, String name, Throwable failure, Object handling) { }
            }
            """;
    private static final String METHOD_OBSERVER = """
            package com.naturalist.observability;
            public final class MethodObserver {
                public void noticeError(String name, Throwable failure, Object handling) { }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new NoticeNameNamesTheCall());
    }

    private static SourceSpecs[] withObservers(SourceSpecs subject) {
        return new SourceSpecs[]{java(OBSERVER), java(METHOD_OBSERVER), subject};
    }

    @Test
    void marksAMethodObserverNameEndingInEdOrAble() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        class A {
                            void store(MethodObserver methodObserver, Exception e) {
                                methodObserver.noticeError("inserted", e, null);
                                methodObserver.noticeError("readable", e, null);
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        class A {
                            void store(MethodObserver methodObserver, Exception e) {
                                /*~~(%s)~~>*/methodObserver.noticeError("inserted", e, null);
                                /*~~(%s)~~>*/methodObserver.noticeError("readable", e, null);
                            }
                        }
                        """.formatted(NoticeNameNamesTheCall.message("inserted"),
                        NoticeNameNamesTheCall.message("readable"))))));
    }

    @Test
    void marksAnIrregularPastTenseAndReadsTheObserverNameSecond() {
        rewriteRun(withObservers(srcTestJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            void read(Observer observer, Exception e) {
                                observer.noticeError("read", "found", e, null);
                                observer.noticeError("built", "fileRead", e, null);
                            }
                        }
                        """,
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.Observer;
                        class A {
                            void read(Observer observer, Exception e) {
                                /*~~(%s)~~>*/observer.noticeError("read", "found", e, null);
                                observer.noticeError("built", "fileRead", e, null);
                            }
                        }
                        """.formatted(NoticeNameNamesTheCall.message("found"))))));
    }

    @Test
    void leavesANameThatNamesTheCall() {
        rewriteRun(withObservers(srcMainJava(java(
                """
                        package com.naturalist.x;
                        import com.naturalist.observability.MethodObserver;
                        class A {
                            void store(MethodObserver methodObserver, Exception e, String name) {
                                methodObserver.noticeError("sqlInsert", e, null);
                                methodObserver.noticeError("fileRead", e, null);
                                methodObserver.noticeError("jsonSerialize", e, null);
                                methodObserver.noticeError(name, e, null);
                            }
                        }
                        """))));
    }

    @Test
    void leavesAnotherTypesNoticeError() {
        rewriteRun(srcMainJava(java(
                """
                        package com.naturalist.x;
                        class A {
                            void noticeError(String name, Throwable failure, Object handling) { }
                            void store(Exception e) {
                                noticeError("inserted", e, null);
                            }
                        }
                        """)));
    }
}
