package com.naturalist.zone;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;

import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

/**
 * In-memory {@link ZoneRepository.InfoRepository} backed by {@link ZoneInfoTestEntitySource}.
 */
@MockDomainService
class ZoneInfoRepositoryMock
        extends AbstractTestEntityRepository<ZoneId, ZoneInfo, ZoneInfoTestEntitySource>
        implements ZoneRepository.InfoRepository {

    ZoneInfoRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ZoneInfo> getAll() {
        return testEntitySource().entityStream().toList();
    }

    @Override
    public List<ZoneInfo> getVisibleTo(NaturalistName naturalist) {
        observer().arguments("getVisibleTo", i -> i.entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(zone -> zone.visibleTo(naturalist))
                .sorted(Comparator.comparing((ZoneInfo zone) -> NamedValues.value(zone.name()))
                        .thenComparing(zone -> NamedValues.value(zone.id()).toString()))
                .toList();
    }

    @Override
    public @Nullable ZoneInfo findByOwnerAndName(NaturalistName owner, ZoneName name) {
        observer().arguments("findByOwnerAndName", i -> i
                .entityName(owner, "owner")
                .namedValue(name, "name"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(zone -> owner.equals(zone.owner()))
                .filter(zone -> NamedValues.value(name).equalsIgnoreCase(NamedValues.value(zone.name())))
                .findFirst()
                .orElse(null);
    }
}
