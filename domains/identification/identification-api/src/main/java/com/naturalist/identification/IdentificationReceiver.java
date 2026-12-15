package com.naturalist.identification;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;

/**
 * An organism domain that keeps identifications routed to it: the pipeline hands a placed answer to the
 * receiver whose anchor is in EOL's lineage for it.
 *
 * <p>Two steps, because every external call finishes before the transaction: {@link #prepare} calls out
 * (authority lookups, rank descriptions, feature resolution) outside any transaction, and {@link #commit}
 * writes everything in one transaction of the receiver's domain.
 *
 * @param <P> the receiver's prepared catalogue write
 */
public interface IdentificationReceiver<P> {

    /** The catalog domain this receiver writes into. */
    DomainId domain();

    /** The anchor taxon's EOL canonical name, e.g. {@code "Insecta"}. */
    String anchor();

    /**
     * The model-side names that route here when EOL cannot place (no current release), e.g.
     * {@code {"Insecta"}}; plants {@code {"Plantae", "Archaeplastida"}}.
     */
    Set<String> anchorAliases();

    /**
     * True to show the routing line even when EOL agrees with the model, because the domain is the common
     * confusion (arachnids: a spider taken for an insect). Otherwise the line shows only when EOL places the
     * answer in another class or kingdom than the model named.
     */
    default boolean alwaysExplainRouting() {
        return false;
    }

    /** The expert the prompts name, e.g. {@code "entomologist"}. */
    String expertWord();

    /** The domain's own fields in the identification tool, if it has any. */
    Optional<ReceiverExtras> extras();

    /** The image space the photo moves into, e.g. {@code "insects"}. */
    String space();

    /** A second turn on the open vision exchange; empty when this receiver needs none. */
    Optional<FollowUpTurn> followUp(PlacedAnswer answer);

    /**
     * Everything that calls out, outside any transaction. {@code followUpReplyJson} is the model's reply to
     * {@link #followUp}, or null when there was no second turn.
     */
    P prepare(PlacedAnswer answer, @Nullable String followUpReplyJson);

    /** Writes the prepared catalogue in one domain transaction; returns the identified rank. */
    EntityRef commit(P prepared);
}
