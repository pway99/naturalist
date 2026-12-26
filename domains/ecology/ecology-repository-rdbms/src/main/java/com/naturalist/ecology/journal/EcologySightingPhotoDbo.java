package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link SightingPhoto}: a surrogate-UUID row holding a within-ecology key to its sighting. The
 * subjects it shows are rows of their own. Its {@link PhotoShare} is stored flat on the row, its subject as domain /
 * rank / name through the {@link ParticipantRefCodec}; every share column is null while the photo is private
 * ({@code shareColumnsNullWhenPrivate}).
 */
@DboSchema(table = "sighting_photo", primaryKey = "id",
        foreignKeys = @Fk(columns = "sighting_id", references = "sighting(id)"),
        entity = SightingPhoto.class)
final class EcologySightingPhotoDbo implements Dbo {
    String id;             // the SightingPhotoId's UUID as text; the mapper casts it (::uuid)
    String sightingId;     // the sighting's UUID as text
    Instant dateAdded;
    String photoId;        // the stored photo's UUID as text, a soft reference to the photos domain (no FK)
    String shareSubjectDomain;   // the share's columns: all null for a private photo
    String shareSubjectRank;
    String shareSubjectName;
    String shareStatus;          // a ShareStatus constant's name
    Instant shareSubmittedOn;
    Instant shareReviewedOn;
    String shareNote;

    private static final Observer observer = Observer.forClass(EcologySightingPhotoDbo.class);

    static EcologySightingPhotoDbo from(SightingPhoto photo, ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .namedEntity(photo, "photo")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologySightingPhotoDbo d = new EcologySightingPhotoDbo();
        d.id = NamedValues.value(photo.id()).toString();
        d.sightingId = NamedValues.value(photo.sightingId()).toString();
        d.dateAdded = photo.dateAdded();
        d.photoId = NamedValues.value(photo.photo()).toString();
        PhotoShare share = photo.share();
        if (share != null) {
            d.shareSubjectDomain = share.subject().domain().value();
            d.shareSubjectRank = codec.rankOf(share.subject());
            d.shareSubjectName = NamedValues.value(share.subject().name());
            d.shareStatus = share.status().name();
            d.shareSubmittedOn = share.submittedOn();
            d.shareReviewedOn = share.reviewedOn();
            d.shareNote = share.note();
        }
        return d;
    }

    SightingPhoto toEntity(List<EntityRef> shows, ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(i -> i
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        List<EntityRef> showsOrNone = methodObserver.arguments(i -> i
                .notNull(shows, "shows"))
                .observe(Level.WARN)
                .whenValid(() -> shows)
                .otherwise(List::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new SightingPhoto(
                NamedValues.read(SightingPhotoId.class, id),
                NamedValues.read(SightingId.class, sightingId),
                dateAdded,
                NamedValues.read(PhotoId.class, photoId),
                showsOrNone,
                share(codec));
    }

    /**
     * The share these columns hold, or null when the photo is private (no status). A subject the codec cannot resolve,
     * or a status no constant names, reads as null: the share is invalid and its consumer decides.
     */
    private @Nullable PhotoShare share(ParticipantRefCodec codec) {
        if (shareStatus == null) {
            return null;
        }
        EntityRef subject = shareSubjectDomain == null || shareSubjectRank == null || shareSubjectName == null
                ? null
                : codec.resolve(shareSubjectDomain, shareSubjectRank, shareSubjectName);
        return new PhotoShare(subject, Enums.named(ShareStatus.class, shareStatus), shareSubmittedOn, shareReviewedOn, shareNote);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(SightingPhotoId.class, id) != null, "id")
                .isTrue(NamedValues.read(SightingId.class, sightingId) != null, "sightingId")
                .notNull(dateAdded, "dateAdded")
                .isTrue(NamedValues.read(PhotoId.class, photoId) != null, "photoId")
                .isTrue(shareStatus != null || (shareSubjectDomain == null && shareSubjectRank == null
                        && shareSubjectName == null && shareSubmittedOn == null && shareReviewedOn == null
                        && shareNote == null), "shareColumnsNullWhenPrivate")
                .whenNotNull(shareStatus, share -> share
                        .notBlank(shareStatus, "shareStatus")
                        .enumValue(shareStatus, ShareStatus.class, "shareStatus")
                        .notBlank(shareSubjectDomain, "shareSubjectDomain")
                        .maxLength(shareSubjectDomain, 64, "shareSubjectDomain")
                        .notBlank(shareSubjectRank, "shareSubjectRank")
                        .maxLength(shareSubjectRank, 32, "shareSubjectRank")
                        .notBlank(shareSubjectName, "shareSubjectName")
                        .maxLength(shareSubjectName, 128, "shareSubjectName")
                        .notNull(shareSubmittedOn, "shareSubmittedOn"));
    }
}
