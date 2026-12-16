package com.naturalist.ecology.journal;

import com.naturalist.identification.IdentificationCommand;
import com.naturalist.photos.PhotoCommand;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

/**
 * The test context of {@code com.naturalist.ecology.journal}. The graph builds {@link EcologyJournalQueryImpl}, the
 * {@code Ecology*QueryImpl} and {@code Ecology*CommandImpl} classes (all {@code @DomainService}, as production wires
 * them) and the four {@code Ecology*RepositoryMock} by reflection. It provides the one outside-world port the journal
 * reaches that a test does not always hand over: the {@link IdentificationCommand}, an unscripted
 * {@link EcologyScriptedIdentificationCommand} unless the test fakes its own. The {@link PhotoReviewCommand} takes the
 * list of {@link SharedPhotoReceiver}s the app gathers from its organism domains, which reflection cannot build; here
 * they are an {@link EcologyRecordingSharedPhotoReceivers}, which a test reads through {@code @Wired}.
 */
public class EcologyTestContextInternal extends TestContext {
    public EcologyTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(IdentificationCommand.class, graph -> new EcologyScriptedIdentificationCommand());
        p.provide(EcologyRecordingSharedPhotoReceivers.class, graph -> new EcologyRecordingSharedPhotoReceivers());
        p.provide(PhotoReviewCommand.class, graph -> new EcologyPhotoReviewCommandImpl(
                graph.get(JournalRepository.SightingRepository.class),
                graph.get(JournalRepository.SightingPhotoRepository.class),
                graph.get(PhotoCommand.class),
                graph.get(EcologyRecordingSharedPhotoReceivers.class).receivers()));
    }
}
