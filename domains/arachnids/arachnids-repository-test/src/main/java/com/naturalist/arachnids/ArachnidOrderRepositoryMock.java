package com.naturalist.arachnids;

import com.naturalist.data.AbstractTestEntityRepository;
import java.util.Set;
import java.util.List;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class ArachnidOrderRepositoryMock
        extends AbstractTestEntityRepository<ArachnidOrderName, ArachnidOrder, ArachnidOrderTestEntitySource>
        implements ArachnidRepository.OrderRepository {

    ArachnidOrderRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<ArachnidOrder> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
