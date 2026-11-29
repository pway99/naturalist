package com.naturalist.plants.cultivar;

import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;
import com.naturalist.plants.PlantSpeciesName;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link Cultivar} — a flat {@code NamedEntity} carrying one within-domain
 * reference (its {@code PlantSpecies}). {@code id} is DB-generated; identity at the port is the
 * slug. Writes nested-select the {@code plant_species_id} from the species slug, so a 0-row insert
 * (species absent) surfaces as {@code EntityNotFoundException}; a unique-name collision surfaces as
 * {@code PrimaryKeyConstraintException}.
 */
@DomainService
class CultivarEntityRepositoryRdbms
        extends AbstractEntityRepository<CultivarName, Cultivar>
        implements CultivarRepository {

    private final CultivarMapper mapper;

    CultivarEntityRepositoryRdbms(CultivarMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    @Override
    protected Optional<Cultivar> doGetByName(CultivarName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(CultivarDbo::toEntity);
    }

    @Override
    protected List<Cultivar> doGetByNameSet(Set<CultivarName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> slugs = nameSet.stream().map(CultivarName::value).toList();
        return mapper.selectByNameSet(slugs).stream().map(CultivarDbo::toEntity).toList();
    }

    @Override
    protected Page<Cultivar> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<CultivarDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Cultivar> content = rows.stream().limit(pageSize).map(CultivarDbo::toEntity).toList();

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
    protected void doInsert(Cultivar entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        CultivarDbo dbo = CultivarDbo.from(entity);   // validates + throws before the DB
        Integer rows;
        try {
            rows = mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        // No row inserted: the referenced species is absent.
        InvariantObservation parentExists = methodObserver
                .state(i -> i.atLeast(rows, 1, "speciesExists"))
                .observe(Level.WARN);
        if (!parentExists.violations().isEmpty()) throw new EntityNotFoundException(entity);
    }

    @Override
    protected void doUpdate(Cultivar entity) {
        CultivarDbo dbo = CultivarDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        InvariantObservation rowUpdated = observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (!rowUpdated.violations().isEmpty()) throw new EntityNotFoundException(entity);
    }

    @Override
    protected Cultivar doSave(Cultivar entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }

    @Override
    public List<Cultivar> getByPlantName(PlantSpeciesName plantSpeciesName) {
        observer().arguments("getByPlantName", i -> i.entityName(plantSpeciesName, "plantName"))
                .throwWhenInvalid();
        return mapper.selectByPlantName(NamedValues.value(plantSpeciesName)).stream().map(CultivarDbo::toEntity).toList();
    }
}
