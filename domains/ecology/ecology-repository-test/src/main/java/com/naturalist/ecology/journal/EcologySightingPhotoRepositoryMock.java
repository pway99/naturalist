package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * In-memory {@link JournalRepository.SightingPhotoRepository} backed by {@link EcologySightingPhotoTestEntitySource}.
 */
@MockDomainService
class EcologySightingPhotoRepositoryMock
        extends AbstractTestEntityRepository<SightingPhotoId, SightingPhoto, EcologySightingPhotoTestEntitySource>
        implements JournalRepository.SightingPhotoRepository {

    EcologySightingPhotoRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<SightingPhoto> getBySightings(Set<SightingId> sightings) {
        observer().arguments("getBySightings", i -> i
                .identifierSet(sightings, "sightings"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(photo -> sightings.contains(photo.sightingId()))
                .toList();
    }

    @Override
    public Page<SightingPhoto> getByShareStatus(ShareStatus status, PageRequest request) {
        observer().arguments("getByShareStatus", i -> i
                .notNull(status, "status")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<SightingPhoto> oldestFirst = testEntitySource().entityStream()
                .filter(photo -> photo.share() != null && status == photo.share().status())
                // a read hands on what it read: a row missing its instant or id sorts last instead of throwing
                .sorted(Comparator.comparing((SightingPhoto photo) -> photo.share().submittedOn(),
                        Comparator.nullsLast(Comparator.<Instant>naturalOrder()))
                        .thenComparing(photo -> photo.id() == null ? null : photo.id().toString(),
                                Comparator.nullsLast(Comparator.<String>naturalOrder())))
                .toList();
        return EcologyPaging.page(oldestFirst, request);
    }

    @Override
    public void delete(SightingPhotoId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.of(id));
    }

    @Override
    public void deleteBySighting(SightingId sighting) {
        observer().arguments("deleteBySighting", i -> i
                .entityId(sighting, "sighting"))
                .throwWhenInvalid();
        Set<SightingPhotoId> ids = testEntitySource().entityStream()
                .filter(photo -> sighting.equals(photo.sightingId()))
                .map(SightingPhoto::id)
                .collect(Collectors.toSet());
        testEntitySource().delete(ids);
    }
}
