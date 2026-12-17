package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for the {@link ArachnidOrder} rank record — a {@code NamedEntity} at the top of the
 * arachnid Linnaean chain, so it has no upward FK. Reads assemble the parent row with its
 * {@code commonNames} loaded in one batched query keyed on the order-name set, so a page of orders
 * costs two selects, not two-per-order — no N+1. Writes persist the parent then its common-name
 * children; an update replaces the child rows wholesale.
 *
 * <p>Each write spans several tables, so it runs through {@link ArachnidOrderTransaction} as one
 * transaction.
 */
@DomainService
class ArachnidOrderEntityRepositoryRdbms
        extends AbstractEntityRepository<ArachnidOrderName, ArachnidOrder>
        implements ArachnidRepository.OrderRepository {

    private final ArachnidOrderMapper mapper;
    private final ArachnidOrderTransaction transaction;

    ArachnidOrderEntityRepositoryRdbms(ArachnidOrderMapper mapper, ArachnidOrderTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<ArachnidOrder> doGetByName(ArachnidOrderName name) {
        ArachnidOrderDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<ArachnidOrder> doGetByNameSet(Set<ArachnidOrderName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(ArachnidOrderName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<ArachnidOrder> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ArachnidOrderDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ArachnidOrderDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<ArachnidOrder> content = assemble(parents, names);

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
    protected void doInsert(ArachnidOrder entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(ArachnidOrder entity) {
        transaction.update(entity);
    }

    @Override
    protected ArachnidOrder doSave(ArachnidOrder entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<ArachnidOrder> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return List.of();
        Set<String> ids = pages.stream().map(p -> NamedValues.value(p)).collect(Collectors.toSet());
        List<ArachnidOrderDbo> parents = mapper.selectByEolPages(ids);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    /** Assemble records from parent rows + one batched common-name load. */
    private List<ArachnidOrder> assemble(List<ArachnidOrderDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();
        Map<String, Set<CommonName>> commonNames = mapper.selectCommonNames(names).stream()
                .collect(Collectors.groupingBy(cn -> cn.orderName,
                        Collectors.mapping(ArachnidOrderCommonNameDbo::toCommonName, Collectors.toSet())));
        return parents.stream()
                .map(p -> p.toEntity(commonNames.getOrDefault(p.name, Set.of())))
                .toList();
    }
}
