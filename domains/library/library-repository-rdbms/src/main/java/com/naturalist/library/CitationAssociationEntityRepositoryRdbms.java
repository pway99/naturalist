package com.naturalist.library;

import com.naturalist.authority.CitationName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * RDBMS adapter for {@link CitationAssociation} — a surrogate-UUID entity keyed by
 * {@link CitationAssociationId}. Its citation reference is the numeric {@code citation_id}, resolved
 * from the citation name by the mapper's nested-select on write and recovered by JOIN on read; an
 * association for a missing citation writes zero rows, which becomes an {@link EntityNotFoundException}.
 * Its cross-domain {@code subject} is stored flat and reconstructed through the injected
 * {@link EntityRefResolver}. {@link #getBySubjects} resolves a whole subject set in one query.
 */
@DomainService
class CitationAssociationEntityRepositoryRdbms
        extends AbstractEntityRepository<CitationAssociationId, CitationAssociation>
        implements CitationAssociationRepository {

    /** The schema's one-association-per-citation-and-subject constraint ({@code schema/library.sql}). */
    private static final String CITATION_SUBJECT = "citation_association_citation_subject";

    private final CitationAssociationMapper mapper;
    private final EntityRefResolver resolver;

    CitationAssociationEntityRepositoryRdbms(CitationAssociationMapper mapper, EntityRefResolver resolver) {
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    @Override
    protected Optional<CitationAssociation> doGetByName(CitationAssociationId id) {
        return Optional.ofNullable(mapper.selectById(NamedValues.value(id).toString())).map(d -> d.toEntity(resolver));
    }

    @Override
    protected List<CitationAssociation> doGetByNameSet(Set<CitationAssociationId> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        List<String> ids = nameSet.stream().map(id -> NamedValues.value(id).toString()).toList();
        return mapper.selectByIdSet(ids).stream().map(d -> d.toEntity(resolver)).toList();
    }

    @Override
    protected Page<CitationAssociation> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<CitationAssociationDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<CitationAssociation> content =
                rows.stream().limit(pageSize).map(d -> d.toEntity(resolver)).toList();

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
    protected void doInsert(CitationAssociation entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        CitationAssociationDbo dbo = CitationAssociationDbo.from(entity, resolver);   // validates + throws
        Integer inserted;
        try {
            inserted = mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e, CITATION_SUBJECT)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new UniqueConstraintException(entity, "citationName+subject", entity.subject());
            }
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        // the insert selects the citation's id by name: no row means the referenced citation is absent
        methodObserver
                .state(i -> i.atLeast(inserted, 1, "citationExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected void doUpdate(CitationAssociation entity) {
        CitationAssociationDbo dbo = CitationAssociationDbo.from(entity, resolver);
        Integer updated = mapper.updateById(dbo);
        observer()
                .state("doUpdate", i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
    }

    @Override
    protected CitationAssociation doSave(CitationAssociation entity) {
        if (mapper.selectById(NamedValues.value(entity.id()).toString()) != null) {
            doUpdate(entity);
            return entity;
        }
        // a citation already on this subject keeps its one association, under its own id
        CitationAssociationDbo existing = mapper.selectByCitationAndSubject(CitationAssociationDbo.from(entity, resolver));
        if (existing == null) {
            doInsert(entity);
            return entity;
        }
        CitationAssociation reconciled = new CitationAssociation(
                existing.toEntity(resolver).id(), entity.citationName(), entity.subject(), entity.note());
        doUpdate(reconciled);
        return reconciled;
    }

    @Override
    public List<CitationAssociation> getByCitationName(CitationName citationName) {
        observer().arguments("getByCitationName", i -> i.entityName(citationName, "citationName"))
                .throwWhenInvalid();
        return mapper.selectByCitationName(NamedValues.value(citationName)).stream()
                .map(d -> d.toEntity(resolver)).toList();
    }

    @Override
    public List<CitationAssociation> getBySubject(EntityRef subject) {
        observer().arguments("getBySubject", i -> i.valueObject(subject, "subject"))
                .throwWhenInvalid();
        return mapper.selectBySubject(
                subject.domain().value(), resolver.rankOf(subject), NamedValues.value(subject.name())).stream()
                .map(d -> d.toEntity(resolver)).toList();
    }

    @Override
    public List<CitationAssociation> getBySubjects(Set<EntityRef> subjects) {
        observer().arguments("getBySubjects", i -> i.valueObjectCollection(subjects, "subjects"))
                .throwWhenInvalid();
        if (subjects.isEmpty()) return List.of();
        List<CitationSubjectKey> keys = subjects.stream()
                .map(s -> new CitationSubjectKey(s.domain().value(), resolver.rankOf(s), NamedValues.value(s.name())))
                .toList();
        return mapper.selectBySubjects(keys).stream().map(d -> d.toEntity(resolver)).toList();
    }
}
