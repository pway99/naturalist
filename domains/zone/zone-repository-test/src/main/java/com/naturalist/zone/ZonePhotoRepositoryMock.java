package com.naturalist.zone;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * In-memory {@link ZoneRepository.PhotoRepository} backed by {@link ZonePhotoTestEntitySource}.
 */
@MockDomainService
class ZonePhotoRepositoryMock
        extends AbstractTestEntityRepository<ZonePhotoId, ZonePhoto, ZonePhotoTestEntitySource>
        implements ZoneRepository.PhotoRepository {

    ZonePhotoRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ZonePhoto> getByZone(ZoneId zone) {
        observer().arguments("getByZone", i -> i
                .entityId(zone, "zone"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(photo -> zone.equals(photo.zone()))
                .sorted(Comparator.comparing(ZonePhoto::takenOn, Comparator.<LocalDate>reverseOrder())
                        .thenComparing(ZonePhoto::dateAdded, Comparator.<Instant>reverseOrder()))
                .toList();
    }

    @Override
    public void delete(ZonePhotoId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.of(id));
    }
}
