package com.naturalist.ecology.journal;

import com.naturalist.data.PageRequest;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.journal.JournalEntityCollections.PendingIdentificationCollection;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.Optional;

/**
 * Thin adapter for {@link JournalQuery.PendingIdentificationQuery}: observe, dispatch, delegate (ADR-010). Every read
 * is scoped to the naturalist who submitted the requests.
 */
@DomainService
class EcologyPendingIdentificationQueryImpl implements JournalQuery.PendingIdentificationQuery {

    private static final Observer observer = Observer.forClass(EcologyPendingIdentificationQueryImpl.class);
    private final JournalRepository.PendingIdentificationRepository requests;

    EcologyPendingIdentificationQueryImpl(JournalRepository.PendingIdentificationRepository requests) {
        this.requests = Objects.requireNonNull(requests, "requests");
    }

    @Override
    public PendingIdentificationCollection forNaturalist(NaturalistName naturalist, PageRequest request) {
        observer.arguments("forNaturalist", i -> i
                .identifier(naturalist, "naturalist")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return PendingIdentificationCollection.of(requests.forNaturalist(naturalist, request).content());
    }

    @Override
    public Optional<PendingIdentification> forNaturalistAndId(NaturalistName naturalist, PendingIdentificationId id) {
        MethodObserver methodObserver = observer.forMethod("forNaturalistAndId");
        methodObserver.arguments(i -> i
                .identifier(naturalist, "naturalist")
                .entityId(id, "id"))
                .throwWhenInvalid();
        Optional<PendingIdentification> found = requests.getByName(id);
        // a missing entry and another naturalist's answer alike, each counted under its own name
        return methodObserver.state(s -> s
                .isPresent(found, "entryFound")
                .when(found.isPresent(), c -> c
                        .isTrue(naturalist.equals(found.get().naturalist()), "ownedByViewer")))
                .observe(Level.INFO)
                .whenValid(() -> found)
                .otherwise(Optional::empty);
    }
}
