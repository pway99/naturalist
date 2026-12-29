package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for the {@link VertebrateOrder} rank record — a {@code NamedEntity} at the top of the
 * vertebrate Linnaean chain, so it has no upward FK. Reads assemble the parent row with its
 * {@code commonNames} loaded in one batched query keyed on the order-name set, so a page of orders
 * costs two selects, not two-per-order — no N+1. Writes persist the parent then its common-name
 * children; an update replaces the child rows wholesale.
 *
 * <p>Each write spans several tables, so it runs through {@link VertebrateOrderTransaction} as one
 * transaction.
 */
@DomainService
class VertebrateOrderEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateOrderName, VertebrateOrder>
        implements VertebrateRepository.OrderRepository {

    private final VertebrateOrderMapper mapper;
    private final VertebrateOrderTransaction transaction;

    VertebrateOrderEntityRepositoryRdbms(VertebrateOrderMapper mapper, VertebrateOrderTransaction transaction) {
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<VertebrateOrder> doGetByName(VertebrateOrderName name) {
        VertebrateOrderDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<VertebrateOrder> doGetByNameSet(Set<VertebrateOrderName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(VertebrateOrderName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<VertebrateOrder> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateOrderDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<VertebrateOrderDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<VertebrateOrder> content = assemble(parents, names);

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
    protected void doInsert(VertebrateOrder entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(VertebrateOrder entity) {
        transaction.update(entity);
    }

    @Override
    protected VertebrateOrder doSave(VertebrateOrder entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<VertebrateOrder> getByGroup(VertebrateGroup group) {
        observer().arguments("getByGroup", i -> i
                .notNull(group, "group"))
                .throwWhenInvalid();
        List<VertebrateOrderDbo> parents = mapper.selectByGroup(group.name());
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    /** Assemble records from parent rows + one batched common-name load. */
    private List<VertebrateOrder> assemble(List<VertebrateOrderDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();
        Map<String, Set<CommonName>> commonNames = mapper.selectCommonNames(names).stream()
                .collect(Collectors.groupingBy(cn -> cn.orderName,
                        Collectors.mapping(VertebrateOrderCommonNameDbo::toCommonName, Collectors.toSet())));
        return parents.stream()
                .map(p -> p.toEntity(commonNames.getOrDefault(p.name, Set.of())))
                .toList();
    }

    @Override
    public List<VertebrateOrder> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return List.of();
        Set<String> ids = pages.stream().map(p -> NamedValues.value(p)).collect(Collectors.toSet());
        List<VertebrateOrderDbo> parents = mapper.selectByEolPages(ids);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }
}
