package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link EolSynonym}, stored in {@code eol_hierarchy.synonym}. The accepted taxon is stored as
 * {@code accepted_id}, resolved from its name by the mapper on write and recovered by JOIN on read; a synonym
 * whose accepted taxon is absent inserts zero rows, which the adapter turns into {@link EntityNotFoundException}.
 */
@DomainService
class EolSynonymEntityRepositoryRdbms
        extends AbstractEntityRepository<EolSynonymName, EolSynonym>
        implements EolHierarchyRepository.SynonymRepository {

    private final EolSynonymMapper mapper;

    EolSynonymEntityRepositoryRdbms(EolSynonymMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<EolSynonym> doGetByName(EolSynonymName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(EolSynonymDbo::toEntity);
    }

    @Override
    protected List<EolSynonym> doGetByNameSet(Set<EolSynonymName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolSynonymName::value).collect(Collectors.toSet());
        return mapper.selectByNameSet(slugs).stream().map(EolSynonymDbo::toEntity).toList();
    }

    @Override
    protected Page<EolSynonym> doGetPage(PageRequest request) {
        List<EolSynonym> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolSynonymDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolSynonym entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolSynonymDbo dbo = EolSynonymDbo.from(entity);
        Integer inserted;
        try {
            inserted = mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        // No row inserted: the referenced accepted taxon is absent.
        methodObserver.state(i -> i.atLeast(inserted, 1, "acceptedTaxonExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected void doUpdate(EolSynonym entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolSynonymDbo dbo = EolSynonymDbo.from(entity);
        Integer updated;
        try {
            updated = mapper.updateBySynonymId(dbo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver.state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected EolSynonym doSave(EolSynonym entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<EolSynonym> getBySearchName(EolSearchName name, @Nullable EolRank rank) {
        observer().arguments("getBySearchName", i -> i
                .namedValue(name, "name")
                .namedValueOrNull(rank, "rank"))
                .throwWhenInvalid();
        return mapper.selectBySearchName(name.matchKey(), rank == null ? null : NamedValues.value(rank)).stream()
                .map(EolSynonymDbo::toEntity).toList();
    }

    @Override
    public List<EolSynonym> getBySearchNames(Set<EolSearchName> names) {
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
        return mapper.selectBySearchNames(keys).stream().map(EolSynonymDbo::toEntity).toList();
    }

    @Override
    public Page<EolSynonym> getByAcceptedTaxon(EolTaxonName accepted, PageRequest request) {
        observer().arguments("getByAcceptedTaxon", i -> i
                .entityName(accepted, "accepted")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String acceptedName = NamedValues.value(accepted);
        List<EolSynonym> fetched = mapper.selectByAcceptedTaxon(acceptedName, request.pageSize() + 1, request.offset())
                .stream().map(EolSynonymDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request,
                (skip, window) -> mapper.countByAcceptedTaxonInWindow(acceptedName, skip, window));
    }
}
