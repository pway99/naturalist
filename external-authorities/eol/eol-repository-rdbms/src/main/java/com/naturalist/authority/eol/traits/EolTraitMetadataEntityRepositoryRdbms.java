package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.hierarchy.EolPaging;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link EolTraitMetadata}, stored in {@code eol_traits.metadata} with its literal in
 * {@code literal}. A write resolves its term URIs in one read and refuses one the table does not hold as a
 * {@link ForeignKeyConstraintException}; it writes a new literal row each time (de-duplication is the importer's).
 */
@DomainService
class EolTraitMetadataEntityRepositoryRdbms
        extends AbstractEntityRepository<EolMetadataName, EolTraitMetadata>
        implements EolTraitRepository.MetadataRepository {

    private final EolTraitMetadataMapper mapper;
    private final EolTraitTexts texts;

    EolTraitMetadataEntityRepositoryRdbms(EolTraitMetadataMapper mapper, EolTraitTextMapper textMapper) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(textMapper, "textMapper");
        this.mapper = mapper;
        this.texts = new EolTraitTexts(textMapper);
    }

    @Override
    protected Optional<EolTraitMetadata> doGetByName(EolMetadataName name) {
        return Optional.ofNullable(mapper.selectBySlug(NamedValues.value(name))).map(EolTraitMetadataDbo::toEntity);
    }

    @Override
    protected List<EolTraitMetadata> doGetByNameSet(Set<EolMetadataName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolMetadataName::value).collect(Collectors.toSet());
        return mapper.selectBySlugSet(slugs).stream().map(EolTraitMetadataDbo::toEntity).toList();
    }

    @Override
    protected Page<EolTraitMetadata> doGetPage(PageRequest request) {
        List<EolTraitMetadata> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolTraitMetadataDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    protected void doInsert(EolTraitMetadata entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolTraitMetadataDbo dbo = EolTraitMetadataDbo.from(entity);
        refer(methodObserver, entity, dbo);
        writeLiteral(methodObserver, dbo);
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
    protected void doUpdate(EolTraitMetadata entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolTraitMetadataDbo dbo = EolTraitMetadataDbo.from(entity);
        dbo.id = mapper.selectIdBySlug(dbo.metadataPk);
        methodObserver.state(i -> i.notNull(dbo.id, "metadataExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        refer(methodObserver, entity, dbo);
        writeLiteral(methodObserver, dbo);
        try {
            mapper.updateById(dbo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
    }

    /** A new {@code literal} row for the row's text value, if it has one. */
    private void writeLiteral(MethodObserver methodObserver, EolTraitMetadataDbo dbo) {
        try {
            dbo.literalId = texts.literal(dbo.literal);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlInsertLiteral", e, Handling.RETHROWN);
            throw e;
        }
    }

    /** Resolves the row's term URIs to ids; refuses when the table lacks any of them. */
    private void refer(MethodObserver methodObserver, EolTraitMetadata entity, EolTraitMetadataDbo dbo) {
        List<String> uris = dbo.termUris();
        Map<String, Integer> ids = EolTraitTerms.resolve(uris, mapper::selectTermIds);
        List<String> missing = EolTraitTerms.missing(uris, ids);
        methodObserver.state(i -> i.isTrue(missing.isEmpty(), "termsKnown"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "term", missing));
        dbo.referTo(ids);
    }

    @Override
    protected EolTraitMetadata doSave(EolTraitMetadata entity) {
        if (mapper.selectIdBySlug(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
