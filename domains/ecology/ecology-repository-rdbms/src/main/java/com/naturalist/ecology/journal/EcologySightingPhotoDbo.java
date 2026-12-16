package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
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

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/** Persistence view of a {@link SightingPhoto}: a surrogate-UUID row holding a within-ecology key to its sighting. The subjects it shows are rows of their own. */
@DboSchema(table = "sighting_photo", primaryKey = "id",
        foreignKeys = @Fk(columns = "sighting_id", references = "sighting(id)"),
        entity = SightingPhoto.class)
final class EcologySightingPhotoDbo implements Dbo {
    String id;             // the SightingPhotoId's UUID as text; the mapper casts it (::uuid)
    String sightingId;     // the sighting's UUID as text
    Instant dateAdded;
    String photoId;        // the stored photo's UUID as text, a soft reference to the photos domain (no FK)

    private static final Observer observer = Observer.forClass(EcologySightingPhotoDbo.class);

    static EcologySightingPhotoDbo from(SightingPhoto photo) {
        observer.arguments("from", i -> i
                .namedEntity(photo, "photo"))
                .throwWhenInvalid();
        EcologySightingPhotoDbo d = new EcologySightingPhotoDbo();
        d.id = NamedValues.value(photo.id()).toString();
        d.sightingId = NamedValues.value(photo.sightingId()).toString();
        d.dateAdded = photo.dateAdded();
        d.photoId = NamedValues.value(photo.photo()).toString();
        return d;
    }

    SightingPhoto toEntity(List<EntityRef> shows) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s.notNull(shows, "shows")).throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new SightingPhoto(
                NamedValues.read(SightingPhotoId.class, id),
                NamedValues.read(SightingId.class, sightingId),
                dateAdded,
                NamedValues.read(PhotoId.class, photoId),
                shows);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(SightingPhotoId.class, id) != null, "id")
                .isTrue(NamedValues.read(SightingId.class, sightingId) != null, "sightingId")
                .notNull(dateAdded, "dateAdded")
                .isTrue(NamedValues.read(PhotoId.class, photoId) != null, "photoId");
    }
}
