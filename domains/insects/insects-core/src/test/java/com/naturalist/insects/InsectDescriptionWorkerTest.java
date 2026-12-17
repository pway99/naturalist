package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.events.DomainEvents;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.textgeneration.TextGenerationService;
import com.naturalist.vision.ToolResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The worker describes the ranks an event names, when it is published. */
class InsectDescriptionWorkerTest {

    private static final InsectFamilyName FAMILY = TestInsectsIdentifiers.InsectFamily.Apidae.name;

    private static final String WRITTEN = """
            {"descriptionPreschool": "A bee.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": ["buzzes"]}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void anEvent_describesItsRanks() {
        TextGenerationService writing = (tool, system, user) -> new ToolResult("describe_taxon", WRITTEN);
        nte.context(InsectsTestContextInternal.class).fake(TextGenerationService.class, writing);
        InsectFamilyInfo family = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow();
        nte.get(InsectCommand.class).families().update(family.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        nte.get(InsectDescriptionWorker.class);

        nte.get(DomainEvents.class).publish(InsectRanksToDescribe.of(Set.of(FAMILY)));

        Description stored = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow().description();
        assertThat(stored.preschool()).isEqualTo("A bee.");
    }
}
