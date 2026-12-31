package com.naturalist.clues;

import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.ReadModel;
import com.naturalist.fieldnotes.Description;
import com.naturalist.observability.Constraints;
import com.naturalist.taxonomy.ScientificName;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The organism a clue asks for.
 *
 * @param ref            the catalogue entry; null when it is not catalogued
 * @param focusable      whether Explore can centre on it
 * @param label          the common name, or the scientific name when it has none
 * @param scientificName the scientific name
 * @param says           what has been recorded, without repeating the name
 * @param records        how many records say so
 * @param invitation     what a reader is asked when it is not catalogued; null when it is
 * @param credit         whose record it is
 */
public record ClueAnswer(@Nullable EntityRef ref, Boolean focusable, DisplayName label, ScientificName scientificName, Description says,
                         Integer records, @Nullable Description invitation, ClueCredit credit) implements ReadModel {

    /** True when the answer is either a catalogue entry or an invitation to find one, never both. */
    boolean cataloguedOrInvited() {
        return (ref == null) != (invitation == null);
    }

    /** True unless Explore is said to centre on what is not catalogued; a missing answer is counted on its own. */
    boolean focusableOnlyWhenCatalogued() {
        return !Boolean.TRUE.equals(focusable) || ref != null;
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .valueObjectOrNull(ref, "ref")
                .notNull(focusable, "focusable")
                .namedValue(label, "label")
                .namedValue(scientificName, "scientificName")
                .valueObject(says, "says")
                .atLeast(records, 1, "records")
                .valueObjectOrNull(invitation, "invitation")
                .readModel(credit, "credit")
                .isTrue(cataloguedOrInvited(), "cataloguedOrInvited")
                .isTrue(focusableOnlyWhenCatalogued(), "focusableOnlyWhenCatalogued");
    }
}
