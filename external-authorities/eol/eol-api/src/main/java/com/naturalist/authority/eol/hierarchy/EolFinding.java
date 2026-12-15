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
                .entityNameOrNull(resolved, "resolved");
    }
}
