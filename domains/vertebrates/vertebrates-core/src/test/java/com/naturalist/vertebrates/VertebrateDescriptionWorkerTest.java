package com.naturalist.vertebrates;

import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.events.DomainEvents;
import com.naturalist.fieldnotes.Description;
import com.naturalist.textgeneration.TextGenerationServiceMock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** The worker describes the ranks a request names. */
class VertebrateDescriptionWorkerTest {

    private static final VertebrateOrderName ORDER = VertebrateOrderName.of("squamata");

    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Test
    void anEvent_describesItsRanks() {
        VertebrateOrder order = nte.get(VertebrateQuery.class).orders().getByName(ORDER).orElseThrow();
        nte.get(VertebrateCommand.class).orders().update(order.withDescription(Description.PLACEHOLDER));
        nte.get(VertebrateDescriptionWorker.class);

        nte.get(DomainEvents.class).request(VertebrateRanksToDescribe.of(Set.of(ORDER)));

        Description stored = nte.get(VertebrateQuery.class).orders().getByName(ORDER).orElseThrow().description();
        assertThat(stored.preschool()).isEqualTo(TextGenerationServiceMock.written("Squamata", "descriptionPreschool"));
    }
}
