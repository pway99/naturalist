package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.java.Assertions.srcTestJava;

class NoUnobservedThrowTest implements RewriteTest {

    private static final String LEVEL = """
            package com.naturalist.observability;
            public enum Level { INFO, WARN, ERROR }
            """;
    private static final String HANDLING = """
            package com.naturalist.observability;
            public enum Handling { SWALLOWED, RETHROWN, WRAPPED }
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
                public boolean isNotValid() { return false; }
            }
            """;
    private static final String METHOD_OBSERVER = """
            package com.naturalist.observability;
            import java.util.function.Consumer;
            public class MethodObserver {
                public InvariantObservation state(Consumer<? extends Constraints> c) { return null; }
                public InvariantObservation arguments(Consumer<? extends Constraints> c) { return null; }
                public InvariantObservation refused(String name) { return null; }
                public void noticeError(String name, Throwable failure, Handling handling) { }
            }
            """;
    private static final String OBSERVER = """
            package com.naturalist.observability;
            public class Observer {
                public void noticeError(String m, String name, Throwable failure, Handling handling) { }
            }
            """;
    private static final String SUPPRESS = """
            package com.naturalist.observability;
            public @interface SuppressUnobservedThrow { String value(); }
            """;
    private static final String JUNIT_TEST = """
            package org.junit.jupiter.api;
            public @interface Test { }
            """;
    private static final String CONFIGURATION = """
            package org.springframework.context.annotation;
            public @interface Configuration { }
            """;
    private static final String CONFIGURATION_PROPERTIES = """
            package org.springframework.boot.context.properties;
            public @interface ConfigurationProperties { String value() default ""; }
            """;

    private static final String THROW = "/*~~(" + NoUnobservedThrow.THROW_MESSAGE + ")~~>*/";
    private static final String OR_ELSE_THROW = "/*~~(" + NoUnobservedThrow.OR_ELSE_THROW_MESSAGE + ")~~>*/";
    private static final String CATCH = "/*~~(" + NoUnobservedThrow.CATCH_MESSAGE + ")~~>*/";

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new NoUnobservedThrow());
    }

    private void run(SourceSpecs subject) {
        rewriteRun(java(LEVEL), java(HANDLING), java(CONSTRAINTS), java(INVARIANT_OBSERVATION),
                java(METHOD_OBSERVER), java(OBSERVER), java(SUPPRESS), java(JUNIT_TEST), java(CONFIGURATION),
                java(CONFIGURATION_PROPERTIES), subject);
    }

    private void marks(String before, String after) {
        run(srcMainJava(java(before, after)));
    }

    private void leaves(String source) {
        run(srcMainJava(java(source)));
    }

    @Test
    void marksAnUnobservedThrow() {
        marks("""
                package com.naturalist.x;
                class C {
                    void serve(String kind) {
                        if (kind == null) {
                            throw new IllegalArgumentException("kind");
                        }
                    }
                }
                """, """
                package com.naturalist.x;
                class C {
                    void serve(String kind) {
                        if (kind == null) {
                            %sthrow new IllegalArgumentException("kind");
                        }
                    }
                }
                """.formatted(THROW));
    }

    @Test
    void marksAThrowInASwitchArm() {
        marks("""
                package com.naturalist.x;
                class C {
                    int of(String kind) {
                        return switch (kind) {
                            case "a" -> 1;
                            default -> throw new IllegalArgumentException(kind);
                        };
                    }
                }
                """, """
                package com.naturalist.x;
                class C {
                    int of(String kind) {
                        return switch (kind) {
                            case "a" -> 1;
                            default -> %sthrow new IllegalArgumentException(kind);
                        };
                    }
                }
                """.formatted(THROW));
    }

    @Test
    void leavesAThrowAfterAWarnDecision() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.InvariantObservation;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver, boolean busy) {
                        InvariantObservation decision = methodObserver
                                .state(i -> i.isTrue(!busy, "notBusy"))
                                .observe(Level.WARN);
                        if (decision.isNotValid()) {
                            throw new IllegalStateException("busy");
                        }
                    }
                }
                """);
    }

    @Test
    void leavesAThrowWhoseIfConditionObserves() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver, boolean busy) {
                        if (methodObserver.refused("notBusy").observe(Level.WARN).isNotValid()) {
                            throw new IllegalStateException();
                        }
                    }
                }
                """);
    }

    @Test
    void leavesAThrowAndAnOrElseThrowAfterThrowWhenInvalid() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.MethodObserver;
                import java.util.Optional;
                class C {
                    String serve(MethodObserver methodObserver, Optional<String> found) {
                        methodObserver.state(i -> i.isTrue(found.isPresent(), "found")).throwWhenInvalid();
                        return found.orElseThrow();
                    }
                }
                """);
    }

    @Test
    void marksAThrowAfterAnInfoObservation() {
        marks("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver) {
                        methodObserver.refused("notBusy").observe(Level.INFO);
                        throw new IllegalStateException();
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver) {
                        methodObserver.refused("notBusy").observe(Level.INFO);
                        %sthrow new IllegalStateException();
                    }
                }
                """.formatted(THROW));
    }

    @Test
    void leavesAThrowAnEarlierCheckInItsBlockPrecedes() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.MethodObserver;
                class C {
                    int of(MethodObserver methodObserver, String kind) {
                        methodObserver.state(i -> i.isTrue("a".equals(kind), "isKind")).throwWhenInvalid();
                        int length = kind.length();
                        return switch (kind) {
                            case "a" -> length;
                            default -> throw new IllegalStateException("unreachable: " + kind);
                        };
                    }
                }
                """);
    }

    @Test
    void marksAThrowInACatchThatAnObservationBeforeTheTryDoesNotNotice() {
        marks("""
                package com.naturalist.x;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver, String kind) {
                        methodObserver.arguments(i -> i.notNull(kind, "kind")).throwWhenInvalid();
                        try {
                            Integer.parseInt(kind);
                        } catch (NumberFormatException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.MethodObserver;
                class C {
                    void serve(MethodObserver methodObserver, String kind) {
                        methodObserver.arguments(i -> i.notNull(kind, "kind")).throwWhenInvalid();
                        try {
                            Integer.parseInt(kind);
                        } catch (NumberFormatException e) {
                            %sthrow new IllegalStateException(e);
                        }
                    }
                }
                """.formatted(THROW));
    }

    @Test
    void leavesASiteWhoseHelperIsHandedTheMethodObserver() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                import java.util.Optional;
                class C {
                    String serve(MethodObserver methodObserver, String name) {
                        String trimmed = name.trim();
                        String found = known(methodObserver, trimmed).orElseThrow(IllegalStateException::new);
                        if (found.isEmpty()) {
                            throw refusal(methodObserver, "notEmpty");
                        }
                        return found;
                    }
                    private Optional<String> known(MethodObserver methodObserver, String name) {
                        methodObserver.refused("known").observe(Level.WARN);
                        return Optional.empty();
                    }
                    private RuntimeException refusal(MethodObserver methodObserver, String check) {
                        methodObserver.refused(check).observe(Level.WARN);
                        return new IllegalStateException(check);
                    }
                }
                """);
    }

    @Test
    void marksAnUnobservedOrElseThrow() {
        marks("""
                package com.naturalist.x;
                import java.util.Optional;
                class C {
                    String serve(Optional<String> found) {
                        return found.orElseThrow(() -> new IllegalStateException("missing"));
                    }
                }
                """, """
                package com.naturalist.x;
                import java.util.Optional;
                class C {
                    String serve(Optional<String> found) {
                        return %sfound.orElseThrow(() -> new IllegalStateException("missing"));
                    }
                }
                """.formatted(OR_ELSE_THROW));
    }

    @Test
    void leavesAThrowInACatchThatNotices() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.Handling;
                import com.naturalist.observability.Observer;
                import java.io.IOException;
                import java.io.UncheckedIOException;
                class C {
                    private static final Observer observer = new Observer();
                    void serve() {
                        try {
                            read();
                        } catch (IOException e) {
                            observer.noticeError("serve", "fileRead", e, Handling.WRAPPED);
                            cleanUp();
                            throw new UncheckedIOException(e);
                        }
                    }
                    void read() throws IOException { }
                    void cleanUp() { }
                }
                """);
    }

    @Test
    void marksARethrowInACatchThatDoesNotNotice() {
        marks("""
                package com.naturalist.x;
                class C {
                    void serve() {
                        try {
                            read();
                        } catch (RuntimeException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                    void read() { }
                }
                """, """
                package com.naturalist.x;
                class C {
                    void serve() {
                        try {
                            read();
                        } catch (RuntimeException e) {
                            %sthrow new IllegalStateException(e);
                        }
                    }
                    void read() { }
                }
                """.formatted(THROW));
    }

    @Test
    void marksACatchThatSwallows() {
        marks("""
                package com.naturalist.x;
                class C {
                    boolean sent;
                    void serve() {
                        try {
                            send();
                        } catch (RuntimeException e) {
                            sent = false;
                        }
                    }
                    void send() { }
                }
                """, """
                package com.naturalist.x;
                class C {
                    boolean sent;
                    void serve() {
                        try {
                            send();
                        } %scatch (RuntimeException e) {
                            sent = false;
                        }
                    }
                    void send() { }
                }
                """.formatted(CATCH));
    }

    @Test
    void leavesACatchThatAnswersNoticesOrObserves() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.Handling;
                import com.naturalist.observability.Level;
                import com.naturalist.observability.MethodObserver;
                class C {
                    Integer parse(String text) {
                        try {
                            return Integer.valueOf(text);
                        } catch (NumberFormatException e) {
                            return null;
                        }
                    }
                    void send(MethodObserver methodObserver) {
                        try {
                            parse("1");
                        } catch (RuntimeException e) {
                            methodObserver.noticeError("httpPost", e, Handling.SWALLOWED);
                        }
                        try {
                            parse("2");
                        } catch (IllegalStateException e) {
                            methodObserver.refused("notBusy").observe(Level.WARN);
                        }
                    }
                }
                """);
    }

    @Test
    void leavesTestSources() {
        run(srcTestJava(java("""
                package com.naturalist.x;
                class CTest {
                    void fails() {
                        throw new AssertionError("no");
                    }
                }
                """)));
    }

    @Test
    void leavesTheObservabilityPackage() {
        leaves("""
                package com.naturalist.observability;
                class Probe {
                    void check(String name) {
                        if (name == null) throw new IllegalArgumentException("name");
                        try {
                            name.length();
                        } catch (RuntimeException ignored) {
                        }
                    }
                }
                """);
    }

    @Test
    void leavesAPrivateExceptionThrownAndCaughtInItsClass() {
        leaves("""
                package com.naturalist.x;
                class Segments {
                    private static final class Malformed extends RuntimeException { }
                    int marker(int at) {
                        if (at < 0) throw new Malformed();
                        return at;
                    }
                }
                """);
    }

    @Test
    void leavesASuppressedSiteWithAReason() {
        leaves("""
                package com.naturalist.x;
                import com.naturalist.observability.SuppressUnobservedThrow;
                class C {
                    @SuppressUnobservedThrow("the observer is not built yet")
                    C(String kind) {
                        if (kind == null) throw new IllegalArgumentException("kind");
                    }
                }
                """);
    }

    @Test
    void marksASuppressionWithABlankReason() {
        marks("""
                package com.naturalist.x;
                import com.naturalist.observability.SuppressUnobservedThrow;
                class C {
                    @SuppressUnobservedThrow(" ")
                    void serve(String kind) {
                        if (kind == null) throw new IllegalArgumentException("kind");
                    }
                }
                """, """
                package com.naturalist.x;
                import com.naturalist.observability.SuppressUnobservedThrow;
                class C {
                    @SuppressUnobservedThrow(" ")
                    void serve(String kind) {
                        if (kind == null) %sthrow new IllegalArgumentException("kind");
                    }
                }
                """.formatted(THROW));
    }

    @Test
    void leavesAJUnitContractInterfaceInMain() {
        leaves("""
                package com.naturalist.x;
                import org.junit.jupiter.api.Test;
                import java.util.Optional;
                interface FooRepositoryTest {
                    Optional<String> source();
                    @Test
                    default void reads() {
                        String found = source().orElseThrow();
                        if (found.isEmpty()) throw new AssertionError("empty");
                    }
                }
                """);
    }

    @Test
    void leavesATestInfrastructureModule() {
        run(srcMainJava(java("""
                package com.naturalist.data;
                class TestSupport {
                    void load() {
                        throw new IllegalStateException("not loaded");
                    }
                }
                """, spec -> spec.path("kernels/framework-test/src/main/java/com/naturalist/data/TestSupport.java"))));
    }

    @Test
    void leavesAStartupThrowButMarksAStartupSwallow() {
        marks("""
                package com.naturalist.x;
                import org.springframework.context.annotation.Configuration;
                @Configuration
                class Wiring {
                    String provider(String name) {
                        if (name == null) throw new IllegalStateException("no provider");
                        try {
                            return name.trim();
                        } catch (RuntimeException e) {
                            name = "";
                        }
                        return name;
                    }
                }
                """, """
                package com.naturalist.x;
                import org.springframework.context.annotation.Configuration;
                @Configuration
                class Wiring {
                    String provider(String name) {
                        if (name == null) throw new IllegalStateException("no provider");
                        try {
                            return name.trim();
                        } %scatch (RuntimeException e) {
                            name = "";
                        }
                        return name;
                    }
                }
                """.formatted(CATCH));
    }

    @Test
    void leavesAConfigurationPropertiesRecordRefusingAtBoot() {
        leaves("""
                package com.naturalist.x;
                import org.springframework.boot.context.properties.ConfigurationProperties;
                @ConfigurationProperties("naturalist.vision")
                record VisionProperties(String provider) {
                    VisionProperties {
                        if (provider == null) throw new IllegalArgumentException("provider must be set");
                    }
                }
                """);
    }

    @Test
    void leavesTheSeederModule() {
        run(srcMainJava(java("""
                package com.naturalist.seeder;
                class Seeding {
                    void apply() {
                        throw new IllegalStateException("schema missing");
                    }
                }
                """, spec -> spec.path("apps/test-db-seeder/src/main/java/com/naturalist/seeder/Seeding.java"))));
    }
}
