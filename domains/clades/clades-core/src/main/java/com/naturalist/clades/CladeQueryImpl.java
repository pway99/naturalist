package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.clades.CladeEntityCollections.InfoCollection;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** The clades namespace query: the entity queries, and whole clades assembled by {@link CladeFactory}. */
@DomainService
class CladeQueryImpl implements CladeQuery {

    private static final Observer observer = Observer.forClass(CladeQueryImpl.class);

    private final InfoQuery infoQuery;
    private final ReferenceQuery referenceQuery;
    private final CladeFactory factory;

    CladeQueryImpl(InfoQuery infoQuery, ReferenceQuery referenceQuery) {
        this.infoQuery = Objects.requireNonNull(infoQuery, "infoQuery");
        this.referenceQuery = Objects.requireNonNull(referenceQuery, "referenceQuery");
        this.factory = new CladeFactory(referenceQuery);
    }

    @Override
    public InfoQuery infos() {
        return infoQuery;
    }

    @Override
    public ReferenceQuery references() {
        return referenceQuery;
    }

    @Override
    public Optional<Clade> getByName(CladeName name) {
        observer.arguments("getByName", i -> i.entityName(name, "name"))
                .throwWhenInvalid();
        return infoQuery.getByName(name).map(info -> factory.assemble(InfoCollection.of(List.of(info))).getFirst());
    }

    @Override
    public CladeCollection touchingEolNodes(Set<EolPageId> nodes) {
        return CladeCollection.of(factory.assemble(infoQuery.touchingEolNodes(nodes)));
    }
}
