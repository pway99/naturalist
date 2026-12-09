package com.naturalist.authority.eol.hierarchy;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;
import org.jspecify.annotations.Nullable;

import java.util.function.Consumer;

/** The accepted taxon a name resolved to, and whether the name was its own or a synonym's. */
public record EolNameMatch(
        EolTaxon accepted,
        Via via,
        @Nullable EolSynonym synonym
) implements ReadModel {

    /** How the name reached the accepted taxon. */
    public enum Via {
        ACCEPTED_NAME,
        SYNONYM
    }

    /** True when there is no synonym, or the synonym is a name of the accepted taxon. */
    boolean synonymBelongsToAccepted() {
        return synonym == null || accepted == null || synonym.acceptedTaxon().equals(accepted.name());
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .namedEntity(accepted, "accepted")
                .notNull(via, "via")
                .namedEntityOrNull(synonym, "synonym")
                .isTrue((synonym != null) == (via == Via.SYNONYM), "synonymIffViaSynonym")
                .isTrue(synonymBelongsToAccepted(), "synonymBelongsToAccepted");
    }
}
