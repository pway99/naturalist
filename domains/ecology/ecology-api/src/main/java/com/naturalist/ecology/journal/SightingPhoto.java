package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Entity;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * A photo attached to a sighting. The photo itself is stored once, in the photos domain, under {@code photo}, and
 * served at {@code /photos/{id}} to its owner alone. {@code shows} are the participants of its sighting it shows; that
 * they are participants is the photo command's check. {@code share} is the photo's request to appear on the public page
 * of one organism it shows ({@code shareSubjectShown}), null while the photo is private.
 */
public record SightingPhoto(
        SightingPhotoId id,
        SightingId sightingId,
        Instant dateAdded,
        PhotoId photo,
        List<EntityRef> shows,
        @Nullable PhotoShare share
) implements Entity<SightingPhotoId> {

    private static final Observer observer = Observer.forClass(SightingPhoto.class);

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(sightingId, "sightingId")
                .notNull(dateAdded, "dateAdded")
                .entityId(photo, "photo")
                .valueObjectCollection(shows, "shows")
                .isTrue(showsDistinct(), "showsDistinct")
                .valueObjectOrNull(share, "share")
                .isTrue(shareSubjectShown(), "shareSubjectShown");
    }

    /** A copy of this photo showing {@code shows}. */
    public SightingPhoto withShows(List<EntityRef> shows) {
        return new SightingPhoto(id, sightingId, dateAdded, photo, shows, share);
    }

    /** A copy of this photo carrying {@code share}; null makes it private again. */
    public SightingPhoto withShare(@Nullable PhotoShare share) {
        return new SightingPhoto(id, sightingId, dateAdded, photo, shows, share);
    }

    /**
     * A copy of this photo showing {@code shows}, for a retag or a correction's pruning: a returned share whose subject
     * it no longer shows is cleared. A share under review or shared is kept as it is, so dropping its subject leaves the
     * copy invalid ({@code shareSubjectShown}); a caller checks {@link #keepsShareSubject} first.
     */
    public SightingPhoto retag(List<EntityRef> shows) {
        observer.arguments("retag", i -> i
                .valueObjectCollection(shows, "shows"))
                .throwWhenInvalid();
        boolean cleared = share != null && !share.holdsSubject() && !showsShareSubject(shows);
        return new SightingPhoto(id, sightingId, dateAdded, photo, shows, cleared ? null : share);
    }

    /** Whether showing {@code shows} keeps the subject of a share under review or shared (true when there is none). */
    public boolean keepsShareSubject(List<EntityRef> shows) {
        observer.arguments("keepsShareSubject", i -> i
                .valueObjectCollection(shows, "shows"))
                .throwWhenInvalid();
        return share == null || !share.holdsSubject() || share.subject() == null || showsShareSubject(shows);
    }

    /** Holds vacuously when a part is missing: a share without a subject is reported by the share's own rules. */
    private boolean shareSubjectShown() {
        return share == null || share.subject() == null || shows == null || shows.contains(share.subject());
    }

    private boolean showsShareSubject(List<EntityRef> shows) {
        return share.subject() != null && shows.contains(share.subject());
    }

    private boolean showsDistinct() {
        if (shows == null) {
            return true;
        }
        Set<EntityRef> seen = new HashSet<>();
        for (EntityRef subject : shows) {
            if (subject != null && !seen.add(subject)) {
                return false;
            }
        }
        return true;
    }
}
