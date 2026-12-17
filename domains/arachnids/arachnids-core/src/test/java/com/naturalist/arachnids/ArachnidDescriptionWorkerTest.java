package com.naturalist.arachnids;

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
class ArachnidDescriptionWorkerTest {

    private static final ArachnidOrderName ORDER = ArachnidOrderName.of("araneae");

    private static final String WRITTEN = """
            {"descriptionPreschool": "A spider.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": []}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void anEvent_describesItsRanks() {
        TextGenerationService writing = (tool, system, user) -> new ToolResult("describe_taxon", WRITTEN);
        nte.context(ArachnidsTestContextInternal.class).fake(TextGenerationService.class, writing);
        ArachnidOrder order = nte.get(ArachnidQuery.class).orders().getByName(ORDER).orElseThrow();
        nte.get(ArachnidCommand.class).orders().update(order.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        nte.get(ArachnidDescriptionWorker.class);

        nte.get(DomainEvents.class).publish(ArachnidRanksToDescribe.of(Set.of(ORDER)));

        Description stored = nte.get(ArachnidQuery.class).orders().getByName(ORDER).orElseThrow().description();
        assertThat(stored.preschool()).isEqualTo("A spider.");
    }
}
