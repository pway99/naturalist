package com.naturalist.insects;

import com.naturalist.authority.Citation;
import com.naturalist.authority.CitationName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.library.CitationAssociation;
import com.naturalist.library.CitationAssociationQuery;
import com.naturalist.library.CitationQuery;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@DomainService
class InsectCitationQueryImpl implements InsectQuery.CitationQuery {

    private static final InsectsDomain INSECTS = new InsectsDomain();
    private static final Observer observer = Observer.forClass(InsectCitationQueryImpl.class);
    private final CitationAssociationQuery citationAssociationQuery;
    private final CitationQuery citationQuery;
    private final InsectAncestryResolver ancestryResolver;

    InsectCitationQueryImpl(CitationAssociationQuery citationAssociationQuery,
                            CitationQuery citationQuery,
                            InsectAncestryResolver ancestryResolver) {
        Objects.requireNonNull(citationAssociationQuery, "citationAssociationQuery");
        Objects.requireNonNull(citationQuery, "citationQuery");
        Objects.requireNonNull(ancestryResolver, "ancestryResolver");
        this.citationAssociationQuery = citationAssociationQuery;
        this.citationQuery = citationQuery;
        this.ancestryResolver = ancestryResolver;
    }

    record PendingCitation(CitationName citationName, InsectRankName attachedAt, String note) {
    }

    @Override
    public InsectCitations findByRankName(InsectRankName rankName) {
        observer.arguments("findByRankName", i -> i.identifier(rankName, "rankName"))
                .throwWhenInvalid();
        return findByAncestry(rankName, ancestryResolver.ancestry(rankName));
    }

    /**
     * The citation view for {@code subject}, resolved over a <em>pre-computed</em> ancestor-first
     * ancestry (order → … → subject) rather than re-walking the rank chain. The composed
     * {@code InsectFactory} resolves the lineage once and hands it here so the whole read model
     * costs a single ancestry walk; {@link #findByRankName} supplies the walk for direct callers.
     */
    InsectCitations findByAncestry(InsectRankName subject, Set<InsectRankName> ancestry) {
        MethodObserver methodObserver = observer.forMethod("findByAncestry");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .observableCollection(ancestry, "ancestry"))
                .throwWhenInvalid();

        // Resolve the whole ancestry's citation associations in ONE batched query rather than
        // one findBySubject per ancestor rank — the per-rank loop was exactly the fan-out the
        // N+1 select gate exists to catch.
        Set<EntityRef> subjects = ancestry.stream()
                .map(rank -> new EntityRef(INSECTS, (EntityName) rank))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        Map<InsectRankName, List<CitationAssociation>> associationsByRank =
                citationAssociationQuery.findBySubjects(subjects).stream()
                        // An association whose subject is missing or not an insect rank is counted and
                        // left out, so it cannot fail the whole citation view.
                        .filter(methodObserver.validState(Level.WARN, (s, a) -> s
                                .observable(a, "association")
                                // a null element is counted once, as association
                                .when(a != null, c -> c
                                        .isTrue(a.subject() != null && a.subject().name() instanceof InsectRankName,
                                                "insectSubject"))))
                        .collect(Collectors.groupingBy(a -> (InsectRankName) a.subject().name()));

        // Preserve subject-first ordering (the rank's own citations first, then ancestors
        // ascending): walk the ancestry subject-first over the already-fetched batch.
        List<InsectRankName> subjectFirst = new ArrayList<>(ancestry);
        Collections.reverse(subjectFirst);
        List<PendingCitation> pending = new ArrayList<>();
        for (InsectRankName rank : subjectFirst) {
            for (CitationAssociation association : associationsByRank.getOrDefault(rank, List.of())) {
                pending.add(new PendingCitation(association.citationName(), rank, association.note()));
            }
        }

        if (pending.isEmpty()) {
            return new InsectCitations(subject, List.of());
        }

        Set<CitationName> names = pending.stream().map(PendingCitation::citationName).collect(Collectors.toSet());
        Map<CitationName, Citation> resolved = new LinkedHashMap<>();
        // A citation the library hands back invalid is counted and left out; its association then dangles below.
        for (Citation c : citationQuery.findByNameSet(names).stream()
                .filter(methodObserver.validState(Level.WARN, (s, c) -> s.namedEntity(c, "citation")))
                .toList()) {
            resolved.put(c.name(), c);
        }

        List<InsectCitations.RankedCitation> citations = new ArrayList<>();
        for (PendingCitation p : pending) {
            Citation citation = resolved.get(p.citationName());
            // A dangling association (its citation is gone), or one whose citation is invalid, is counted and left out.
            if (methodObserver.state(s -> s
                    .namedEntity(citation, "citationResolved"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            citations.add(new InsectCitations.RankedCitation(citation, p.attachedAt(), p.note()));
        }

        InsectCitations view = new InsectCitations(subject, List.copyOf(citations));
        methodObserver.state(s -> s.observable(view, "citationView")).observe(Level.WARN);
        return view;
    }

}
