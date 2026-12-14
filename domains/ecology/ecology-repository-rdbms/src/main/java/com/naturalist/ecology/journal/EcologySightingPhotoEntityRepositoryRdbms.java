package com.naturalist.ecology.journal;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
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

/**
 * RDBMS adapter for {@link SightingPhoto}s — a surrogate-UUID entity with no owned children and a within-ecology
 * key to its sighting. A write names the sighting only after the adapter has seen it exist, so a photo of an
 * unknown sighting is refused as a {@link ForeignKeyConstraintException} before any statement could fail and
 * poison the surrounding transaction; the database's own key backs it.
 */
@DomainService
class EcologySightingPhotoEntityRepositoryRdbms
        extends AbstractEntityRepository<SightingPhotoId, SightingPhoto>
        implements JournalRepository.SightingPhotoRepository {

    private final EcologySightingPhotoMapper mapper;

    EcologySightingPhotoEntityRepositoryRdbms(EcologySightingPhotoMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<SightingPhoto> doGetByName(SightingPhotoId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString()))
                .map(EcologySightingPhotoDbo::toEntity);
    }

    @Override
    protected List<SightingPhoto> doGetByNameSet(Set<SightingPhotoId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(EcologySightingPhotoDbo::toEntity).toList();
    }

    @Override
    protected Page<SightingPhoto> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow,
                rows -> rows.stream().map(EcologySightingPhotoDbo::toEntity).toList());
    }

    @Override
    protected void doInsert(SightingPhoto entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EcologySightingPhotoDbo dbo = EcologySightingPhotoDbo.from(entity);   // validates + throws
        requireSighting(entity, dbo);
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
    protected void doUpdate(SightingPhoto entity) {
        EcologySightingPhotoDbo dbo = EcologySightingPhotoDbo.from(entity);
        requireSighting(entity, dbo);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected SightingPhoto doSave(SightingPhoto entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<SightingPhoto> getBySightings(Set<SightingId> sightings) {
        observer().arguments("getBySightings", i -> i
                .identifierSet(sightings, "sightings"))
                .throwWhenInvalid();
        if (sightings.isEmpty()) return List.of();
        List<String> ids = sightings.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectBySightings(ids).stream().map(EcologySightingPhotoDbo::toEntity).toList();
    }

    @Override
    public void delete(SightingPhotoId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        mapper.deleteById(NamedValues.value(id).toString());
    }

    @Override
    public void deleteBySighting(SightingId sighting) {
        observer().arguments("deleteBySighting", i -> i
                .entityId(sighting, "sighting"))
                .throwWhenInvalid();
        mapper.deleteBySighting(NamedValues.value(sighting).toString());
    }

    private void requireSighting(SightingPhoto entity, EcologySightingPhotoDbo dbo) {
        Integer sightings = mapper.countSighting(dbo.sightingId);
        observer()
                .state("requireSighting", i -> i.atLeast(sightings, 1, "sightingExists"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "sightingId", entity.sightingId()));
    }
}
