package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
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

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link EolInheritedTrait}, stored in {@code eol_traits.inferred} as {@code (page_id, trait_id)}.
 * The link's name is derived from its parts on read and never stored; a lookup splits it back into them. A link to a
 * record the table does not hold inserts no row, which the adapter refuses as a {@link ForeignKeyConstraintException}.
 */
@DomainService
class EolInheritedTraitEntityRepositoryRdbms
        extends AbstractEntityRepository<EolInheritedTraitName, EolInheritedTrait>
        implements EolTraitRepository.InheritedTraitRepository {

    private final EolInheritedTraitMapper mapper;

    EolInheritedTraitEntityRepositoryRdbms(EolInheritedTraitMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<EolInheritedTrait> doGetByName(EolInheritedTraitName name) {
        EolInheritedTraitKey key = EolInheritedTraitKey.of(name);
        if (key == null) return Optional.empty();
        return Optional.ofNullable(mapper.selectByKey(key.pageId, key.traitPk)).map(EolInheritedTraitDbo::toEntity);
    }

    @Override
    protected List<EolInheritedTrait> doGetByNameSet(Set<EolInheritedTraitName> nameSet) {
        List<EolInheritedTraitKey> keys = nameSet.stream().map(EolInheritedTraitKey::of).filter(Objects::nonNull)
                .toList();
        if (keys.isEmpty()) return List.of();
        return mapper.selectByKeySet(keys).stream().map(EolInheritedTraitDbo::toEntity).toList();
    }

    @Override
    protected Page<EolInheritedTrait> doGetPage(PageRequest request) {
        List<EolInheritedTrait> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolInheritedTraitDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolInheritedTrait entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolInheritedTraitDbo dbo = EolInheritedTraitDbo.from(entity);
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
        // No row inserted: the referenced record is absent.
        methodObserver.state(i -> i.atLeast(inserted, 1, "traitKnown"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "trait", entity.trait()));
    }

    @Override
    protected void doUpdate(EolInheritedTrait entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolInheritedTraitDbo dbo = EolInheritedTraitDbo.from(entity);
        Integer updated;
        try {
            updated = mapper.touch(dbo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        methodObserver.state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected EolInheritedTrait doSave(EolInheritedTrait entity) {
        if (doGetByName(entity.name()).isPresent()) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<EolInheritedTrait> getByPage(EolPageId page) {
        observer().arguments("getByPage", i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        return mapper.selectByPage(Long.valueOf(NamedValues.value(page))).stream()
                .map(EolInheritedTraitDbo::toEntity).toList();
    }

    @Override
    public Map<EolPageId, List<EolInheritedTrait>> getByPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer().forMethod("getByPages");
        methodObserver.arguments(i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        for (EolPageId page : pages) {
            methodObserver.arguments(i -> i.namedValue(page, "pages"))
                    .throwWhenInvalid();
        }
        Map<EolPageId, List<EolInheritedTrait>> links = new LinkedHashMap<>();
        if (pages.isEmpty()) return links;
        pages.forEach(page -> links.put(page, new ArrayList<>()));
        Set<Long> ids = new HashSet<>();
        pages.forEach(page -> ids.add(Long.valueOf(NamedValues.value(page))));
        for (EolInheritedTrait link : mapper.selectByPages(ids).stream().map(EolInheritedTraitDbo::toEntity).toList()) {
            links.get(link.page()).add(link);
        }
        return links;
    }
}
