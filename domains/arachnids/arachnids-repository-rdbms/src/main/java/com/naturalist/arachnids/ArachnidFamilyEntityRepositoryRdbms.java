package com.naturalist.arachnids;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for the {@link ArachnidFamily} rank record. The upward reference to {@link ArachnidOrder}
 * is stored as {@code order_id}, resolved from the order name by the mapper's nested-select on write
 * and recovered by JOIN on read; a family whose order is absent inserts zero rows, which the adapter
 * turns into a loud {@link EntityNotFoundException}. Reads assemble the parent with its
 * {@code commonNames} loaded in one batched query keyed on the family-name set — no N+1.
 *
 * <p>Each write spans several tables, so it runs through {@link ArachnidFamilyTransaction} as one
 * transaction.
 */
@DomainService
class ArachnidFamilyEntityRepositoryRdbms
        extends AbstractEntityRepository<ArachnidFamilyName, ArachnidFamily>
        implements ArachnidRepository.FamilyRepository {

    private final ArachnidFamilyMapper mapper;
    private final ArachnidFamilyTransaction transaction;

    ArachnidFamilyEntityRepositoryRdbms(ArachnidFamilyMapper mapper, ArachnidFamilyTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<ArachnidFamily> doGetByName(ArachnidFamilyName name) {
        ArachnidFamilyDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<ArachnidFamily> doGetByNameSet(Set<ArachnidFamilyName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(ArachnidFamilyName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<ArachnidFamily> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ArachnidFamilyDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ArachnidFamilyDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<ArachnidFamily> content = assemble(parents, names);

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
    protected void doInsert(ArachnidFamily entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(ArachnidFamily entity) {
        transaction.update(entity);
    }

    @Override
    protected ArachnidFamily doSave(ArachnidFamily entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<ArachnidFamily> getByOrderName(ArachnidOrderName orderName) {
        observer().arguments("getByOrderName", i -> i.entityName(orderName, "orderName"))
                .throwWhenInvalid();
        List<ArachnidFamilyDbo> parents = mapper.selectByOrderName(NamedValues.value(orderName));
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    @Override
    public List<ArachnidFamily> getByOrderNames(Set<ArachnidOrderName> orderNames) {
        observer().arguments("getByOrderNames", i -> i.entityNameCollection(orderNames, "orderNames"))
                .throwWhenInvalid();
        if (orderNames.isEmpty()) return List.of();
        Set<String> orderSlugs = orderNames.stream().map(ArachnidOrderName::value).collect(Collectors.toSet());
        List<ArachnidFamilyDbo> parents = mapper.selectByOrderNames(orderSlugs);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    @Override
    public List<ArachnidFamily> getByEolPages(Set<EolPageId> pages) {
        observer().arguments("getByEolPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return List.of();
        Set<String> ids = pages.stream().map(p -> NamedValues.value(p)).collect(Collectors.toSet());
        List<ArachnidFamilyDbo> parents = mapper.selectByEolPages(ids);
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        return assemble(parents, names);
    }

    /** Assemble records from parent rows + one batched common-name load. */
    private List<ArachnidFamily> assemble(List<ArachnidFamilyDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();
        Map<String, Set<CommonName>> commonNames = mapper.selectCommonNames(names).stream()
                .collect(Collectors.groupingBy(cn -> cn.familyName,
                        Collectors.mapping(ArachnidFamilyCommonNameDbo::toCommonName, Collectors.toSet())));
        return parents.stream()
                .map(p -> p.toEntity(commonNames.getOrDefault(p.name, Set.of())))
                .toList();
    }
}
