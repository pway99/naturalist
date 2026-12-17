package com.naturalist.insects;

import com.naturalist.data.AbstractTestEntityRepository;
import java.util.Set;
import java.util.List;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;

@MockDomainService
class InsectOrderRepositoryMock
        extends AbstractTestEntityRepository<InsectOrderName, InsectOrderInfo, InsectOrderTestEntitySource>
        implements InsectRepository.OrderRepository {

    InsectOrderRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public List<InsectOrderInfo> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(r -> r.eolPage() != null && pages.contains(r.eolPage()))
                .toList();
    }
}
