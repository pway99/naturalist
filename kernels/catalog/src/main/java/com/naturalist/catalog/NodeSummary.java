package com.naturalist.catalog;

import com.naturalist.ddd.ValueObject;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.photos.PhotoId;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * What a domain says about one of its entries when the graph draws it.
 *
 * @param scientificName an organism's name, or a compound's formula; null when the entry has neither
 * @param focusable whether the graph may re-centre on this entry
 * @param photo     a catalogue photo of the entry, or null when it has none
 */
public record NodeSummary(EntityRef ref, EntityKind kind, DisplayName label, @Nullable ScientificName scientificName,
                          @Nullable Description description, Boolean focusable,
                          @Nullable PhotoId photo) implements ValueObject {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObject(ref, "ref")
                .notNull(kind, "kind")
                .namedValue(label, "label")
                .namedValueOrNull(scientificName, "scientificName")
                .valueObjectOrNull(description, "description")
                .notNull(focusable, "focusable")
                .entityIdOrNull(photo, "photo");
    }
}
