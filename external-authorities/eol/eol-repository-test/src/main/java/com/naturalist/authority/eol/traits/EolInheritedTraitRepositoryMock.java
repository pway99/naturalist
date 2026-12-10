package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.NamedValues;

import java.util.Comparator;
import java.util.List;

@MockDomainService
class EolInheritedTraitRepositoryMock
        extends AbstractTestEntityRepository<EolInheritedTraitName, EolInheritedTrait, EolInheritedTraitTestEntitySource>
        implements EolTraitRepository.InheritedTraitRepository {

    EolInheritedTraitRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<EolInheritedTrait> getByPage(EolPageId page) {
        observer().arguments("getByPage", i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(link -> page.equals(link.page()))
                .sorted(Comparator.comparing(link -> NamedValues.value(link.trait()),
                        Comparator.nullsLast(Comparator.<String>naturalOrder())))
                .toList();
    }
}
