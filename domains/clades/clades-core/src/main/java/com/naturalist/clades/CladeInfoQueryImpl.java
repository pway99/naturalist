package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeEntityCollections.InfoCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;

import java.util.Set;

@DomainService
class CladeInfoQueryImpl
        extends AbstractEntityQuery<CladeName, CladeInfo, InfoCollection, CladeRepository.InfoRepository>
        implements CladeQuery.InfoQuery {

    CladeInfoQueryImpl(CladeRepository.InfoRepository repository) {
        super(repository);
    }

    @Override
    public InfoCollection findByNameSet(Set<CladeName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return InfoCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public InfoCollection touchingEolNodes(Set<EolPageId> nodes) {
        observer().arguments("touchingEolNodes", i -> {
            i.notNull(nodes, "nodes");
            if (nodes != null) {
                nodes.forEach(node -> i.namedValue(node, "nodes"));
            }
        })
                .throwWhenInvalid();
        if (nodes.isEmpty()) {
            return InfoCollection.empty();
        }
        return InfoCollection.of(repository().getByEolNodes(nodes));
    }
}
