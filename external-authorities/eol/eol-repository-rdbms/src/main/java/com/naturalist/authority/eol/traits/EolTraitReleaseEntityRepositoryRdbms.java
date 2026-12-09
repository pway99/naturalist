package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.hierarchy.EolPaging;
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

/** RDBMS adapter for {@link EolTraitRelease}, stored in {@code eol_traits.release}. */
@DomainService
class EolTraitReleaseEntityRepositoryRdbms
        extends AbstractEntityRepository<EolTraitReleaseName, EolTraitRelease>
        implements EolTraitRepository.ReleaseRepository {

    private final EolTraitReleaseMapper mapper;

    EolTraitReleaseEntityRepositoryRdbms(EolTraitReleaseMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<EolTraitRelease> doGetByName(EolTraitReleaseName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(EolTraitReleaseDbo::toEntity);
    }

    @Override
    protected List<EolTraitRelease> doGetByNameSet(Set<EolTraitReleaseName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolTraitReleaseName::value).collect(Collectors.toSet());
        return mapper.selectByNameSet(slugs).stream().map(EolTraitReleaseDbo::toEntity).toList();
    }

    @Override
    protected Page<EolTraitRelease> doGetPage(PageRequest request) {
        List<EolTraitRelease> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolTraitReleaseDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolTraitRelease entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolTraitReleaseDbo dbo = EolTraitReleaseDbo.from(entity);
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
    protected void doUpdate(EolTraitRelease entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolTraitReleaseDbo dbo = EolTraitReleaseDbo.from(entity);
        Integer updated;
        try {
            updated = mapper.updateByName(dbo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver.state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected EolTraitRelease doSave(EolTraitRelease entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public Optional<EolTraitRelease> getCurrent() {
        return Optional.ofNullable(mapper.selectCurrent()).map(EolTraitReleaseDbo::toEntity);
    }
}
