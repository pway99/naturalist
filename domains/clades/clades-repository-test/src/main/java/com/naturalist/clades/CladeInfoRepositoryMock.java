package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

import java.util.List;
import java.util.Set;

/** In-memory {@link CladeRepository.InfoRepository} backed by {@link CladeInfoTestEntitySource}. */
@MockDomainService
class CladeInfoRepositoryMock
        extends AbstractTestEntityRepository<CladeName, CladeInfo, CladeInfoTestEntitySource>
        implements CladeRepository.InfoRepository {

    CladeInfoRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<CladeInfo> getByEolNodes(Set<EolPageId> nodes) {
        observer().arguments("getByEolNodes", i -> {
            i.notNull(nodes, "nodes");
            if (nodes != null) {
                nodes.forEach(node -> i.namedValue(node, "nodes"));
            }
        })
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(c -> c.placement() != null
                        && c.placement().nodes().stream().anyMatch(nodes::contains))
                .toList();
    }
}
