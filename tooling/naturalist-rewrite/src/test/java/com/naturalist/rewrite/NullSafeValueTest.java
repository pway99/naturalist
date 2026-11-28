package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;

class NullSafeValueTest implements RewriteTest {

    private static final String ENTITY_NAME = """
            package com.naturalist.ddd;
            public abstract class EntityName {
                final String value;
                protected EntityName(String value) { this.value = value; }
                public String value() { return value; }
            }
            """;

    private static final String NAMED_VALUES = """
            package com.naturalist.ddd;
            public final class NamedValues {
                public static String value(EntityName name) { return name == null ? null : name.value(); }
            }
            """;

    private static final String CONCEPT_NAME = """
            package com.naturalist.library;
            import com.naturalist.ddd.EntityName;
            public final class ConceptName extends EntityName {
                private ConceptName(String value) { super(value); }
                public static ConceptName of(String value) { return new ConceptName(value); }
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new NullSafeValue());
    }

    @Test
    void rewritesValueOnAnEntityName() {
        rewriteRun(
                java(ENTITY_NAME),
                java(NAMED_VALUES),
                java(CONCEPT_NAME),
                srcMainJava(java(
                        """
                                package com.naturalist.library;
                                class C { String slug(ConceptName name) { return name.value(); } }
                                """,
                        """
                                package com.naturalist.library;

                                import com.naturalist.ddd.NamedValues;

                                class C { String slug(ConceptName name) { return NamedValues.value(name); } }
                                """)));
    }

    @Test
    void leavesValueOnOtherTypesAlone() {
        rewriteRun(srcMainJava(java(
                """
                        package com.naturalist.library;
                        class C {
                            record Box(String value) { }
                            String read(Box b) { return b.value(); }
                        }
                        """)));
    }
}
