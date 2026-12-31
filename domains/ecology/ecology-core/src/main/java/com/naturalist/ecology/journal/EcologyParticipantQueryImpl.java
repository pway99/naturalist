package com.naturalist.ecology.journal;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.SearchHit;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.RankName;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The catalogue entries a participant can be (the {@link ParticipantQuery} port): one catalogue search, kept to the
 * organisms at a rank from a domain the {@link ParticipantRefCodec} can store, distinct, and capped.
 */
@DomainService
class EcologyParticipantQueryImpl implements ParticipantQuery {

    private static final Observer observer = Observer.forClass(EcologyParticipantQueryImpl.class);

    private final Catalog catalog;
    private final ParticipantRefCodec codec;
    private final EcologySharedPhotoReceivers receivers;

    EcologyParticipantQueryImpl(Catalog catalog, ParticipantRefCodec codec, EcologySharedPhotoReceivers receivers) {
        this.catalog = catalog;
        this.codec = codec;
        this.receivers = receivers;
    }

    @Override
    public Map<EntityRef, List<EntityRef>> ancestors(Set<EntityRef> participants) {
        MethodObserver methodObserver = observer.forMethod("ancestors");
        methodObserver.arguments(i -> i
                .notNull(participants, "participants")
                .noNullElements(participants, "participants"))
                .throwWhenInvalid();
        Map<EntityRef, List<EntityRef>> answer = new LinkedHashMap<>();
        // the participants each organism domain answers for, so each domain is asked once for all of its own
        Map<String, Set<EntityRef>> byDomain = new LinkedHashMap<>();
        Map<String, DomainId> domains = new LinkedHashMap<>();
        participants.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, p) -> i.valueObject(p, "participant")))
                .forEach(participant -> {
                    answer.put(participant, List.of());
                    String domain = participant.domain().value();
                    domains.putIfAbsent(domain, participant.domain());
                    byDomain.computeIfAbsent(domain, key -> new LinkedHashSet<>()).add(participant);
                });
        // at most one call per organism domain (three today), never one per participant
        byDomain.forEach((domain, subjects) -> answer.putAll(
                ancestorsFrom(methodObserver, domains.get(domain), subjects)));
        return answer;
    }

    /**
     * One domain's answer for its {@code subjects}: each subject it lists, with its well-formed ancestors. A domain
     * without a receiver, or one that fails, lists none, counted; the page still offers the organism picker.
     */
    private Map<EntityRef, List<EntityRef>> ancestorsFrom(MethodObserver methodObserver, DomainId domain,
                                                          Set<EntityRef> subjects) {
        SharedPhotoReceiver receiver = receivers.forDomain(domain);
        if (methodObserver.state(s -> s
                .notNull(receiver, "receiverForDomain"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Map.of();
        }
        Map<EntityRef, List<EntityRef>> listed;
        try {
            listed = receiver.ancestors(Set.copyOf(subjects));
        } catch (RuntimeException e) {
            methodObserver.noticeError("receiverAncestors", e, Handling.SWALLOWED);
            return Map.of();
        }
        if (methodObserver.state(s -> s
                .notNull(listed, "listed"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Map.of();
        }
        Map<EntityRef, List<EntityRef>> kept = new LinkedHashMap<>();
        listed.forEach((subject, ancestors) -> {
            if (subjects.contains(subject)) {
                kept.put(subject, methodObserver
                        .validState(ancestors, "ancestors", Level.WARN, (s, a) -> s.valueObject(a, "ancestor"))
                        .toList());
            }
        });
        return kept;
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
                .filter(this::isStorableOrganism)
                .map(ref -> candidateOf(methodObserver, ref))
                .flatMap(Optional::stream)
                .distinct()
                .limit(limit)
                .toList();
    }

    @Override
    public boolean canBeSighted(EntityRef ref) {
        if (observer.arguments("canBeSighted", i -> i.valueObject(ref, "ref")).observe(Level.WARN).isNotValid()) {
            return false;
        }
        return isStorableOrganism(ref);
    }

    /** The codec answers by domain, and a domain of organisms also names what is none (a garden program). */
    private boolean isStorableOrganism(EntityRef ref) {
        return ref.name() instanceof RankName && codec.supports(ref);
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
