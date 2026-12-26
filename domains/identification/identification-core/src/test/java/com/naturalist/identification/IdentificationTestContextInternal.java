package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.library.LibraryCommand;
import com.naturalist.observability.Observer;
import com.naturalist.observation.ImageStore;
import com.naturalist.photos.PhotoQuery;
import com.naturalist.resilience.Resilience;
import com.naturalist.test.context.Provisions;
import com.naturalist.test.context.TestContext;
import com.naturalist.usage.IdentificationBudget;
import com.naturalist.vision.VisionService;

import java.time.Clock;
import java.util.List;

/**
 * The test context of {@code com.naturalist.identification}. The graph builds the package's {@code @DomainService}
 * implementations by reflection; the language model, EOL, the library, usage and photos come from their own test
 * contexts.
 *
 * <p>{@link IdentificationCommand}, {@link RankPhotoCommand} and {@link RankPhotoQuery} are built here: the graph
 * cannot resolve their lists of receivers and keepers, which the organism domains implement, so a test hands them over
 * ({@link #receivers}, {@link #keepers}) before the first {@code get}. Without receivers every page of a
 * {@link RankPhotoCommand} is refused as {@code NO_RECEIVER}. The image store, the resilience facade and the clock
 * stay the test's own choice ({@code @Fake}).
 */
public class IdentificationTestContextInternal extends TestContext {

    private static final Observer observer = Observer.forClass(IdentificationTestContextInternal.class);

    private List<IdentificationReceiver<?>> receivers = List.of();
    private List<RankPhotoKeeper<?>> keepers = List.of();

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
        p.provide(RankPhotoCommand.class, g -> new RankPhotoCommandImpl(g.get(EolHierarchyQuery.class), receivers,
                g.get(LibraryCommand.class), handedKeepers(), g.get(PhotoQuery.class), g.get(Clock.class)));
        p.provide(RankPhotoQuery.class, g -> new RankPhotoQueryImpl(handedKeepers(), g.get(PhotoQuery.class)));
    }

    private List<RankPhotoKeeper<?>> handedKeepers() {
        observer.state("handedKeepers", i -> i
                .isFalse(keepers.isEmpty(), "noKeepers"))
                .throwWhenInvalid();
        return keepers;
    }

    /** The receivers {@link IdentificationCommand} routes to; hand them over before the first {@code get} of it. */
    void receivers(List<IdentificationReceiver<?>> chosen) {
        observer.arguments("receivers", i -> i
                .notNull(chosen, "chosen")
                .noNullElements(chosen, "chosen"))
                .throwWhenInvalid();
        receivers = List.copyOf(chosen);
    }

    /** The keepers {@link RankPhotoCommand} and {@link RankPhotoQuery} use; hand them over before either is got. */
    void keepers(List<RankPhotoKeeper<?>> chosen) {
        observer.arguments("keepers", i -> i
                .notNull(chosen, "chosen")
                .noNullElements(chosen, "chosen"))
                .throwWhenInvalid();
        keepers = List.copyOf(chosen);
    }
}
