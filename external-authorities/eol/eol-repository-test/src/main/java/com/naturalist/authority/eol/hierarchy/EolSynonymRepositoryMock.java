package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@MockDomainService
class EolSynonymRepositoryMock
        extends AbstractTestEntityRepository<EolSynonymName, EolSynonym, EolSynonymTestEntitySource>
        implements EolHierarchyRepository.SynonymRepository {

    EolSynonymRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<EolSynonym> getBySearchName(EolSearchName name, @Nullable EolRank rank) {
        observer().arguments("getBySearchName", i -> i
                .namedValue(name, "name")
                .namedValueOrNull(rank, "rank"))
                .throwWhenInvalid();
        String key = name.matchKey();
        return testEntitySource().entityStream()
                .filter(synonym -> EolSearchName.of(synonym.canonicalName()).matchKey().equals(key))
                .filter(synonym -> rank == null || rank.equals(synonym.rank()))
                .toList();
    }

    @Override
    public List<EolSynonym> getBySearchNames(Set<EolSearchName> names) {
        MethodObserver methodObserver = observer().forMethod("getBySearchNames");
        methodObserver.arguments(i -> i
                .notNull(names, "names")
                .noNullElements(names, "names"))
                .throwWhenInvalid();
        for (EolSearchName name : names) {
            methodObserver.arguments(i -> i.namedValue(name, "names"))
                    .throwWhenInvalid();
        }
        if (names.isEmpty()) {
            return List.of();
        }
        Set<String> keys = names.stream().map(EolSearchName::matchKey).collect(Collectors.toSet());
        return testEntitySource().entityStream()
                .filter(synonym -> keys.contains(EolSearchName.of(synonym.canonicalName()).matchKey()))
                .toList();
    }

    @Override
    public Page<EolSynonym> getByAcceptedTaxon(EolTaxonName accepted, PageRequest request) {
        observer().arguments("getByAcceptedTaxon", i -> i
                .entityName(accepted, "accepted")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<EolSynonym> synonyms = testEntitySource().entityStream()
                .filter(synonym -> accepted.equals(synonym.acceptedTaxon()))
                .sorted(Comparator.comparing(EolSynonym::canonicalName, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(synonym -> NamedValues.value(synonym.name())))
                .toList();
        return EolMockPaging.pageOf(synonyms, request);
    }
}
