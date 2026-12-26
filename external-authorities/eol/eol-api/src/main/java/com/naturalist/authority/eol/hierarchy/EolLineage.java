package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.ddd.ReadModel;
import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

import static com.naturalist.observability.Rules.only;

/** A taxon's path from the root (Life) down to the taxon itself, root first. */
public record EolLineage(List<Step> steps) implements ReadModel {

    private static final Observer observer = Observer.forClass(EolLineage.class);

    /** One taxon on the path. */
    public record Step(
            EolTaxonName taxon,
            @Nullable EolPageId pageId,
            String canonicalName,
            @Nullable EolRank rank,
            @Nullable EolLandmark landmark
    ) implements ValueObject {

        @Override
        public Consumer<? extends Constraints> invariants() {
            return i -> i
                    .entityName(taxon, "taxon")
                    .notBlank(canonicalName, "canonicalName")
                    .namedValueOrNull(pageId, "pageId")
                    .namedValueOrNull(rank, "rank")
                    .namedValueOrNull(landmark, "landmark");
        }
    }

    /**
     * The path of {@code rootFirst}. A taxon whose step would be invalid leaves the lineage without steps, which is
     * invalid too: a path with that step left out would look whole.
     */
    public static EolLineage of(List<EolTaxon> rootFirst) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .notNull(rootFirst, "rootFirst")
                .noNullElements(rootFirst, "rootFirst"))
                .throwWhenInvalid();
        return methodObserver.arguments(i -> rootFirst.forEach(taxon -> i
                .namedEntity(taxon, "taxon", only(EolTaxon::name, EolTaxon::pageId, EolTaxon::canonicalName,
                        EolTaxon::rank, EolTaxon::landmark))))
                .observe(Level.WARN)
                .whenValid(() -> new EolLineage(rootFirst.stream()
                        .map(t -> new Step(t.name(), t.pageId(), t.canonicalName(), t.rank(), t.landmark()))
                        .toList()))
                .otherwise(() -> new EolLineage(List.of()));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .notEmpty(steps, "steps")
                .valueObjectCollection(steps, "steps");
    }
}
