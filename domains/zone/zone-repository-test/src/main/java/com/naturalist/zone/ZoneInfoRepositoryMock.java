package com.naturalist.zone;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;

/**
 * In-memory {@link ZoneRepository.InfoRepository} backed by {@link ZoneInfoTestEntitySource}.
 */
@MockDomainService
class ZoneInfoRepositoryMock
        extends AbstractTestEntityRepository<ZoneName, ZoneInfo, ZoneInfoTestEntitySource>
        implements ZoneRepository.InfoRepository {

    ZoneInfoRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ZoneInfo> getAll() {
        return testEntitySource().entityStream().toList();
    }
}
