package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * In-memory {@link JournalRepository.StakeoutFindRepository} backed by {@link EcologyStakeoutFindTestEntitySource}.
 * Finds read back in the order they were stored: by id, UUIDv7 being time-ordered, compared as Postgres compares a
 * UUID (by its unsigned bytes, which its lower-case text keeps), as the rdbms adapter's {@code ORDER BY id} does.
 */
@MockDomainService
class EcologyStakeoutFindRepositoryMock
        extends AbstractTestEntityRepository<StakeoutFindId, StakeoutFind, EcologyStakeoutFindTestEntitySource>
        implements JournalRepository.StakeoutFindRepository {

    EcologyStakeoutFindRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<StakeoutFind> getByStakeouts(Set<StakeoutId> stakeouts) {
        observer().arguments("getByStakeouts", i -> i
                .identifierSet(stakeouts, "stakeouts"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(find -> stakeouts.contains(find.stakeoutId()))
                .sorted(Comparator.comparing(find -> NamedValues.value(find.id()).toString()))
                .toList();
    }

    @Override
    public void deleteByStakeout(StakeoutId stakeout) {
        observer().arguments("deleteByStakeout", i -> i
                .entityId(stakeout, "stakeout"))
                .throwWhenInvalid();
        Set<StakeoutFindId> ids = testEntitySource().entityStream()
                .filter(find -> stakeout.equals(find.stakeoutId()))
                .map(StakeoutFind::id)
                .collect(Collectors.toSet());
        testEntitySource().delete(ids);
    }
}
