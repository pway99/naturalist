package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.hierarchy.EolPaging;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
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
 * RDBMS adapter for {@link EolTerm}, stored in {@code eol_traits.term} with its parents in {@code term_parent}. A
 * parent must be written before its children: a parent the table does not hold is a
 * {@link ForeignKeyConstraintException}, as the in-memory store's would be.
 */
@DomainService
class EolTermEntityRepositoryRdbms
        extends AbstractEntityRepository<EolTermName, EolTerm>
        implements EolTraitRepository.TermRepository {

    private final EolTermMapper mapper;

    EolTermEntityRepositoryRdbms(EolTermMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<EolTerm> doGetByName(EolTermName name) {
        return Optional.ofNullable(mapper.selectBySlug(NamedValues.value(name))).map(EolTermDbo::toEntity);
    }

    @Override
    protected List<EolTerm> doGetByNameSet(Set<EolTermName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolTermName::value).collect(Collectors.toSet());
        return mapper.selectBySlugSet(slugs).stream().map(EolTermDbo::toEntity).toList();
    }

    @Override
    protected Page<EolTerm> doGetPage(PageRequest request) {
        List<EolTerm> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolTermDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolTerm entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolTermDbo dbo = EolTermDbo.from(entity);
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
        linkParents(methodObserver, entity, dbo);
    }

    @Override
    protected void doUpdate(EolTerm entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolTermDbo dbo = EolTermDbo.from(entity);
        dbo.id = mapper.selectIdBySlug(dbo.slug);
        methodObserver.state(i -> i.notNull(dbo.id, "termExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        try {
            mapper.updateById(dbo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        try {
            mapper.deleteParents(dbo.id);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlDeleteParents", e, Handling.RETHROWN);
            throw e;
        }
        linkParents(methodObserver, entity, dbo);
    }

    /** Links the written term to its parents; refuses when the table lacks any of them. */
    private void linkParents(MethodObserver methodObserver, EolTerm entity, EolTermDbo dbo) {
        if (dbo.parentUris.isEmpty()) return;
        int linked = mapper.insertParents(dbo.id, dbo.parentUris);
        methodObserver.state(i -> i.isTrue(linked == dbo.parentUris.size(), "parentsKnown"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "parents", entity.parents()));
    }

    @Override
    protected EolTerm doSave(EolTerm entity) {
        if (mapper.selectIdBySlug(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
