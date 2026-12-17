package com.naturalist.plants;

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
class PlantDescriptionWorkerTest {

    private static final PlantOrderName ORDER = PlantOrderName.of("lamiales");

    private static final String WRITTEN = """
            {"descriptionPreschool": "A mint.", "descriptionElementary": "e",
             "descriptionSecondary": "s", "descriptionUniversity": "u", "features": []}
            """;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void anEvent_describesItsRanks() {
        TextGenerationService writing = (tool, system, user) -> new ToolResult("describe_taxon", WRITTEN);
        nte.context(PlantsTestContextInternal.class).fake(TextGenerationService.class, writing);
        PlantOrder order = nte.get(PlantQuery.class).orders().getByName(ORDER).orElseThrow();
        nte.get(PlantCommand.class).orders().update(order.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        nte.get(PlantDescriptionWorker.class);

        nte.get(DomainEvents.class).publish(PlantRanksToDescribe.of(Set.of(ORDER)));

        Description stored = nte.get(PlantQuery.class).orders().getByName(ORDER).orElseThrow().description();
        assertThat(stored.preschool()).isEqualTo("A mint.");
    }
}
