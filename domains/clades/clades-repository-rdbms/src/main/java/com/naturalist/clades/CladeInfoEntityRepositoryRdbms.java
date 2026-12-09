package com.naturalist.clades;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link CladeInfo}. Reads assemble the parent rows with their lower boundaries, loaded in one
 * batched query keyed on the clade-name set, so any read costs two selects, not two per clade. Writes persist the
 * parent then its lower boundaries; an update replaces them wholesale. Each write spans two tables, so it runs through
 * {@link CladeInfoTransaction} as one transaction.
 */
@DomainService
class CladeInfoEntityRepositoryRdbms
        extends AbstractEntityRepository<CladeName, CladeInfo>
        implements CladeRepository.InfoRepository {

    private final CladeInfoMapper mapper;
    private final CladeInfoTransaction transaction;

    CladeInfoEntityRepositoryRdbms(CladeInfoMapper mapper, CladeInfoTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    public List<CladeInfo> getByEolNodes(Set<EolPageId> nodes) {
        observer().arguments("getByEolNodes", i -> {
            i.notNull(nodes, "nodes");
            if (nodes != null) {
                nodes.forEach(node -> i.namedValue(node, "nodes"));
            }
        })
                .throwWhenInvalid();
        if (nodes.isEmpty()) return List.of();
        Set<String> values = nodes.stream().map(EolPageId::value).collect(Collectors.toSet());
        List<CladeInfoDbo> parents = mapper.selectByEolNodes(values);
        return assemble(parents, parents.stream().map(p -> p.name).collect(Collectors.toSet()));
    }

    @Override
    protected Optional<CladeInfo> doGetByName(CladeName name) {
        CladeInfoDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).getFirst());
    }

    @Override
    protected List<CladeInfo> doGetByNameSet(Set<CladeName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(CladeName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<CladeInfo> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<CladeInfoDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<CladeInfoDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<CladeInfo> content = assemble(parents, names);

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
    protected void doInsert(CladeInfo entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(CladeInfo entity) {
        transaction.update(entity);
    }

    @Override
    protected CladeInfo doSave(CladeInfo entity) {
        transaction.save(entity);
        return entity;
    }

    /** Assemble records from parent rows + one batched load of their lower boundaries. */
    private List<CladeInfo> assemble(List<CladeInfoDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();
        Map<String, Set<EolPageId>> lower = mapper.selectLowerBoundaries(names).stream()
                .collect(Collectors.groupingBy(lb -> lb.cladeName,
                        Collectors.mapping(CladeLowerBoundaryDbo::toEolPageId, Collectors.toSet())));
        return parents.stream()
                .map(p -> p.toEntity(lower.getOrDefault(p.name, Set.of())))
                .toList();
    }
}
