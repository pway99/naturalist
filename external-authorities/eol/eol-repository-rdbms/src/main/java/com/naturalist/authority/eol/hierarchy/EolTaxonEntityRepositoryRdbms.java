package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link EolTaxon}, stored in {@code eol_hierarchy.taxon}. The parent is stored as
 * {@code parent_id}, resolved from the parent's name by the mapper on write and recovered by JOIN on read; a taxon
 * whose parent is absent inserts zero rows, which the adapter turns into {@link EntityNotFoundException}. A
 * lineage is one recursive select, and a lineage that never reaches a root is a parent cycle, which is refused.
 */
@DomainService
class EolTaxonEntityRepositoryRdbms
        extends AbstractEntityRepository<EolTaxonName, EolTaxon>
        implements EolHierarchyRepository.TaxonRepository {

    private final EolTaxonMapper mapper;

    EolTaxonEntityRepositoryRdbms(EolTaxonMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<EolTaxon> doGetByName(EolTaxonName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(EolTaxonDbo::toEntity);
    }

    @Override
    protected List<EolTaxon> doGetByNameSet(Set<EolTaxonName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolTaxonName::value).collect(Collectors.toSet());
        return mapper.selectByNameSet(slugs).stream().map(EolTaxonDbo::toEntity).toList();
    }

    @Override
    protected Page<EolTaxon> doGetPage(PageRequest request) {
        List<EolTaxon> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolTaxonDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolTaxon entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolTaxonDbo dbo = EolTaxonDbo.from(entity);
        Integer inserted;
        try {
            inserted = mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e, "taxon_page_id")) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "pageId", dbo.pageId);
            }
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        // No row inserted: the referenced parent is absent.
        methodObserver.state(i -> i.atLeast(inserted, 1, "parentExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected void doUpdate(EolTaxon entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolTaxonDbo dbo = EolTaxonDbo.from(entity);
        // A named parent that is absent would update no row, which would read as a missing taxon.
        boolean parentExists = dbo.parentTaxonId == null || mapper.selectByName(dbo.parentTaxonId) != null;
        methodObserver.state(i -> i.isTrue(parentExists, "parentExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        Integer updated;
        try {
            updated = mapper.updateByTaxonId(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e, "taxon_page_id")) {
                methodObserver.noticeError("sqlUpdate", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "pageId", dbo.pageId);
            }
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver.state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected EolTaxon doSave(EolTaxon entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public Optional<EolTaxon> getByPageId(EolPageId pageId) {
        observer().arguments("getByPageId", i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return Optional.ofNullable(mapper.selectByPageId(Long.valueOf(NamedValues.value(pageId)))).map(EolTaxonDbo::toEntity);
    }

    @Override
    public List<EolTaxon> getByPageIds(Set<EolPageId> pageIds) {
        MethodObserver methodObserver = observer().forMethod("getByPageIds");
        methodObserver.arguments(i -> i
                .notNull(pageIds, "pageIds")
                .noNullElements(pageIds, "pageIds"))
                .throwWhenInvalid();
        for (EolPageId pageId : pageIds) {
            methodObserver.arguments(i -> i.namedValue(pageId, "pageIds"))
                    .throwWhenInvalid();
        }
        if (pageIds.isEmpty()) return List.of();
        Set<Long> ids = pageIds.stream().map(id -> Long.valueOf(NamedValues.value(id))).collect(Collectors.toSet());
        return mapper.selectByPageIds(ids).stream().map(EolTaxonDbo::toEntity).toList();
    }

    @Override
    public List<EolTaxon> getLineage(EolTaxonName name) {
        observer().arguments("getLineage", i -> i.entityName(name, "name"))
                .throwWhenInvalid();
        return lineageOf(mapper.selectLineageByName(NamedValues.value(name)));
    }

    @Override
    public List<EolTaxon> getLineageByPageId(EolPageId pageId) {
        observer().arguments("getLineageByPageId", i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return lineageOf(mapper.selectLineageByPageId(Long.valueOf(NamedValues.value(pageId))));
    }

    @Override
    public Map<EolPageId, List<EolTaxon>> getLineagesByPageIds(Set<EolPageId> pageIds) {
        MethodObserver methodObserver = observer().forMethod("getLineagesByPageIds");
        methodObserver.arguments(i -> i
                .notNull(pageIds, "pageIds")
                .noNullElements(pageIds, "pageIds"))
                .throwWhenInvalid();
        for (EolPageId pageId : pageIds) {
            methodObserver.arguments(i -> i.namedValue(pageId, "pageIds"))
                    .throwWhenInvalid();
        }
        Map<EolPageId, List<EolTaxon>> lineages = new LinkedHashMap<>();
        if (pageIds.isEmpty()) return lineages;
        Set<Long> ids = pageIds.stream().map(id -> Long.valueOf(NamedValues.value(id))).collect(Collectors.toSet());
        Map<Long, List<EolTaxonDbo>> grouped = new LinkedHashMap<>();
        for (EolTaxonDbo row : mapper.selectLineagesByPageIds(ids)) {
            grouped.computeIfAbsent(row.startPageId, key -> new ArrayList<>()).add(row);
        }
        Observer lineageObserver = observer();
        for (Map.Entry<Long, List<EolTaxonDbo>> group : grouped.entrySet()) {
            lineages.put(EolPageId.of(String.valueOf(group.getKey())), Lineages.lineageOf(lineageObserver, group.getValue()));
        }
        return lineages;
    }

    @Override
    public Page<EolTaxon> getChildren(EolTaxonName parent, PageRequest request) {
        observer().arguments("getChildren", i -> i
                .entityName(parent, "parent")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String parentName = NamedValues.value(parent);
        List<EolTaxon> fetched = mapper.selectChildren(parentName, request.pageSize() + 1, request.offset()).stream()
                .map(EolTaxonDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, (skip, window) -> mapper.countChildrenInWindow(parentName, skip, window));
    }

    @Override
    public Map<EolPageId, Integer> countChildrenByPageIds(Set<EolPageId> parents) {
        MethodObserver methodObserver = observer().forMethod("countChildrenByPageIds");
        methodObserver.arguments(i -> i
                .notNull(parents, "parents")
                .noNullElements(parents, "parents"))
                .throwWhenInvalid();
        for (EolPageId parent : parents) {
            methodObserver.arguments(i -> i.namedValue(parent, "parents"))
                    .throwWhenInvalid();
        }
        Map<EolPageId, Integer> counts = new LinkedHashMap<>();
        if (parents.isEmpty()) return counts;
        Set<Long> ids = parents.stream().map(id -> Long.valueOf(NamedValues.value(id))).collect(Collectors.toSet());
        for (EolChildCount row : mapper.selectChildCounts(ids)) {
            counts.put(EolPageId.of(String.valueOf(row.pageId)), row.children);
        }
        return counts;
    }

    @Override
    public int countChildren(EolTaxonName parent) {
        observer().arguments("countChildren", i -> i
                .entityName(parent, "parent"))
                .throwWhenInvalid();
        return mapper.countChildren(NamedValues.value(parent));
    }

    @Override
    public List<EolTaxon> getBySearchName(EolSearchName name, @Nullable EolRank rank) {
        observer().arguments("getBySearchName", i -> i
                .namedValue(name, "name")
                .namedValueOrNull(rank, "rank"))
                .throwWhenInvalid();
        return mapper.selectBySearchName(name.matchKey(), rank == null ? null : NamedValues.value(rank)).stream()
                .map(EolTaxonDbo::toEntity).toList();
    }

    @Override
    public List<EolTaxon> getBySearchNames(Set<EolSearchName> names) {
        MethodObserver methodObserver = observer().forMethod("getBySearchNames");
        methodObserver.arguments(i -> i
                .notNull(names, "names")
                .noNullElements(names, "names"))
                .throwWhenInvalid();
        for (EolSearchName name : names) {
            methodObserver.arguments(i -> i.namedValue(name, "names"))
                    .throwWhenInvalid();
        }
        if (names.isEmpty()) return List.of();
        Set<String> keys = names.stream().map(EolSearchName::matchKey).collect(Collectors.toSet());
        return mapper.selectBySearchNames(keys).stream().map(EolTaxonDbo::toEntity).toList();
    }

    @Override
    public Map<EolTaxonName, List<EolTaxon>> getLineages(Set<EolTaxonName> names) {
        observer().arguments("getLineages", i -> i
                .entityNameCollection(names, "names"))
                .throwWhenInvalid();
        Map<EolTaxonName, List<EolTaxon>> lineages = new LinkedHashMap<>();
        if (names.isEmpty()) return lineages;
        Set<String> slugs = names.stream().map(EolTaxonName::value).collect(Collectors.toSet());
        Map<String, List<EolTaxonDbo>> grouped = new LinkedHashMap<>();
        for (EolTaxonDbo row : mapper.selectLineagesByNames(slugs)) {
            grouped.computeIfAbsent(row.startTaxonId, key -> new ArrayList<>()).add(row);
        }
        Observer lineageObserver = observer();
        for (Map.Entry<String, List<EolTaxonDbo>> group : grouped.entrySet()) {
            lineages.put(EolTaxonName.of(group.getKey()), Lineages.lineageOf(lineageObserver, group.getValue()));
        }
        return lineages;
    }

    private List<EolTaxon> lineageOf(List<EolTaxonDbo> rootFirst) {
        return Lineages.lineageOf(observer(), rootFirst);
    }

    /**
     * The rows of a lineage, root first. The select stops at depth 200, so a first row that still has a parent
     * means the stored parents form a cycle: that is refused, and the cut-off lineage is never returned. A plain
     * helper, not a repository method, so the batched read may call it per page id.
     */
    private static final class Lineages {

        private Lineages() {
        }

        static List<EolTaxon> lineageOf(Observer observer, List<EolTaxonDbo> rootFirst) {
            boolean lineageWithinLimit = rootFirst.isEmpty() || rootFirst.getFirst().parentTaxonId == null;
            observer.state("lineageOf", i -> i
                    .isTrue(lineageWithinLimit, "lineageWithinLimit"))
                    .throwWhenInvalid();
            return rootFirst.stream().map(EolTaxonDbo::toEntity).toList();
        }
    }
}
