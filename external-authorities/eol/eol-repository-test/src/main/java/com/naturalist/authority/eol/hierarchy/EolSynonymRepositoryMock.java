package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.List;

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
