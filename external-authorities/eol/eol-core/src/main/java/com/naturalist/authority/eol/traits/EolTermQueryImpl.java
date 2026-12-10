package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TermCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;

import java.util.Set;
import java.util.stream.Collectors;

@DomainService
class EolTermQueryImpl
        extends AbstractEntityQuery<EolTermName, EolTerm, TermCollection, EolTraitRepository.TermRepository>
        implements EolTraitQuery.TermQuery {

    EolTermQueryImpl(EolTraitRepository.TermRepository repository) {
        super(repository);
    }

    @Override
    public TermCollection findByNameSet(Set<EolTermName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return TermCollection.of(repository().getByEntityNameSet(names));
    }

    /** One select: a term's name is derived from its URI. */
    @Override
    public TermCollection byUris(Set<EolTermUri> uris) {
        MethodObserver methodObserver = observer().forMethod("byUris");
        methodObserver.arguments(i -> i
                .notNull(uris, "uris")
                .noNullElements(uris, "uris"))
                .throwWhenInvalid();
        for (EolTermUri uri : uris) {
            methodObserver.arguments(i -> i.namedValue(uri, "uris"))
                    .throwWhenInvalid();
        }
        if (uris.isEmpty()) {
            return TermCollection.empty();
        }
        Set<EolTermName> names = uris.stream().map(EolTermName::forUri).collect(Collectors.toSet());
        return TermCollection.of(repository().getByEntityNameSet(names).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "term")))
                .toList());
    }
}
