package com.naturalist.ecology.journal;

import java.util.List;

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
}
