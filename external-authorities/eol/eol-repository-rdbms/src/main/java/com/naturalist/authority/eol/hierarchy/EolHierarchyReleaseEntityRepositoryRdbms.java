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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/** RDBMS adapter for {@link EolHierarchyRelease}, stored in {@code eol_hierarchy.release}. */
@DomainService
class EolHierarchyReleaseEntityRepositoryRdbms
        extends AbstractEntityRepository<EolReleaseName, EolHierarchyRelease>
        implements EolHierarchyRepository.ReleaseRepository {

    private final EolHierarchyReleaseMapper mapper;

    EolHierarchyReleaseEntityRepositoryRdbms(EolHierarchyReleaseMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<EolHierarchyRelease> doGetByName(EolReleaseName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(EolHierarchyReleaseDbo::toEntity);
    }

    @Override
    protected List<EolHierarchyRelease> doGetByNameSet(Set<EolReleaseName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolReleaseName::value).collect(Collectors.toSet());
        return mapper.selectByNameSet(slugs).stream().map(EolHierarchyReleaseDbo::toEntity).toList();
    }

    @Override
    protected Page<EolHierarchyRelease> doGetPage(PageRequest request) {
        List<EolHierarchyRelease> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolHierarchyReleaseDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolHierarchyRelease entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolHierarchyReleaseDbo dbo = EolHierarchyReleaseDbo.from(entity);
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
    }

    @Override
    protected void doUpdate(EolHierarchyRelease entity) {
        EolHierarchyReleaseDbo dbo = EolHierarchyReleaseDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        observer().state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected EolHierarchyRelease doSave(EolHierarchyRelease entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public Optional<EolHierarchyRelease> getCurrent() {
        return Optional.ofNullable(mapper.selectCurrent()).map(EolHierarchyReleaseDbo::toEntity);
    }
}
