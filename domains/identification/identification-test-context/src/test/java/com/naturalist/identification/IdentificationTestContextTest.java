package com.naturalist.identification;

import com.naturalist.data.NaturalistTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import static org.assertj.core.api.Assertions.assertThat;

class IdentificationTestContextTest {

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void rankDescriptionWriter_writesOverTheSharedLanguageModelMock() {
        RankDescription described = IdentificationTestContext.create(nte).rankDescriptionWriter()
                .describe("Quercus", "botanist", null, null);

        assertThat(described.fallback()).isFalse();
        assertThat(described.description().preschool()).contains("Quercus");
    }
}
