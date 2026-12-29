package com.naturalist.vertebrates;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observation.OrganismImage;
import com.naturalist.persistence.RdbmsExceptions;
import com.naturalist.taxonomy.RankCriteria;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for vertebrate {@link OrganismImage}s — a surrogate-UUID entity with no owned children. Its
 * polymorphic {@code parentName} is stored flat and rebuilt in-module; its optional {@code observationId}
 * is a direct within-vertebrates FK. Mirrors the chemistry depiction adapter, plus the {@code getByParentName}
 * lookup and its batched sibling {@code getByParentNames}.
 */
@DomainService
class VertebrateImageEntityRepositoryRdbms
        extends AbstractEntityRepository<VertebrateImageId, OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>>
        implements VertebrateRepository.ImageRepository {

    private final VertebrateImageMapper mapper;

    VertebrateImageEntityRepositoryRdbms(VertebrateImageMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected Optional<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> doGetByName(VertebrateImageId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(VertebrateImageDbo::toEntity);
    }

    @Override
    protected List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> doGetByNameSet(
            Set<VertebrateImageId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(VertebrateImageDbo::toEntity).toList();
    }

    @Override
    protected Page<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<VertebrateImageDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> content =
                rows.stream().limit(pageSize).map(VertebrateImageDbo::toEntity).toList();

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
    protected void doInsert(OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        VertebrateImageDbo dbo = VertebrateImageDbo.from(entity);   // validates + throws
        try {
            mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity, e);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
    }

    @Override
    protected void doUpdate(OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> entity) {
        VertebrateImageDbo dbo = VertebrateImageDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> doSave(
            OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> getByParentName(
            VertebrateRankName parentName) {
        observer().arguments("getByParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return mapper.selectByParentName(parentName.rank().name(), parentName.value()).stream()
                .map(VertebrateImageDbo::toEntity).toList();
    }

    @Override
    public List<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>> getByParentNames(
            Set<VertebrateRankName> parentNames) {
        observer().arguments("getByParentNames", i -> i.observableCollection(parentNames, "parentNames"))
                .throwWhenInvalid();
        if (parentNames.isEmpty()) return List.of();
        List<RankCriteria> ranks = parentNames.stream()
                .map(RankCriteria::of)
                .toList();
        return mapper.selectByParentNames(ranks).stream().map(VertebrateImageDbo::toEntity).toList();
    }

    @Override
    public void deleteAll(Set<VertebrateImageId> ids) {
        observer().arguments("deleteAll", i -> i
                .identifierSet(ids, "ids"))
                .throwWhenInvalid();
        if (ids.isEmpty()) return;
        mapper.deleteByIdSet(ids.stream().map(id -> NamedValues.value(id).toString()).toList());
    }
}
