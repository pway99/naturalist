package com.naturalist.identification;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The one stand-in for {@link RankPhotoKeeper}, in memory and one per organism domain, for this module's tests and,
 * through {@code IdentificationTestContext}, for other modules'. The organism domains implement the port and
 * identification must not depend on them.
 *
 * <p>It holds the ranks a test catalogues ({@link #catalogue}, {@link #place}) and keeps the port's promises: a photo
 * already on a rank is left as it is, one that is not there is left alone, and a rank of another domain is refused.
 * Nothing else is staged but a failing keep or remove ({@link #failNextKeep}, {@link #failNextRemove}).
 */
public final class RankPhotoKeeperMock implements RankPhotoKeeper<RankPhoto> {

    private static final Observer observer = Observer.forClass(RankPhotoKeeperMock.class);

    private record Domain(String value) implements DomainId {
    }

    private final DomainId domain;
    private final Map<EntityName, List<RankPhoto>> ranks = new LinkedHashMap<>();
    private final List<RankPhoto> kept = new ArrayList<>();
    private final List<PhotoId> removed = new ArrayList<>();
    private final Set<RankPhoto> unreadable = new HashSet<>();
    private @Nullable RuntimeException keepFailure;
    private @Nullable RuntimeException removeFailure;

    private RankPhotoKeeperMock(String slug) {
        this.domain = new Domain(slug);
    }

    public static RankPhotoKeeperMock insects() {
        return new RankPhotoKeeperMock("insects");
    }

    public static RankPhotoKeeperMock arachnids() {
        return new RankPhotoKeeperMock("arachnids");
    }

    public static RankPhotoKeeperMock plants() {
        return new RankPhotoKeeperMock("plants");
    }

    public static RankPhotoKeeperMock vertebrates() {
        return new RankPhotoKeeperMock("vertebrates");
    }

    /** Catalogues {@code rank}, without photos when it is new. */
    public RankPhotoKeeperMock catalogue(EntityRef rank) {
        observer.arguments("catalogue", i -> i
                .valueObject(rank, "rank")
                .whenNotNull(rank, c -> c.isTrue(isOwn(rank), "ownDomain")))
                .throwWhenInvalid();
        ranks.computeIfAbsent(rank.name(), name -> new ArrayList<>());
        return this;
    }

    /** Catalogues the photo's rank and puts the photo on it, as if before the test: {@link #kept} does not list it. */
    public RankPhotoKeeperMock place(RankPhoto photo) {
        observer.arguments("place", i -> i
                .readModel(photo, "photo"))
                .throwWhenInvalid();
        catalogue(photo.subject());
        ranks.get(photo.subject().name()).add(photo);
        return this;
    }

    /** As {@link #place}, but a row of the photo cannot be read: it is found without its {@link RankPhoto}. */
    public RankPhotoKeeperMock placeUnreadable(RankPhoto photo) {
        place(photo);
        unreadable.add(photo);
        return this;
    }

    /** Holds no rank and no photo again, and forgets what it was handed, for a mock that several tests share. */
    void forget() {
        ranks.clear();
        kept.clear();
        removed.clear();
        unreadable.clear();
        keepFailure = null;
        removeFailure = null;
    }

    /** Throws {@code failure} from the next {@link #keep}, which then keeps nothing; the one after works. */
    public RankPhotoKeeperMock failNextKeep(RuntimeException failure) {
        observer.arguments("failNextKeep", i -> i
                .notNull(failure, "failure"))
                .throwWhenInvalid();
        keepFailure = failure;
        return this;
    }

    /** Throws {@code failure} from the next {@link #remove}, which then takes nothing off; the one after works. */
    public RankPhotoKeeperMock failNextRemove(RuntimeException failure) {
        observer.arguments("failNextRemove", i -> i
                .notNull(failure, "failure"))
                .throwWhenInvalid();
        removeFailure = failure;
        return this;
    }

    /** The photos on {@code rank}, oldest first; empty when it is not catalogued. */
    public List<RankPhoto> photosOn(EntityRef rank) {
        observer.arguments("photosOn", i -> i
                .valueObject(rank, "rank"))
                .throwWhenInvalid();
        return List.copyOf(ranks.getOrDefault(rank.name(), List.of()));
    }

    /** Every photo {@link #keep} was handed, oldest first, those already on their rank and failures included. */
    public List<RankPhoto> kept() {
        return List.copyOf(kept);
    }

    /** Every photo {@link #remove} was asked to take off, oldest first, those not there and failures included. */
    public List<PhotoId> removed() {
        return List.copyOf(removed);
    }

    @Override
    public DomainId domain() {
        return domain;
    }

    @Override
    public boolean holds(EntityRef rank) {
        observer.arguments("holds", i -> i
                .valueObject(rank, "rank")
                .whenNotNull(rank, c -> c.isTrue(isOwn(rank), "ownDomain")))
                .throwWhenInvalid();
        return ranks.containsKey(rank.name());
    }

    @Override
    public List<FoundRankPhoto<RankPhoto>> find(Set<EntityRef> subjects, PhotoId photo) {
        observer.arguments("find", i -> i
                .observableCollection(subjects, "subjects")
                .whenNotNull(subjects, c -> c.isTrue(subjects.stream().allMatch(this::isOwn), "ownDomain"))
                .entityId(photo, "photo"))
                .throwWhenInvalid();
        return subjects.stream()
                .flatMap(subject -> photosOn(subject).stream())
                .filter(onRank -> onRank.photo().equals(photo))
                .map(onRank -> new FoundRankPhoto<>(onRank.subject(), unreadable.contains(onRank) ? null : onRank, onRank))
                .toList();
    }

    @Override
    public void keep(RankPhoto photo) {
        MethodObserver methodObserver = observer.forMethod("keep");
        methodObserver.arguments(i -> i
                .readModel(photo, "photo")
                .whenNotNull(photo, c -> c.isTrue(isOwn(photo.subject()), "ownDomain")))
                .throwWhenInvalid();
        kept.add(photo);
        RuntimeException failure = keepFailure;
        keepFailure = null;
        methodObserver.state(s -> s
                .isTrue(failure == null, "working"))
                .throwWhenInvalid(() -> failure);
        methodObserver.state(s -> s
                .isTrue(ranks.containsKey(photo.subject().name()), "subjectCatalogued"))
                .throwWhenInvalid();
        if (find(Set.of(photo.subject()), photo.photo()).isEmpty()) {
            ranks.get(photo.subject().name()).add(photo);
        }
    }

    @Override
    public void remove(FoundRankPhoto<RankPhoto> found) {
        MethodObserver methodObserver = observer.forMethod("remove");
        methodObserver.arguments(i -> i
                .readModel(found, "found")
                .whenNotNull(found, c -> c.isTrue(isOwn(found.subject()), "ownDomain")))
                .throwWhenInvalid();
        removed.add(found.rows().photo());
        RuntimeException failure = removeFailure;
        removeFailure = null;
        methodObserver.state(s -> s
                .isTrue(failure == null, "working"))
                .throwWhenInvalid(() -> failure);
        ranks.getOrDefault(found.subject().name(), new ArrayList<>()).remove(found.rows());
    }

    private boolean isOwn(@Nullable EntityRef rank) {
        return rank != null && rank.domain() != null && domain.value().equals(rank.domain().value());
    }
}
