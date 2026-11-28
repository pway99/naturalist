package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;

class NoUuidParseInDboTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new NoUuidParseInDbo());
    }

    @Test
    void flagsUuidFromStringInADbo() {
        rewriteRun(srcMainJava(java(
                """
                        package com.naturalist.garden;
                        import java.util.UUID;
                        final class PlantingDbo { String id; UUID read() { return UUID.fromString(id); } }
                        """,
                """
                        package com.naturalist.garden;
                        import java.util.UUID;
                        final class PlantingDbo { String id; UUID read() { return /*~~(%s)~~>*/UUID.fromString(id); } }
                        """.formatted(NoUuidParseInDbo.MESSAGE))));
    }

    @Test
    void allowsUuidFromStringOutsideADbo() {
        rewriteRun(srcMainJava(java(
                """
                        package com.naturalist.garden;
                        import java.util.UUID;
                        final class Parser { UUID read(String id) { return UUID.fromString(id); } }
                        """)));
    }
}
