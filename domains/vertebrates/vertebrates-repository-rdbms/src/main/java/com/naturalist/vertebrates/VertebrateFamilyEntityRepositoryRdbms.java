package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for the {@link VertebrateFamily} rank record. The upward reference to {@link VertebrateOrder}
 * is stored as {@code order_id}, resolved from the order name by the mapper's nested-select on write
 * and recovered by JOIN on read; a family whose order is absent inserts zero rows, which the adapter
 * turns into a loud {@link EntityNotFoundException}. Reads assemble the parent with its
 * {@code commonNames} loaded in one batched query keyed on the family-name set — no N+1.
 *
 * <p>Each write spans several tables, so it runs through {@link VertebrateFamilyTransaction} as one
 * transaction.
 */
@DomainService
class VertebrateFamilyEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateFamilyName, VertebrateFamily>
        implements VertebrateRepository.FamilyRepository {

    private final VertebrateFamilyMapper mapper;
    private final VertebrateFamilyTransaction transaction;

    VertebrateFamilyEntityRepositoryRdbms(VertebrateFamilyMapper mapper, VertebrateFamilyTransaction transaction) {
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<VertebrateFamily> doGetByName(VertebrateFamilyName name) {
        VertebrateFamilyDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<VertebrateFamily> doGetByNameSet(Set<VertebrateFamilyName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(VertebrateFamilyName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<VertebrateFamily> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateFamilyDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<VertebrateFamilyDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<VertebrateFamily> content = assemble(parents, names);

        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (request.lookahead() > 0 && immediateMore) {
            int window = request.lookahead() * pageSize + 1;
            int beyond = mapper.countInWindow(request.offset() + pageSize, window);
            pagesAheadKnown = Math.min(request.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > request.lookahead() * pageSize;
        } else if (request.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    @Override
    protected void doInsert(VertebrateFamily entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(VertebrateFamily entity) {
        transaction.update(entity);
    }

    @Override
    protected VertebrateFamily doSave(VertebrateFamily entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<VertebrateFamily> getByOrderName(VertebrateOrderName orderName) {
        observer().arguments("getByOrderName", i -> i.entityName(orderName, "orderName"))
                .throwWhenInvalid();
        List<VertebrateFamilyDbo> parents = mapper.selectByOrderName(NamedValues.value(orderName));
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    @Override
    public List<VertebrateFamily> getByOrderNames(Set<VertebrateOrderName> orderNames) {
        observer().arguments("getByOrderNames", i -> i.entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        if (orderNames.isEmpty()) return List.of();
        Set<String> orderSlugs = orderNames.stream().map(VertebrateOrderName::value).collect(Collectors.toSet());
        List<VertebrateFamilyDbo> parents = mapper.selectByOrderNames(orderSlugs);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    /** Assemble records from parent rows + one batched common-name load. */
    private List<VertebrateFamily> assemble(List<VertebrateFamilyDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();
        Map<String, Set<CommonName>> commonNames = mapper.selectCommonNames(names).stream()
                .collect(Collectors.groupingBy(cn -> cn.familyName,
                        Collectors.mapping(VertebrateFamilyCommonNameDbo::toCommonName, Collectors.toSet())));
        return parents.stream()
                .map(p -> p.toEntity(commonNames.getOrDefault(p.name, Set.of())))
                .toList();
    }

    @Override
    public List<VertebrateFamily> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return List.of();
        Set<String> ids = pages.stream().map(p -> NamedValues.value(p)).collect(Collectors.toSet());
        List<VertebrateFamilyDbo> parents = mapper.selectByEolPages(ids);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }
}
