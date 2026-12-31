package com.naturalist.clues;

import com.naturalist.catalog.GraphFocus;
import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

/** The facade builds on the classpath its users get, where every domain the clues are drawn from has its context. */
class CluesTestContextTest {

    @RegisterExtension
    final NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void clueQuery_answersOverTheTestCatalogue() {
        Clues clues = CluesTestContext.create(nte).clueQuery().around(GraphFocus.of("insects/battus-philenor"));

        assertThat(clues.complete()).isTrue();
        assertThat(clues.clues()).hasSize(3);
    }
}
