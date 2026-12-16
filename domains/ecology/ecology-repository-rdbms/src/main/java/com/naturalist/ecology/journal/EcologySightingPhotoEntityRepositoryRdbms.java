package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.SightingPhotoId;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link SightingPhoto}s — a surrogate-UUID entity with a within-ecology key to its sighting and
 * a child table of the subjects it shows. Every read assembles its photo rows plus one batched select of the
 * subjects, keyed on the id set, so a read costs two selects however many photos it holds. Subjects are stored
 * flat and rebuilt through the {@link ParticipantRefCodec}.
 *
 * <p>Each write spans two tables, so it runs through {@link EcologySightingPhotoTransaction} as one transaction,
 * which also refuses a photo of an unknown sighting as a
 * {@link com.naturalist.exception.ForeignKeyConstraintException}.
 */
@DomainService
class EcologySightingPhotoEntityRepositoryRdbms
        extends AbstractEntityRepository<SightingPhotoId, SightingPhoto>
        implements JournalRepository.SightingPhotoRepository {

    private final EcologySightingPhotoMapper mapper;
    private final EcologySightingPhotoTransaction transaction;
    private final ParticipantRefCodec codec;

    EcologySightingPhotoEntityRepositoryRdbms(EcologySightingPhotoMapper mapper,
                                              EcologySightingPhotoTransaction transaction,
                                              ParticipantRefCodec codec) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(codec, "codec");
        this.mapper = mapper;
        this.transaction = transaction;
        this.codec = codec;
    }

    @Override
    protected Optional<SightingPhoto> doGetByName(SightingPhotoId id) {
        EcologySightingPhotoDbo dbo = mapper.selectById(NamedValues.value(id).toString());
        if (dbo == null) return Optional.empty();
        return Optional.of(assemble(List.of(dbo)).get(0));
    }

    @Override
    protected List<SightingPhoto> doGetByNameSet(Set<SightingPhotoId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectByIdSet(ids));
    }

    @Override
    protected Page<SightingPhoto> doGetPage(PageRequest request) {
        return EcologyPages.page(request, mapper::selectPage, mapper::countInWindow, this::assemble);
    }

    @Override
    protected void doInsert(SightingPhoto entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(SightingPhoto entity) {
        transaction.update(entity);
    }

    @Override
    protected SightingPhoto doSave(SightingPhoto entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<SightingPhoto> getBySightings(Set<SightingId> sightings) {
        observer().arguments("getBySightings", i -> i
                .identifierSet(sightings, "sightings"))
                .throwWhenInvalid();
        if (sightings.isEmpty()) return List.of();
        List<String> ids = sightings.stream().map(id -> NamedValues.value(id).toString()).toList();
        return assemble(mapper.selectBySightings(ids));
    }

    @Override
    public Page<SightingPhoto> getByShareStatus(ShareStatus status, PageRequest request) {
        observer().arguments("getByShareStatus", i -> i
                .notNull(status, "status")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        String stored = status.name();
        return EcologyPages.page(request,
                (limit, offset) -> mapper.selectPageByShareStatus(stored, limit, offset),
                (skip, window) -> mapper.countByShareStatusInWindow(stored, skip, window),
                this::assemble);
    }

    @Override
    public void delete(SightingPhotoId id) {
        observer().arguments("delete", i -> i
                .entityId(id, "id"))
                .throwWhenInvalid();
        transaction.delete(NamedValues.value(id).toString());
    }

    @Override
    public void deleteBySighting(SightingId sighting) {
        observer().arguments("deleteBySighting", i -> i
                .entityId(sighting, "sighting"))
                .throwWhenInvalid();
        transaction.deleteBySighting(NamedValues.value(sighting).toString());
    }

    /** Assemble photos from their rows plus one batched load of the subjects they show, ordered by ordinal. */
    private List<SightingPhoto> assemble(List<EcologySightingPhotoDbo> parents) {
        if (parents.isEmpty()) return List.of();
        Set<String> ids = parents.stream().map(p -> p.id).collect(Collectors.toSet());
        Map<String, List<EntityRef>> shows = mapper.selectSubjects(ids).stream()
                .collect(Collectors.groupingBy(s -> s.photoId,
                        Collectors.mapping(s -> s.toSubject(codec), Collectors.toList())));
        return parents.stream().map(p -> p.toEntity(shows.getOrDefault(p.id, List.of()), codec)).toList();
    }
}
