package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.InheritedTraitCollection;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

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

    @Override
    public InheritedTraitCollection getByPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer().forMethod("getByPages");
        methodObserver.arguments(i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        for (EolPageId page : pages) {
            methodObserver.arguments(i -> i.namedValue(page, "pages"))
                    .throwWhenInvalid();
        }
        // one pass over the links, as the one select it stands for: by page, then trait name
        return InheritedTraitCollection.of(testEntitySource().entityStream()
                .filter(link -> pages.contains(link.page()))
                .sorted(Comparator.<EolInheritedTrait, String>comparing(link -> NamedValues.value(link.page()))
                        .thenComparing(link -> NamedValues.value(link.trait()),
                                Comparator.nullsLast(Comparator.<String>naturalOrder())))
                .toList());
    }
}
