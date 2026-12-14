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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link Sensor} — a {@code NamedEntity} keyed by its slug. {@code getByZoneNames} is one
 * {@code IN} select, never a select per zone.
 */
@DomainService
class SensorEntityRepositoryRdbms
        extends AbstractEntityRepository<SensorName, Sensor>
        implements SensorsRepository.SensorRepository {

    private final SensorMapper mapper;

    SensorEntityRepositoryRdbms(SensorMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<Sensor> doGetByName(SensorName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(SensorDbo::toEntity);
    }

    @Override
    protected List<Sensor> doGetByNameSet(Set<SensorName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> slugs = nameSet.stream().map(SensorName::value).toList();
        return mapper.selectByNameSet(slugs).stream().map(SensorDbo::toEntity).toList();
    }

    @Override
    protected Page<Sensor> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<SensorDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Sensor> content = rows.stream().limit(pageSize).map(SensorDbo::toEntity).toList();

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
    protected void doInsert(Sensor entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        SensorDbo dbo = SensorDbo.from(entity);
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
    protected void doUpdate(Sensor entity) {
        SensorDbo dbo = SensorDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    public List<Sensor> getByZoneNames(Set<ZoneName> zoneNames) {
        observer().arguments("getByZoneNames", i -> i.entityNameCollection(zoneNames, "zoneNames"))
                .throwWhenInvalid();
        if (zoneNames.isEmpty()) return List.of();
        List<String> slugs = zoneNames.stream().map(ZoneName::value).toList();
        return mapper.selectByZoneNames(slugs).stream().map(SensorDbo::toEntity).toList();
    }

    @Override
    protected Sensor doSave(Sensor entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
