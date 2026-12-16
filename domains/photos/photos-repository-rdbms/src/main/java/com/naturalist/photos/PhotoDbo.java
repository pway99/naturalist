package com.naturalist.photos;

import com.naturalist.data.FileName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link Photo}: a surrogate-UUID row with no foreign key. The owner is a soft cross-domain
 * reference by the naturalist's name, null only for a public catalogue photo.
 */
@DboSchema(table = "photo", primaryKey = "id", entity = Photo.class)
final class PhotoDbo implements Dbo {
    String id;                    // the PhotoId's UUID as text; the mapper casts it (::uuid)
    @Nullable
    String ownerName;   // the owner's NaturalistName slug, or null
    Instant addedOn;
    String fileName;              // the image-store file name
    String visibility;            // the Visibility constant's name

    private static final Observer observer = Observer.forClass(PhotoDbo.class);

    static PhotoDbo from(Photo photo) {
        observer.arguments("from", i -> i
                .namedEntity(photo, "photo"))
                .throwWhenInvalid();
        PhotoDbo d = new PhotoDbo();
        d.id = NamedValues.value(photo.id()).toString();
        d.ownerName = photo.owner() == null ? null : NamedValues.value(photo.owner());
        d.addedOn = photo.addedOn();
        d.fileName = NamedValues.value(photo.file());
        d.visibility = photo.visibility().name();
        return d;
    }

    Photo toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new Photo(
                NamedValues.read(PhotoId.class, id),
                ownerName == null ? null : NaturalistName.of(ownerName),
                addedOn,
                FileName.of(fileName),
                Visibility.valueOf(visibility));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(PhotoId.class, id) != null, "id")
                .notNull(addedOn, "addedOn")
                .notBlank(fileName, "fileName")
                .maxLength(fileName, 255, "fileName")
                .notBlank(visibility, "visibility");
    }
}
