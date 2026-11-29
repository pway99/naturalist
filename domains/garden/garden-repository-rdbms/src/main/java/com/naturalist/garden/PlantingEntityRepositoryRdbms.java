package com.naturalist.garden;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;
import com.naturalist.plants.PlantRankName;
import com.naturalist.zone.ZoneName;
import com.naturalist.zone.subzone.SubZoneName;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link Planting} — a flat surrogate-UUID entity with no owned children and no foreign
 * keys. The polymorphic {@code plantName} and the zone/cultivar slugs are stored flat and rebuilt
 * in-module. {@code getByPlantName} decomposes the rank name to (rank, slug) so ranks never collide.
 */
@DomainService
class PlantingEntityRepositoryRdbms
        extends AbstractEntityRepository<PlantingId, Planting>
        implements PlantingRepository {

    private final PlantingMapper mapper;

    PlantingEntityRepositoryRdbms(PlantingMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<Planting> doGetByName(PlantingId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(PlantingDbo::toEntity);
    }

    @Override
    protected List<Planting> doGetByNameSet(Set<PlantingId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(PlantingDbo::toEntity).toList();
    }

    @Override
    protected Page<Planting> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<PlantingDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Planting> content = rows.stream().limit(pageSize).map(PlantingDbo::toEntity).toList();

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
    protected void doInsert(Planting entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        PlantingDbo dbo = PlantingDbo.from(entity);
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
    protected void doUpdate(Planting entity) {
        PlantingDbo dbo = PlantingDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        if (observer().state("doUpdate", i -> i
                .atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN)
                .isNotValid()) {
            throw new EntityNotFoundException(entity);
        }
    }

    @Override
    protected Planting doSave(Planting entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<Planting> getByZoneName(ZoneName zoneName) {
        observer().arguments("getByZoneName", i -> i.entityName(zoneName, "zoneName"))
                .throwWhenInvalid();
        return mapper.selectByZoneName(NamedValues.value(zoneName)).stream().map(PlantingDbo::toEntity).toList();
    }

    @Override
    public List<Planting> getBySubZoneName(SubZoneName subZoneName) {
        observer().arguments("getBySubZoneName", i -> i.entityName(subZoneName, "subZoneName"))
                .throwWhenInvalid();
        return mapper.selectBySubZoneName(NamedValues.value(subZoneName)).stream().map(PlantingDbo::toEntity).toList();
    }

    @Override
    public List<Planting> getByPlantName(PlantRankName plantName) {
        observer().arguments("getByPlantName", i -> i.identifier(plantName, "plantName"))
                .throwWhenInvalid();
        return mapper.selectByPlantName(plantName.rank().name(), plantName.value()).stream()
                .map(PlantingDbo::toEntity).toList();
    }
}
