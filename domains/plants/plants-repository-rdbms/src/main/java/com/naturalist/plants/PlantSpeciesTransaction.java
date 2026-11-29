package com.naturalist.plants;

import com.naturalist.biogeography.Bioregion;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

import java.util.Objects;

/**
 * The multi-statement writes of {@link PlantSpeciesEntityRepositoryRdbms}, each run as one
 * transaction: the parent row and its child rows commit or roll back together, so a failed child
 * insert leaves no partial row behind and a failed update does not leave the children it deleted
 * gone.
 *
 * <p>A separate bean, not annotations on the adapter: the adapter's write entry points are the
 * {@code final} {@code insert} / {@code update} / {@code save} of
 * {@link com.naturalist.data.AbstractEntityRepository}, which CGLIB cannot override, and their
 * calls to {@code doInsert} et al. are self-invocations no proxy sees. Nothing here is
 * {@code final}, for the same reason. Inside a caller's transaction these join it. Constructed
 * by hand (the ITs and the seeder) no proxy exists and the caller's own {@code SqlSession} is
 * the transaction.
 */
@DomainService
class PlantSpeciesTransaction {

    private static final Observer observer = Observer.forClass(PlantSpeciesTransaction.class);

    private final PlantSpeciesMapper mapper;

    PlantSpeciesTransaction(PlantSpeciesMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    /** The parent row, then every child row. */
    @Transactional
    void insert(PlantSpecies entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        PlantSpeciesDbo dbo = PlantSpeciesDbo.from(entity);   // validates the parent scalars + throws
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
        // No row inserted: the referenced genus is absent.
        InvariantObservation parentExists = methodObserver
                .state(i -> i.atLeast(inserted, 1, "genusExists"))
                .observe(Level.WARN);
        if (!parentExists.violations().isEmpty()) throw new EntityNotFoundException(entity);
        insertChildren(entity);
    }

    /** The parent row, then its child rows replaced wholesale. */
    @Transactional
    void update(PlantSpecies entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        PlantSpeciesDbo dbo = PlantSpeciesDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        InvariantObservation rowUpdated = methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (!rowUpdated.violations().isEmpty()) throw new EntityNotFoundException(entity);
        String name = NamedValues.value(entity.name());
        mapper.deleteCommonNames(name);
        mapper.deleteNativeBioregions(name);
        insertChildren(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(PlantSpecies entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) update(entity);
        else insert(entity);
    }

    private void insertChildren(PlantSpecies s) {
        PlantSpeciesName name = s.name();
        for (CommonName commonName : s.commonNames()) {
            mapper.insertCommonName(PlantSpeciesCommonNameDbo.from(name, commonName));
        }
        for (Bioregion bioregion : s.nativeBioregions()) {
            mapper.insertNativeBioregion(PlantSpeciesNativeBioregionDbo.from(name, bioregion));
        }
    }
}
