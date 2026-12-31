package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Observer;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/** Counts and orders records the mock has already read, as the Postgres adapter's select does. */
final class EolMockPartners {

    private static final Observer observer = Observer.forClass(EolMockPartners.class);

    /** By side, SUBJECT first, then predicate URI, then most records, then partner page as a number. */
    static final Comparator<EolPartner> IN_ORDER = Comparator.comparing(EolPartner::side)
            .thenComparing(partner -> NamedValues.value(partner.predicate()))
            .thenComparing(EolPartner::records, Comparator.reverseOrder())
            .thenComparing(partner -> Long.valueOf(NamedValues.value(partner.partner())));

    private EolMockPartners() {
    }

    /** What the records counted together share. */
    record Group(EolPartner.Side side, EolTermUri predicate, EolPageId partner) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .notNull(side, "side")
                    .namedValue(predicate, "predicate")
                    .namedValue(partner, "partner");
        }
    }

    /** The count of one group's records, which come sorted by name. */
    static EolPartner partner(Group group, List<EolTrait> records, Set<String> sources) {
        observer.arguments("partner", i -> i
                .valueObject(group, "group")
                .notEmpty(records, "records")
                .observableCollection(records, "records")
                .notNull(sources, "sources"))
                .throwWhenInvalid();
        List<EolTrait> fromSources = records.stream()
                .filter(trait -> trait.source() != null && sources.stream().anyMatch(trait.source()::startsWith))
                .toList();
        return new EolPartner(group.side(), group.partner(), group.predicate(), records.size(), records.getFirst().name(),
                fromSources.size(), fromSources.isEmpty() ? null : fromSources.getFirst().name());
    }
}
