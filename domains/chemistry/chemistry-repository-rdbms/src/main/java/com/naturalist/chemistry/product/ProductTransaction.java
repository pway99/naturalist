package com.naturalist.chemistry.product;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.RdbmsExceptions;
import jakarta.transaction.Transactional;

import java.util.Map;
import java.util.Objects;

/**
 * The multi-statement writes of {@link ProductEntityRepositoryRdbms}, each run as one transaction:
 * the parent row and its child rows commit or roll back together, so a failed child insert leaves
 * no partial row behind and a failed update does not leave the children it deleted gone.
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
class ProductTransaction {

    private static final Observer observer = Observer.forClass(ProductTransaction.class);

    private final ProductMapper mapper;

    ProductTransaction(ProductMapper mapper) {
        Objects.requireNonNull(mapper, "mapper");
        this.mapper = mapper;
    }

    /** The parent row, then every child row. */
    @Transactional
    void insert(Product entity) {
        MethodObserver methodObserver = observer.forMethod("insert");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        ProductDbo dbo = ProductDbo.from(entity);   // validates + throws
        try {
            mapper.insertProduct(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        insertChildren(entity);
    }

    /** The parent row, then its child rows replaced wholesale. */
    @Transactional
    void update(Product entity) {
        MethodObserver methodObserver = observer.forMethod("update");
        methodObserver.arguments(i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        ProductDbo dbo = ProductDbo.from(entity);
        Integer updated = mapper.updateProduct(dbo);
        InvariantObservation rowUpdated = methodObserver
                .state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (!rowUpdated.violations().isEmpty()) throw new EntityNotFoundException(entity);
        String name = NamedValues.value(entity.name());
        mapper.deleteProductCompounds(name);
        mapper.deleteProductProperties(name);
        insertChildren(entity);
    }

    /** The existence check and the write it chooses, in one transaction. */
    @Transactional
    void save(Product entity) {
        observer.arguments("save", i -> i.namedEntity(entity, "entity")).throwWhenInvalid();
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) update(entity);
        else insert(entity);
    }

    private void insertChildren(Product entity) {
        ProductName name = entity.name();
        for (CompoundName compound : entity.compounds()) {
            Integer inserted = mapper.insertProductCompound(ProductCompoundDbo.from(name, compound));
            InvariantObservation compoundFound = observer
                    .state("insertChildren", i -> i.atLeast(inserted, 1, "compoundFound"))
                    .observe(Level.WARN);
            if (!compoundFound.violations().isEmpty()) {
                throw new EntityNotFoundException(entity);   // referenced compound absent
            }
        }
        for (Map.Entry<String, String> property : entity.properties().entrySet()) {
            mapper.insertProductProperty(ProductPropertyDbo.from(name, property.getKey(), property.getValue()));
        }
    }
}
