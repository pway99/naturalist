package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.SearchHit;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.RankName;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * The catalogue entries a participant can be (the {@link ParticipantQuery} port): one catalogue search, kept to the
 * organisms at a rank from a domain the {@link ParticipantRefCodec} can store, distinct, and capped.
 */
@DomainService
class EcologyParticipantQueryImpl implements ParticipantQuery {

    private static final Observer observer = Observer.forClass(EcologyParticipantQueryImpl.class);

    private final Catalog catalog;
    private final ParticipantRefCodec codec;

    EcologyParticipantQueryImpl(Catalog catalog, ParticipantRefCodec codec) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.codec = Objects.requireNonNull(codec, "codec");
    }

    @Override
    public List<ParticipantCandidate> search(String term, Integer limit) {
        MethodObserver methodObserver = observer.forMethod("search");
        methodObserver.arguments(i -> i
                .notBlank(term, "term")
                .atLeast(limit, 1, "limit")
                .atMost(limit, MAX_LIMIT, "limit"))
                .throwWhenInvalid();
        return catalog.search(term).stream()
                .filter(methodObserver.validState(Level.WARN, (s, e) -> s.valueObject(e, "hit")))
                .map(SearchHit::target)
                // a domain the journal cannot store a participant from is left out, not an error
                .filter(ref -> ref.name() instanceof RankName && codec.supports(ref))
                .map(ref -> candidateOf(methodObserver, ref))
                .flatMap(Optional::stream)
                .distinct()
                .limit(limit)
                .toList();
    }

    /** The candidate for a reference, or empty when the codec cannot say its rank. */
    private Optional<ParticipantCandidate> candidateOf(MethodObserver methodObserver, EntityRef ref) {
        try {
            return Optional.of(new ParticipantCandidate(ref, codec.rankOf(ref)));
        } catch (InvariantViolationException unowned) {
            // no registered domain owns the reference (counted there): it is not offered
            methodObserver.noticeError("rankOf", unowned, Handling.SWALLOWED);
            return Optional.empty();
        }
    }
}
