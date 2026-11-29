package com.naturalist.library;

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

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link Concept} — a flat, reference-free {@code NamedEntity}, so it mirrors
 * the chemistry {@code Element} adapter directly. {@code id} is DB-generated; identity at the port
 * is the slug.
 */
@DomainService
class ConceptEntityRepositoryRdbms
        extends AbstractEntityRepository<ConceptName, Concept>
        implements ConceptRepository {

    private final ConceptMapper mapper;

    ConceptEntityRepositoryRdbms(ConceptMapper mapper) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
    }

    @Override
    protected Optional<Concept> doGetByName(ConceptName name) {
        return Optional.ofNullable(mapper.selectByName(NamedValues.value(name))).map(ConceptDbo::toEntity);
    }

    @Override
    protected List<Concept> doGetByNameSet(Set<ConceptName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> slugs = nameSet.stream().map(ConceptName::value).toList();
        return mapper.selectByNameSet(slugs).stream().map(ConceptDbo::toEntity).toList();
    }

    @Override
    protected Page<Concept> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ConceptDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<Concept> content = rows.stream().limit(pageSize).map(ConceptDbo::toEntity).toList();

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
    protected void doInsert(Concept entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        ConceptDbo dbo = ConceptDbo.from(entity);   // validates + throws before the DB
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
    protected void doUpdate(Concept entity) {
        ConceptDbo dbo = ConceptDbo.from(entity);
        Integer updated = mapper.updateByName(dbo);
        InvariantObservation rowUpdated = observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .observe(Level.WARN);
        if (!rowUpdated.violations().isEmpty()) throw new EntityNotFoundException(entity);
    }

    @Override
    protected Concept doSave(Concept entity) {
        if (mapper.selectByName(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
