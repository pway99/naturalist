package com.naturalist.identification;

import com.naturalist.authority.eol.hierarchy.EolHierarchyQuery;
import com.naturalist.catalog.EntityRef;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.LibraryCommand;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.Photo;
import com.naturalist.photos.PhotoId;
import com.naturalist.photos.PhotoQuery;
import org.jspecify.annotations.Nullable;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Moves a catalogue photo: look up the target without writing, find the photo, check who asks, land on the target
 * (creating an EOL page's rank when the catalogue lacks it), keep the photo there, then remove it from the old rank.
 * Every refusal but one comes before the first write, so a refused move creates no rank and cites nothing. The
 * exception is a page that lands on the old rank though its receiver did not hold it ({@code landedOnAnotherRank}):
 * the receiver has committed and the links are cited by then, and the photo stays where it is.
 *
 * <p>There is no transaction around the steps: each keeper runs its own. Keep comes before remove, so a failure
 * between them leaves the photo on both ranks and the same call finishes the move.
 *
 * <p>The ranks are read once, before anything is written, and what is removed is what that read found. Keep alone
 * reads the target again, because creating a rank waits on a model call and the same move may have been sent twice.
 *
 * <p>Creating a rank is charged to nobody: only a photo no naturalist owns opens this path, and naturalists cannot add
 * those, so it gives nobody a free model call.
 */
@DomainService
class RankPhotoCommandImpl implements RankPhotoCommand {

    private static final Observer observer = Observer.forClass(RankPhotoCommandImpl.class);

    private final PageCataloguer cataloguer;
    private final List<RankPhotoKeeper<?>> keepers;
    private final PhotoQuery photoQuery;
    private final Clock clock;

    RankPhotoCommandImpl(EolHierarchyQuery eol, List<IdentificationReceiver<?>> receivers,
                         LibraryCommand libraryCommand, List<RankPhotoKeeper<?>> keepers, PhotoQuery photoQuery,
                         Clock clock) {
        this.cataloguer = new PageCataloguer(eol, receivers, libraryCommand);
        this.keepers = List.copyOf(keepers);
        this.photoQuery = photoQuery;
        this.clock = clock;
    }

    /**
     * Where the photo goes.
     *
     * @param keeper  the keeper of the target's domain
     * @param held    the rank the catalogue holds, or null when the page's rank is still to be created
     * @param landing the EOL page ready to land on, or null when an organism was chosen
     */
    private record Target(RankPhotoKeeper<?> keeper, @Nullable EntityRef held,
                          PageCataloguer.@Nullable Landing landing) {
    }

    /**
     * What the one look at the ranks found.
     *
     * @param oldKeeper the keeper of the old rank's domain
     * @param onOldRank the photo on the old rank, unreadable rows included, or null when it is not there
     * @param photo     the photo as found on the old rank, else on the target; null when neither answers it
     */
    private record Search<P>(RankPhotoKeeper<P> oldKeeper, @Nullable FoundRankPhoto<P> onOldRank,
                             @Nullable RankPhoto photo) {

        boolean readableOnOldRank() {
            return photoOf(onOldRank) != null;
        }

        void takeOffOldRank() {
            if (onOldRank != null) {
                oldKeeper.remove(onOldRank);
            }
        }
    }

    @Override
    public EntityRef reidentify(RankPhotoMover mover, EntityRef from, PhotoId photo, RankPhotoTarget to,
                                Function<RankPhoto, @Nullable SightedAs> seenAs) {
        MethodObserver methodObserver = observer.forMethod("reidentify");
        methodObserver.arguments(i -> i
                .valueObject(mover, "mover")
                .valueObject(from, "from")
                .entityId(photo, "photo")
                .valueObject(to, "to")
                .notNull(seenAs, "seenAs"))
                .throwWhenInvalid();

        // TARGET -- looked up, never written
        Target target = target(methodObserver, to);
        methodObserver.state(s -> s
                .isFalse(sameRank(from, target.held()), "targetIsAnotherRank"))
                .throwWhenInvalid(() -> new RankPhotoRefused(RankPhotoRefused.Reason.SAME_RANK));

        // FIND -- on the old rank, else on the target, where a move already made put it
        Optional<RankPhotoKeeper<?>> fromKeeper = KeeperRouting.route(from.domain(), keepers);
        methodObserver.state(s -> s
                .isPresent(fromKeeper, "fromDomainKept"))
                .throwWhenInvalid(RankPhotoCommandImpl::notFound);
        Search<?> search = search(fromKeeper.orElseThrow(), from, photo, target);
        methodObserver.state(s -> s
                .isTrue(search.photo() != null, "photoOnEitherRank"))
                .throwWhenInvalid(RankPhotoCommandImpl::notFound);
        RankPhoto found = search.photo();
        methodObserver.state(s -> s
                .readModel(found, "found")
                .readModelOrNull(search.onOldRank(), "onOldRank"))
                .throwWhenInvalid();

        // PERMISSION -- before anything is written, whichever copy was found
        requirePermission(methodObserver, mover, found);

        // ALREADY MOVED -- the old rank is cleared all the same: it may still have a row that cannot be read
        if (!search.readableOnOldRank()) {
            search.takeOffOldRank();
            return target.held();
        }

        // SIGHTING -- what the caller says of the photo as found, asked once and before a rank is created
        SightedAs as = seenAs.apply(found);
        methodObserver.state(s -> s
                .valueObjectOrNull(as, "as")
                .isTrue(as == null || found.sighted() != null, "sightedAsGiven"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .isTrue(as != null || found.sighted() == null, "dayGiven"))
                .throwWhenInvalid(() -> new RankPhotoRefused(RankPhotoRefused.Reason.DAY_MISSING));
        methodObserver.state(s -> s
                .whenNotNull(as, c -> c.isFalse(as.observedOn().isAfter(clock.instant()), "observedByNow")))
                .throwWhenInvalid(() -> new RankPhotoRefused(RankPhotoRefused.Reason.DAY_TO_COME));

        // LAND, KEEP, REMOVE
        EntityRef subject = land(methodObserver, mover, from, to, target);
        RankPhoto moved = new RankPhoto(subject, photo, found.dateAdded(), sighted(found, as));
        methodObserver.state(s -> s
                .readModel(moved, "moved"))
                .throwWhenInvalid();
        target.keeper().keep(moved);
        search.takeOffOldRank();
        return subject;
    }

    /**
     * Looks for the photo on the old rank and on the one the target holds. One domain is read once, for both; another
     * domain's target is read only when the old rank does not answer the photo.
     */
    private static <P> Search<P> search(RankPhotoKeeper<P> oldKeeper, EntityRef from, PhotoId photo, Target target) {
        @Nullable EntityRef held = target.held();
        boolean oneDomain = held != null && sameDomain(from, held);
        List<FoundRankPhoto<P>> found = oldKeeper.find(oneDomain ? Set.of(from, held) : Set.of(from), photo);
        @Nullable FoundRankPhoto<P> onOldRank = on(from, found);
        @Nullable RankPhoto photoFound = photoOf(onOldRank);
        if (photoFound == null && held != null) {
            photoFound = oneDomain ? photoOf(on(held, found)) : photoOn(target.keeper(), held, photo);
        }
        return new Search<>(oldKeeper, onOldRank, photoFound);
    }

    private static <P> @Nullable RankPhoto photoOn(RankPhotoKeeper<P> keeper, EntityRef rank, PhotoId photo) {
        return photoOf(on(rank, keeper.find(Set.of(rank), photo)));
    }

    private static <P> @Nullable FoundRankPhoto<P> on(EntityRef rank, List<FoundRankPhoto<P>> found) {
        return found.stream()
                .filter(candidate -> sameRank(rank, candidate.subject()))
                .findFirst()
                .orElse(null);
    }

    private static @Nullable RankPhoto photoOf(@Nullable FoundRankPhoto<?> found) {
        return found == null ? null : found.photo();
    }

    /** The target's keeper, and the rank the catalogue holds for it; refuses an organism it does not hold. */
    private Target target(MethodObserver methodObserver, RankPhotoTarget to) {
        return switch (to) {
            case RankPhotoTarget.Organism organism -> {
                Optional<RankPhotoKeeper<?>> keeper = KeeperRouting.route(organism.ref().domain(), keepers);
                methodObserver.state(s -> s
                        .isPresent(keeper, "targetDomainKept"))
                        .throwWhenInvalid(RankPhotoCommandImpl::notCatalogued);
                boolean catalogued = keeper.orElseThrow().holds(organism.ref());
                methodObserver.state(s -> s
                        .isTrue(catalogued, "targetCatalogued"))
                        .throwWhenInvalid(RankPhotoCommandImpl::notCatalogued);
                yield new Target(keeper.orElseThrow(), organism.ref(), null);
            }
            case RankPhotoTarget.Page page -> {
                PageCataloguer.Landing landing = cataloguer.find(page.links());
                // A receiver without a keeper is a wiring defect, found before it costs a rank
                Optional<RankPhotoKeeper<?>> keeper = KeeperRouting.route(landing.receiver().domain(), keepers);
                methodObserver.state(s -> s
                        .isPresent(keeper, "receiverHasKeeper"))
                        .throwWhenInvalid();
                yield new Target(keeper.orElseThrow(), landing.held(), landing);
            }
        };
    }

    /** Refuses, as not found, a photo that is not stored or not a catalogue photo, and a mover who may not move it. */
    private void requirePermission(MethodObserver methodObserver, RankPhotoMover mover, RankPhoto found) {
        Optional<Photo> photo = photoQuery.byId(found.photo());
        methodObserver.state(s -> s
                .isPresent(photo, "photoStored"))
                .throwWhenInvalid(RankPhotoCommandImpl::notFound);
        Photo stored = photo.orElseThrow();
        methodObserver.state(s -> s
                .namedEntity(stored, "stored"))
                .throwWhenInvalid(RankPhotoCommandImpl::notFound);
        methodObserver.state(s -> s
                .isTrue(RankPhotoPermission.isCataloguePhoto(stored), "cataloguePhoto")
                .isTrue(RankPhotoPermission.allows(mover, stored, found.addedBy()), "mayMove"))
                .throwWhenInvalid(RankPhotoCommandImpl::notFound);
    }

    /**
     * The rank the photo goes on: the chosen organism, or the page's, created when none is held, its links cited. A
     * receiver may land a page it did not hold on the old rank itself; keeping the photo there and then removing it
     * would lose it, so that is refused as the same rank.
     */
    private EntityRef land(MethodObserver methodObserver, RankPhotoMover mover, EntityRef from, RankPhotoTarget to,
                           Target target) {
        if (!(to instanceof RankPhotoTarget.Page page)) {
            return target.held();
        }
        EntityRef landed = cataloguer.land(target.landing(), page.links(), mover.naturalist(), () -> {
        });
        methodObserver.state(s -> s
                .valueObject(landed, "landed"))
                .throwWhenInvalid();
        methodObserver.state(s -> s
                .isFalse(sameRank(from, landed), "landedOnAnotherRank"))
                .throwWhenInvalid(() -> new RankPhotoRefused(RankPhotoRefused.Reason.SAME_RANK));
        return landed;
    }

    /** The moved photo's sighting: the same observer, and the rest as given; null when the photo has none. */
    private static RankPhoto.@Nullable Sighted sighted(RankPhoto found, @Nullable SightedAs as) {
        return as == null ? null
                : new RankPhoto.Sighted(found.addedBy(), as.observedOn(), as.location(), as.notes());
    }

    private static boolean sameRank(EntityRef rank, @Nullable EntityRef other) {
        return other != null && sameDomain(rank, other) && rank.name().equals(other.name());
    }

    private static boolean sameDomain(EntityRef rank, EntityRef other) {
        return rank.domain().value().equals(other.domain().value());
    }

    private static RankPhotoRefused notFound() {
        return new RankPhotoRefused(RankPhotoRefused.Reason.NOT_FOUND);
    }

    private static RankPhotoRefused notCatalogued() {
        return new RankPhotoRefused(RankPhotoRefused.Reason.NOT_CATALOGUED);
    }
}
