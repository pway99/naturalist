package com.naturalist.rewrite;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcMainJava;

class NoProxiedBaseOverrideTest implements RewriteTest {

    private static final String TRANSACTION = """
            package com.naturalist.data;
            public abstract class Transaction<A> {
                public void execute(A aggregate) { doExecute(aggregate); }
                protected abstract void doExecute(A aggregate);
            }
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new NoProxiedBaseOverride());
    }

    @Test
    void flagsASubclassOverridingExecute() {
        rewriteRun(
                java(TRANSACTION),
                srcMainJava(java(
                        """
                                package com.naturalist.insects;
                                import com.naturalist.data.Transaction;
                                class T extends Transaction<String> {
                                    @Override
                                    public void execute(String a) { }
                                    @Override
                                    protected void doExecute(String a) { }
                                }
                                """,
                        """
                                package com.naturalist.insects;
                                import com.naturalist.data.Transaction;
                                class T extends Transaction<String> {
                                    /*~~(%s)~~>*/@Override
                                    public void execute(String a) { }
                                    @Override
                                    protected void doExecute(String a) { }
                                }
                                """.formatted(NoProxiedBaseOverride.MESSAGE))));
    }

    @Test
    void allowsTheHookAlone() {
        rewriteRun(
                java(TRANSACTION),
                srcMainJava(java(
                        """
                                package com.naturalist.insects;
                                import com.naturalist.data.Transaction;
                                class T extends Transaction<String> {
                                    @Override
                                    protected void doExecute(String a) { }
                                }
                                """)));
    }

    @Test
    void allowsAnUnrelatedExecute() {
        rewriteRun(srcMainJava(java(
                """
                        package com.naturalist.insects;
                        class Runner { public void execute(String a) { } }
                        """)));
    }
}
