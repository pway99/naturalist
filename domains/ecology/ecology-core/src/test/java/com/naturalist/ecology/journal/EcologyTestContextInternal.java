package com.naturalist.ecology.journal;

import com.naturalist.events.DomainEvents;
import com.naturalist.identification.IdentificationCommand;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;

import java.time.Clock;

/**
 * The test context of {@code com.naturalist.ecology.journal}. The graph builds {@link EcologyJournalQueryImpl}, the
 * {@code Ecology*QueryImpl} and {@code Ecology*CommandImpl} classes (all {@code @DomainService}, as production wires
 * them) and the four {@code Ecology*RepositoryMock} by reflection. It provides the one outside-world port the journal
 * reaches that a test does not always hand over: the {@link IdentificationCommand}, an unscripted
 * {@link EcologyScriptedIdentificationCommand} a test scripts by getting that class, unless the test fakes its own; the
 * {@link Clock}, the UTC system clock;
 * and the {@link DomainEvents}, delivered on the publishing thread, which a test that reads what was published fakes
 * with its own. {@link EcologySharedPhotoReceivers} takes
 * the list of {@link SharedPhotoReceiver}s the app gathers from its organism domains, which reflection cannot build;
 * here they are an {@link EcologyRecordingSharedPhotoReceivers}, which a test reads through {@code @Wired}.
 */
public class EcologyTestContextInternal extends TestContext {
    public EcologyTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(EcologyScriptedIdentificationCommand.class, graph -> new EcologyScriptedIdentificationCommand());
        p.provide(IdentificationCommand.class, graph -> graph.get(EcologyScriptedIdentificationCommand.class));
        p.provide(Clock.class, graph -> Clock.systemUTC());
        p.provide(DomainEvents.class, graph -> DomainEvents.immediate());
        p.provide(EcologyRecordingSharedPhotoReceivers.class, graph -> new EcologyRecordingSharedPhotoReceivers());
        p.provide(EcologySharedPhotoReceivers.class, graph -> new EcologySharedPhotoReceivers(
                graph.get(EcologyRecordingSharedPhotoReceivers.class).receivers()));
    }
}
