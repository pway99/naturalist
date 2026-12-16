package com.naturalist.zone;

import com.naturalist.ddd.Entity;
import com.naturalist.observability.Constraints;
import com.naturalist.photos.PhotoId;

import java.time.Instant;
import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * A dated photo in a zone's gallery. The photo itself is stored once, in the photos domain, under {@code photo}, and
 * served at {@code /photos/{id}} to its owner alone. {@code takenOn} is
 * the day the owner says the photo shows the zone; {@code dateAdded} is when it was uploaded.
 */
public record ZonePhoto(
        ZonePhotoId id,
        ZoneId zone,
        LocalDate takenOn,
        Instant dateAdded,
        PhotoId photo
) implements Entity<ZonePhotoId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(zone, "zone")
                .notNull(takenOn, "takenOn")
                .notNull(dateAdded, "dateAdded")
                .entityId(photo, "photo");
    }
}
