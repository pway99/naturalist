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

/**
 * RDBMS adapter for {@link EolResource}, stored in {@code eol_traits.resource} under EOL's own resource id. A
 * duplicate id or name is a {@link PrimaryKeyConstraintException}.
 */
@DomainService
class EolTraitResourceEntityRepositoryRdbms
        extends AbstractEntityRepository<EolResourceName, EolResource>
        implements EolTraitRepository.ResourceRepository {

    private final EolTraitResourceMapper mapper;

    EolTraitResourceEntityRepositoryRdbms(EolTraitResourceMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<EolResource> doGetByName(EolResourceName name) {
        return Optional.ofNullable(mapper.selectBySlug(NamedValues.value(name))).map(EolTraitResourceDbo::toEntity);
    }

    @Override
    protected List<EolResource> doGetByNameSet(Set<EolResourceName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolResourceName::value).collect(Collectors.toSet());
        return mapper.selectBySlugSet(slugs).stream().map(EolTraitResourceDbo::toEntity).toList();
    }

    @Override
    protected Page<EolResource> doGetPage(PageRequest request) {
        List<EolResource> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolTraitResourceDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolResource entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolTraitResourceDbo dbo = EolTraitResourceDbo.from(entity);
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
    protected void doUpdate(EolResource entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolTraitResourceDbo dbo = EolTraitResourceDbo.from(entity);
        Integer updated;
        try {
            updated = mapper.updateBySlug(dbo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver.state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected EolResource doSave(EolResource entity) {
        if (mapper.selectBySlug(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
