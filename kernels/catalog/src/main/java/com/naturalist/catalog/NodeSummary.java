package com.naturalist.catalog;

import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.photos.PhotoId;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * What a domain says about one of its entries when the graph draws it.
 *
 * @param kind      the node kind (insect, plant, compound, product, garden-program)
 * @param focusable whether the graph may re-centre on this entry
 * @param photo     a catalogue photo of the entry, or null when it has none
 */
public record NodeSummary(EntityRef ref, String kind, String label, @Nullable String scientificName,
                          @Nullable Description description, Boolean focusable,
                          @Nullable PhotoId photo) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(ref, "ref")
                .notBlank(kind, "kind")
                .notBlank(label, "label")
                .valueObjectOrNull(description, "description")
                .notNull(focusable, "focusable")
                .entityIdOrNull(photo, "photo");
    }
}
