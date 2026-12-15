package com.naturalist.zone;

import com.naturalist.data.FileName;
import com.naturalist.ddd.Entity;
import com.naturalist.observability.Constraints;

import java.time.Instant;
import java.time.LocalDate;
import java.util.function.Consumer;

/**
 * A dated photo in a zone's gallery; the bytes live in the image store under {@code resourceName}. {@code takenOn} is
 * the day the owner says the photo shows the zone; {@code dateAdded} is when it was uploaded.
 */
public record ZonePhoto(
        ZonePhotoId id,
        ZoneId zone,
        LocalDate takenOn,
        Instant dateAdded,
        FileName resourceName
) implements Entity<ZonePhotoId> {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .entityId(id, "id")
                .entityId(zone, "zone")
                .notNull(takenOn, "takenOn")
                .notNull(dateAdded, "dateAdded")
                .namedValue(resourceName, "resourceName");
    }
}
