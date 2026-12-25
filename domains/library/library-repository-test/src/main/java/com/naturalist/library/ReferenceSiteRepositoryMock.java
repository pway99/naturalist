package com.naturalist.library;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.NamedValues;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

@MockDomainService
class ReferenceSiteRepositoryMock
        extends AbstractTestEntityRepository<ReferenceSiteId, ReferenceSite, ReferenceSiteTestEntitySource>
        implements ReferenceSiteRepository {

    ReferenceSiteRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ReferenceSite> getAll() {
        return testEntitySource().entityStream()
                .sorted(Comparator.comparing(site -> NamedValues.value(site.host())))
                .toList();
    }

    @Override
    public void delete(ReferenceSiteId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        testEntitySource().delete(Set.of(id));
    }
}
