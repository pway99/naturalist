package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.library.LibraryCommand;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.VisionService;

import java.util.List;

/**
 * The test context of {@code com.naturalist.identification}. The graph builds the package's {@code @DomainService}
 * implementations by reflection; the language model, EOL, the library and usage come from their own test contexts.
 *
 * <p>{@link IdentificationCommand} alone is built here: the graph cannot resolve its list of receivers, which the
 * organism domains implement, so a test hands them over ({@link #receivers}) before the first {@code get} of the
 * command. The image store and the resilience facade stay the test's own choice ({@code @Fake}).
 */
public class IdentificationTestContextInternal extends TestContext {

    private static final Observer observer = Observer.forClass(IdentificationTestContextInternal.class);

    private List<IdentificationReceiver<?>> receivers = List.of();

    public IdentificationTestContextInternal() {
    }

    @Override
    protected void provisions(Provisions p) {
        p.provide(IdentificationCommand.class, g -> {
            observer.state("provisions", i -> i
                    .isFalse(receivers.isEmpty(), "noReceivers"))
                    .throwWhenInvalid();
            return new IdentificationCommandImpl(g.get(Resilience.class), g.get(IdentificationBudget.class),
                    g.get(VisionService.class), g.get(EolHierarchyQuery.class), g.get(ImageStore.class), receivers,
                    g.get(LibraryCommand.class));
        });
    }

    /** The receivers {@link IdentificationCommand} routes to; hand them over before the first {@code get} of it. */
    void receivers(List<IdentificationReceiver<?>> chosen) {
        observer.arguments("receivers", i -> i
                .notNull(chosen, "chosen")
                .noNullElements(chosen, "chosen"))
                .throwWhenInvalid();
        receivers = List.copyOf(chosen);
    }
}
