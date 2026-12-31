package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;

import java.util.List;
import java.util.Map;
import java.util.Set;

/** Read port for the catalogue entries a journal entry's participant can be: what the participant picker offers. */
public interface ParticipantQuery {

    /** The most candidates one search answers. */
    int MAX_LIMIT = 100;

    /**
     * Up to {@code limit} distinct catalogue entries matching {@code term} that a participant can be, in the
     * catalogue's order: organisms at any rank, from a domain {@link ParticipantRefCodec#supports} (an entry from
     * another domain is left out, not an error). A hit that is not well formed is left out, counted at WARN.
     */
    List<ParticipantCandidate> search(String term, Integer limit);

    /**
     * Whether a naturalist can record seeing {@code ref}: an organism at any rank, catalogued or not, from a domain
     * {@link ParticipantRefCodec#supports}. A compound, a product or a garden program cannot be seen as one. It never
     * throws: a null or invalid reference is counted at WARN and answers false.
     */
    boolean canBeSighted(EntityRef ref);

    /**
     * The catalogued ancestors of each of {@code participants}, nearest first (genus, family, order), as the sighting
     * page offers them first when a participant's identification is corrected. Each organism domain answers for its
     * own participants in one batched call, so a page reads at most once per domain, never once per participant. A
     * participant whose domain has no receiver, or whose ancestors the catalogue does not list, maps to an empty list;
     * an organism domain that cannot answer is counted and its participants map to empty lists.
     */
    Map<EntityRef, List<EntityRef>> ancestors(Set<EntityRef> participants);
}
