package com.naturalist.sensors;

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
import com.naturalist.zone.ZoneName;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link SensorReading} — a surrogate-UUID entity owned by a sensor (real FK on the sensor's
 * numeric id). {@code getByZoneNamesBetween} is one select on the {@code (zone_name, recorded_at)} index, never a
 * select per zone.
 */
@DomainService
class SensorReadingEntityRepositoryRdbms
        extends AbstractEntityRepository<SensorReadingId, SensorReading>
        implements SensorsRepository.ReadingRepository {

    private final SensorReadingMapper mapper;

    SensorReadingEntityRepositoryRdbms(SensorReadingMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<SensorReading> doGetByName(SensorReadingId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString()))
                .map(SensorReadingDbo::toEntity);
    }

    @Override
    protected List<SensorReading> doGetByNameSet(Set<SensorReadingId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(SensorReadingDbo::toEntity).toList();
    }

    @Override
    protected Page<SensorReading> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<SensorReadingDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<SensorReading> content = rows.stream().limit(pageSize).map(SensorReadingDbo::toEntity).toList();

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
    protected void doInsert(SensorReading entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        SensorReadingDbo dbo = SensorReadingDbo.from(entity);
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
        methodObserver
                .state(i -> i.atLeast(inserted, 1, "sensorFound"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));   // sensor absent
    }

    @Override
    protected void doUpdate(SensorReading entity) {
        SensorReadingDbo dbo = SensorReadingDbo.from(entity);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    public List<SensorReading> getByZoneNamesBetween(Set<ZoneName> zoneNames, Instant from, Instant to) {
        observer().arguments("getByZoneNamesBetween", i -> i
                .entityNameCollection(zoneNames, "zoneNames")
                .notNull(from, "from")
                .notNull(to, "to")
                .isTrue(from == null || to == null || !from.isAfter(to), "fromNotAfterTo"))
                .throwWhenInvalid();
        if (zoneNames.isEmpty()) return List.of();
        List<String> slugs = zoneNames.stream().map(ZoneName::value).toList();
        return mapper.selectByZoneNamesBetween(slugs, from, to).stream().map(SensorReadingDbo::toEntity).toList();
    }

    @Override
    protected SensorReading doSave(SensorReading entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
