package com.naturalist.identification;

import com.naturalist.authority.OnlineSource;
import com.naturalist.authority.eol.hierarchy.EolPlacement;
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

    /** A second turn on the open vision exchange; empty when this receiver needs none. */
    Optional<FollowUpTurn> followUp(PlacedAnswer answer);

    /**
     * Everything that calls out, outside any transaction. {@code followUpReplyJson} is the model's reply to
     * {@link #followUp}, or null when there was no second turn.
     */
    P prepare(PlacedAnswer answer, @Nullable String followUpReplyJson);

    /**
     * The rank this receiver's catalogue already holds for the placed taxon, empty when it holds none. A
     * lookup only: nothing is written and no model is called.
     */
    Optional<EntityRef> catalogued(EolPlacement placement);

    /**
     * The catalogue write for an EOL page a naturalist named, with no model answer: calls out outside any
     * transaction, like {@link #prepare(PlacedAnswer, String)}; {@link #commit} then writes it.
     *
     * <p>{@code beforeModelCall} is run exactly once, immediately before the first text-generation call and after
     * every check of the page and the catalogue, so a page refused on its data costs nothing; it is not run when no
     * model is called. It may throw (the caller's budget refusal), and then no model is called and nothing is
     * prepared.
     */
    P prepare(PagePlacement page, Runnable beforeModelCall);

    /**
     * The citation of the placed taxon's EOL page for {@code landed}, the rank this receiver holds for it, named and
     * titled as this receiver's own identifications cite EOL pages, so citing it again is idempotent. Builds the
     * citation only: nothing is written.
     */
    OnlineSource pageCitation(EntityRef landed, EolPlacement placement);

    /**
     * Writes the prepared catalogue in one domain transaction. Returns the identified rank, and the citations left for
     * the caller to write now that the ranks are saved: empty when there are none. A receiver never writes one itself.
     */
    Catalogued commit(P prepared);
}
