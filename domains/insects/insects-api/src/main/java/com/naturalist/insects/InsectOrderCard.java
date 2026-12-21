package com.naturalist.insects;

import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * One order on the naturalist app's orders screen.
 *
 * @param id             {@code insects/<slug>}, the id the relationship graph gives the order
 * @param slug           the order's catalogue slug
 * @param commonName     its common name, or null when the catalogue has none yet
 * @param scientificName "Lepidoptera"
 * @param growth         how it grows up, or null when no metamorphosis is recorded for it
 * @param photo          a photo from its gallery, served at {@code /photos/{photo}/tile}, or null when it has none
 */
public record InsectOrderCard(
        String id,
        String slug,
        @Nullable String commonName,
        String scientificName,
        Description description,
        @Nullable InsectOrderGrowth growth,
        @Nullable PhotoId photo
) implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notBlank(id, "id")
                .notBlank(slug, "slug")
                .whenNotNull(commonName, c -> c.notBlank(commonName, "commonName"))
                .notBlank(scientificName, "scientificName")
                .valueObject(description, "description")
                .valueObjectOrNull(growth, "growth")
                .entityIdOrNull(photo, "photo");
    }
}
