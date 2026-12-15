package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ValueObject;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** What EOL's hierarchy made of one proposed name: how it resolved, and to which taxon when it did. */
public record EolFinding(
        EolRank rank,
        String proposed,
        Kind kind,
        @Nullable EolTaxonName resolved
) implements ValueObject {

    /** How a proposed name relates to the hierarchy. */
    public enum Kind {
        ACCEPTED,
        SYNONYM,
        DISAGREES,
        UNKNOWN,
        AMBIGUOUS
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedValue(rank, "rank")
                .notBlank(proposed, "proposed")
                .notNull(kind, "kind")
                .entityNameOrNull(resolved, "resolved")
                .isTrue(!found() || resolved != null, "resolvedWhenFound")
                .isTrue(!notFound() || resolved == null, "unresolvedWhenNotFound");
    }

    /** The name sits in the placed lineage: it resolved to a taxon. */
    private boolean found() {
        return kind == Kind.ACCEPTED || kind == Kind.SYNONYM;
    }

    /** The name matched no one taxon: there is nothing it resolved to. */
    private boolean notFound() {
        return kind == Kind.UNKNOWN || kind == Kind.AMBIGUOUS;
    }
}
