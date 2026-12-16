package com.naturalist.zone;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link ZonePhoto}: a surrogate-UUID row. Its zone is a real foreign key on
 * {@code zone_info(id)}, carried here by the zone's UUID ({@code zone_info.zone_id}) and resolved in SQL.
 */
@DboSchema(table = "zone_photo", primaryKey = "id",
        foreignKeys = @Fk(columns = "zone_id", references = "zone_info(id)"),
        entity = ZonePhoto.class)
final class ZonePhotoDbo implements Dbo {
    String id;             // the ZonePhotoId's UUID as text; the mapper casts it (::uuid)
    String zone;           // the zone's UUID as text: JOIN-derived from zone_id on read; resolved to the id on write
    LocalDate takenOn;
    Instant dateAdded;
    String photoId;        // the stored photo's UUID as text, a soft reference to the photos domain (no FK)

    private static final Observer observer = Observer.forClass(ZonePhotoDbo.class);

    static ZonePhotoDbo from(ZonePhoto photo) {
        observer.arguments("from", i -> i
                .namedEntity(photo, "photo"))
                .throwWhenInvalid();
        ZonePhotoDbo d = new ZonePhotoDbo();
        d.id = NamedValues.value(photo.id()).toString();
        d.zone = NamedValues.value(photo.zone()).toString();
        d.takenOn = photo.takenOn();
        d.dateAdded = photo.dateAdded();
        d.photoId = NamedValues.value(photo.photo()).toString();
        return d;
    }

    ZonePhoto toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ZonePhoto(
                NamedValues.read(ZonePhotoId.class, id),
                NamedValues.read(ZoneId.class, zone),
                takenOn,
                dateAdded,
                NamedValues.read(PhotoId.class, photoId));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(ZonePhotoId.class, id) != null, "id")
                .isTrue(NamedValues.read(ZoneId.class, zone) != null, "zone")
                .notNull(takenOn, "takenOn")
                .notNull(dateAdded, "dateAdded")
                .isTrue(NamedValues.read(PhotoId.class, photoId) != null, "photoId");
    }
}
