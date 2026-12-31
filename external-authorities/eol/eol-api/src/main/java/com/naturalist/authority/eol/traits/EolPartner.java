package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/**
 * The records of one predicate between the searched page and {@code partner} ({@link EolPartnerSearch}).
 *
 * @param side             where the searched page stands in the records
 * @param partner          the page at the other end of the records
 * @param predicate        what the records say
 * @param records          how many there are
 * @param first            the first of them by trait name
 * @param fromSources      how many of them come from a source the search counts apart
 * @param firstFromSources the first of those by trait name; null when {@code fromSources} is 0
 */
public record EolPartner(
        Side side,
        EolPageId partner,
        EolTermUri predicate,
        Integer records,
        EolTraitName first,
        Integer fromSources,
        @Nullable EolTraitName firstFromSources
) implements ReadModel {

    /** Where the searched page stands in a record. */
    public enum Side {
        /** The record is about the page. */
        SUBJECT,
        /** The record names the page as its value. */
        OBJECT
    }

    /** True when no more records come from the named sources than there are. */
    boolean fromSourcesWithinRecords() {
        return records != null && fromSources != null && fromSources <= records;
    }

    /** True when a first record from the named sources is given exactly when there is one. */
    boolean firstFromSourcesWhenAny() {
        return fromSources != null && (fromSources > 0) == (firstFromSources != null);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notNull(side, "side")
                .namedValue(partner, "partner")
                .namedValue(predicate, "predicate")
                .atLeast(records, 1, "records")
                .entityName(first, "first")
                .atLeast(fromSources, 0, "fromSources")
                .entityNameOrNull(firstFromSources, "firstFromSources")
                .isTrue(fromSourcesWithinRecords(), "fromSourcesWithinRecords")
                .isTrue(firstFromSourcesWhenAny(), "firstFromSourcesWhenAny");
    }
}
