package com.naturalist.insects;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.events.DomainEvents;
import com.naturalist.fieldnotes.Description;
import com.naturalist.identification.RankDescriptionWriter;
import com.naturalist.textgeneration.TextGenerationServiceMock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The worker describes the ranks an event names, when it is published. */
class InsectDescriptionWorkerTest {

    private static final InsectFamilyName FAMILY = TestInsectsIdentifiers.InsectFamily.Apidae.name;

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void anEvent_describesItsRanks() {
        InsectFamilyInfo family = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow();
        nte.get(InsectCommand.class).families().update(family.withDescription(RankDescriptionWriter.FALLBACK_DESCRIPTION));
        nte.get(InsectDescriptionWorker.class);

        nte.get(DomainEvents.class).publish(InsectRanksToDescribe.of(Set.of(FAMILY)));

        Description stored = nte.get(InsectQuery.class).families().getByName(FAMILY).orElseThrow().description();
        assertThat(stored.preschool()).isEqualTo(TextGenerationServiceMock.written("Bee Family", "descriptionPreschool"));
    }
}
