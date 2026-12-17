package com.naturalist.insects;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalEntityCollections.SightingPhotoCollection;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.Participant;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.ecology.journal.SightingPhoto;
import com.naturalist.naturalist.NaturalistName;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * The journal reads an insect page makes, over sightings and photos a test puts here: the owner-scoped page of
 * sightings of one organism, the photos of a set of sightings, and the organisms of a domain in one naturalist's
 * sightings (what the "My collection" lens counts). Every other read is refused, so a page that reaches for one
 * fails its test. {@link #reads()} counts the reads, so a test can see a signed-out page read nothing.
 */
final class InsectsJournalQueryFake implements JournalQuery {

    private final List<Sighting> sightings = new ArrayList<>();
    private final List<SightingPhoto> photos = new ArrayList<>();
    private final AtomicInteger reads = new AtomicInteger();

    /** Forgets every sighting, photo and read: call it before each test. */
    void reset() {
        sightings.clear();
        photos.clear();
        reads.set(0);
    }

    void add(Sighting sighting, SightingPhoto... ofIt) {
        sightings.add(sighting);
        photos.addAll(List.of(ofIt));
    }

    int reads() {
        return reads.get();
    }

    @Override
    public SightingQuery sightings() {
        return (SightingQuery) Proxy.newProxyInstance(SightingQuery.class.getClassLoader(),
                new Class<?>[]{SightingQuery.class}, (proxy, method, args) -> {
                    if (method.getName().equals("participantsOf")) {
                        reads.incrementAndGet();
                        return participants((NaturalistName) args[0], (DomainId) args[1]);
                    }
                    if (!method.getName().equals("forNaturalistAndParticipant")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    reads.incrementAndGet();
                    return page((NaturalistName) args[0], (EntityRef) args[1], (PageRequest) args[2]);
                });
    }

    @Override
    public SightingPhotoQuery photos() {
        return (SightingPhotoQuery) Proxy.newProxyInstance(SightingPhotoQuery.class.getClassLoader(),
                new Class<?>[]{SightingPhotoQuery.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("forSightings")) {
                        throw new UnsupportedOperationException(method.getName());
                    }
                    reads.incrementAndGet();
                    @SuppressWarnings("unchecked")
                    Set<SightingId> ids = (Set<SightingId>) args[0];
                    return SightingPhotoCollection.of(photos.stream()
                            .filter(photo -> ids.contains(photo.sightingId()))
                            .toList());
                });
    }

    @Override
    public StakeoutQuery stakeouts() {
        throw new UnsupportedOperationException("stakeouts");
    }

    @Override
    public StoryQuery stories() {
        throw new UnsupportedOperationException("stories");
    }

    @Override
    public TimelineQuery timeline() {
        throw new UnsupportedOperationException("timeline");
    }

    @Override
    public PendingIdentificationQuery identifications() {
        throw new UnsupportedOperationException("identifications");
    }

    private Set<EntityRef> participants(NaturalistName observedBy, DomainId domain) {
        return sightings.stream()
                .filter(sighting -> sighting.observedBy().equals(observedBy))
                .flatMap(sighting -> sighting.participants().stream())
                .map(Participant::subject)
                .filter(subject -> subject.domain().equals(domain))
                .collect(Collectors.toSet());
    }

    private Page<Sighting> page(NaturalistName observedBy, EntityRef participant, PageRequest request) {
        List<Sighting> mine = sightings.stream()
                .filter(sighting -> sighting.observedBy().equals(observedBy))
                .filter(sighting -> sighting.participants().stream()
                        .anyMatch(each -> each.subject().equals(participant)))
                .sorted(Comparator.comparing(Sighting::observedOn).reversed())
                .toList();
        int from = Math.min(request.pageNumber() * request.pageSize(), mine.size());
        int to = Math.min(from + request.pageSize(), mine.size());
        return new Page<>(mine.subList(from, to), request.pageNumber(), request.pageSize(), 0, to < mine.size());
    }
}
