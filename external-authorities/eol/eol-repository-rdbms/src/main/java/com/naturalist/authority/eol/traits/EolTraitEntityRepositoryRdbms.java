package com.naturalist.authority.eol.traits;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolPaging;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.PartnerCollection;
import com.naturalist.authority.eol.traits.EolTraitEntityCollections.TraitCollection;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.EntityNotFoundException;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.exception.PrimaryKeyConstraintException;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.persistence.RdbmsExceptions;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for {@link EolTrait}: one record in the model, spread over {@code trait}, the text tables,
 * {@code trait_person} and {@code trait_metadata} in {@code eol_traits}. A read is one select however many records
 * it returns. A write decomposes the record. It first reads what the record refers to: its term URIs resolved to ids,
 * its resource and its metadata records looked up. Any of them missing refuses the write before anything is written,
 * as one {@link ForeignKeyConstraintException} naming them all (the importer adds unknown terms; the repository does
 * not). Then it writes a new row per text, the record's row, and its links. An update replaces the record's text ids and links and leaves its old text
 * rows behind.
 */
@DomainService
class EolTraitEntityRepositoryRdbms
        extends AbstractEntityRepository<EolTraitName, EolTrait>
        implements EolTraitRepository.TraitRepository {

    private static final String COMPILER = "C";
    private static final String CONTRIBUTOR = "N";
    private static final String DETERMINED_BY = "D";

    private final EolTraitMapper mapper;
    private final EolTraitTexts texts;

    EolTraitEntityRepositoryRdbms(EolTraitMapper mapper, EolTraitTextMapper textMapper) {
        this.mapper = mapper;
        this.texts = new EolTraitTexts(textMapper);
    }

    @Override
    protected Optional<EolTrait> doGetByName(EolTraitName name) {
        return Optional.ofNullable(mapper.selectBySlug(NamedValues.value(name))).map(EolTraitDbo::toEntity);
    }

    @Override
    protected List<EolTrait> doGetByNameSet(Set<EolTraitName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(EolTraitName::value).collect(Collectors.toSet());
        return mapper.selectBySlugSet(slugs).stream().map(EolTraitDbo::toEntity).toList();
    }

    @Override
    protected Page<EolTrait> doGetPage(PageRequest request) {
        List<EolTrait> fetched = mapper.selectPage(request.pageSize() + 1, request.offset()).stream()
                .map(EolTraitDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request, mapper::countInWindow);
    }

    @Override
    public Map<EolTermUri, Integer> getPredicateCounts(EolPageId page) {
        MethodObserver methodObserver = observer().forMethod("getPredicateCounts");
        methodObserver.arguments(i -> i
                .namedValue(page, "page"))
                .throwWhenInvalid();
        Map<EolTermUri, Integer> counts = new LinkedHashMap<>();
        for (EolPredicateCount row : mapper.selectPredicateCounts(pageIdOf(page))) {
            // a row read is observed, then handed on as stored
            EolTermUri predicate = EolTermUri.of(row.uri);
            methodObserver.state(i -> i
                    .namedValue(predicate, "predicate")
                    .atLeast(row.records, 1, "records"))
                    .observe(Level.WARN);
            counts.put(predicate, row.records);
        }
        return counts;
    }

    @Override
    public List<EolTrait> getFirstPerPredicate(EolPageId page, Integer perPredicate) {
        observer().arguments("getFirstPerPredicate", i -> i
                .namedValue(page, "page")
                .atLeast(perPredicate, 1, "perPredicate"))
                .throwWhenInvalid();
        return mapper.selectFirstPerPredicate(pageIdOf(page), perPredicate).stream()
                .map(EolTraitDbo::toEntity).toList();
    }

    @Override
    public Map<EolPageId, Map<EolTermUri, Integer>> getPredicateCountsByPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer().forMethod("getPredicateCountsByPages");
        checkPages(methodObserver, pages);
        Map<EolPageId, Map<EolTermUri, Integer>> counts = new LinkedHashMap<>();
        if (pages.isEmpty()) return counts;
        pages.forEach(page -> counts.put(page, new LinkedHashMap<>()));
        for (EolPredicateCount row : mapper.selectPredicateCountsByPages(pageIdsOf(pages))) {
            // a row read is observed, then handed on as stored
            EolTermUri predicate = EolTermUri.of(row.uri);
            methodObserver.state(i -> i
                    .namedValue(predicate, "predicate")
                    .atLeast(row.records, 1, "records"))
                    .observe(Level.WARN);
            counts.get(EolPageId.of(String.valueOf(row.pageId))).put(predicate, row.records);
        }
        return counts;
    }

    @Override
    public TraitCollection getFirstPerPredicateByPages(Set<EolPageId> pages, Integer perPredicate) {
        MethodObserver methodObserver = observer().forMethod("getFirstPerPredicateByPages");
        checkPages(methodObserver, pages);
        methodObserver.arguments(i -> i
                .atLeast(perPredicate, 1, "perPredicate"))
                .throwWhenInvalid();
        if (pages.isEmpty()) return TraitCollection.empty();
        return TraitCollection.of(mapper.selectFirstPerPredicateByPages(pageIdsOf(pages), perPredicate).stream()
                .map(EolTraitDbo::toEntity).toList());
    }

    private static void checkPages(MethodObserver methodObserver, Set<EolPageId> pages) {
        methodObserver.arguments(i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
    }

    private static Set<Long> pageIdsOf(Set<EolPageId> pages) {
        return pages.stream().map(page -> Long.valueOf(NamedValues.value(page))).collect(Collectors.toSet());
    }

    @Override
    public Page<EolTrait> getByPageAndPredicate(EolPageId page, EolTermUri predicate, PageRequest request) {
        observer().arguments("getByPageAndPredicate", i -> i
                .namedValue(page, "page")
                .namedValue(predicate, "predicate")
                .criteria(request, "request"))
                .throwWhenInvalid();
        Long pageId = pageIdOf(page);
        String uri = NamedValues.value(predicate);
        List<EolTrait> fetched = mapper.selectByPageAndPredicate(pageId, uri, request.pageSize() + 1, request.offset())
                .stream().map(EolTraitDbo::toEntity).toList();
        return EolPaging.pageOf(fetched, request,
                (skip, window) -> mapper.countByPageAndPredicateInWindow(pageId, uri, skip, window));
    }

    @Override
    public PartnerCollection partners(EolPartnerSearch search) {
        MethodObserver methodObserver = observer().forMethod("partners");
        methodObserver.arguments(i -> i
                .criteria(search, "search"))
                .throwWhenInvalid();
        if (search.predicates().isEmpty()) return PartnerCollection.empty();
        List<EolPartner> partners = mapper.selectPartners(pageIdOf(search.page()),
                search.predicates().stream().map(EolTermUri::value).toList(), search.sources(),
                EolTraitQuery.TraitQuery.PARTNERS_PER_PREDICATE).stream()
                .map(EolPartnerCount::toPartner).toList();
        // a row read is observed, then handed on as stored
        partners.forEach(partner -> methodObserver.state(i -> i
                .readModel(partner, "partner"))
                .observe(Level.WARN));
        return PartnerCollection.of(partners);
    }

    private static Long pageIdOf(EolPageId page) {
        return Long.valueOf(NamedValues.value(page));
    }

    @Override
    protected void doInsert(EolTrait entity) {
        MethodObserver methodObserver = observer().forMethod("doInsert");
        EolTraitDbo dbo = EolTraitDbo.from(entity);
        refer(methodObserver, entity, dbo);
        writeTexts(methodObserver, dbo);
        Integer inserted;
        try {
            inserted = mapper.insert(dbo);
        } catch (RuntimeException e) {
            if (RdbmsExceptions.isUniqueViolation(e)) {
                methodObserver.noticeError("sqlInsert", e, Handling.WRAPPED);
                throw new PrimaryKeyConstraintException(entity, e);
            }
            methodObserver.noticeError("sqlInsert", e, Handling.RETHROWN);
            throw e;
        }
        // A guard: refer() found the resource, so the insert-if-the-resource-exists writes the row.
        methodObserver.state(i -> i.atLeast(inserted, 1, "rowInserted"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "resource", entity.resource()));
        link(methodObserver, entity, dbo);
    }

    @Override
    protected void doUpdate(EolTrait entity) {
        MethodObserver methodObserver = observer().forMethod("doUpdate");
        EolTraitDbo dbo = EolTraitDbo.from(entity);
        dbo.id = mapper.selectIdBySlug(dbo.traitPk);
        methodObserver.state(i -> i.notNull(dbo.id, "traitExists"))
                .throwWhenInvalid(() -> new EntityNotFoundException(entity));
        refer(methodObserver, entity, dbo);
        writeTexts(methodObserver, dbo);
        Integer updated;
        try {
            updated = mapper.updateById(dbo);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlUpdate", e, Handling.RETHROWN);
            throw e;
        }
        // A guard: the record exists and refer() found the resource, so the update writes the row.
        methodObserver.state(i -> i.atLeast(updated, 1, "rowUpdated"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "resource", entity.resource()));
        try {
            mapper.deletePeople(dbo.id);
            mapper.deleteMetadata(dbo.id);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlDeleteLinks", e, Handling.RETHROWN);
            throw e;
        }
        link(methodObserver, entity, dbo);
    }

    /**
     * The read phase of a write: resolves the record's term URIs to ids, and looks up its resource and metadata
     * records. Refuses before anything is written when the tables lack any of them, naming every one missing.
     */
    private void refer(MethodObserver methodObserver, EolTrait entity, EolTraitDbo dbo) {
        List<String> uris = dbo.termUris();
        Map<String, Integer> ids = EolTraitTerms.resolve(uris, mapper::selectTermIds);
        List<String> missingTerms = EolTraitTerms.missing(uris, ids);
        boolean resourceKnown = mapper.resourceExists(dbo.resourceId);
        Set<String> heldMetadata = dbo.metadataNames.isEmpty()
                ? Set.of() : new HashSet<>(mapper.selectMetadataNames(dbo.metadataNames));
        List<String> missingMetadata = dbo.metadataNames.stream().filter(name -> !heldMetadata.contains(name))
                .distinct().toList();
        methodObserver.state(i -> i
                .isTrue(missingTerms.isEmpty(), "termsKnown")
                .isTrue(resourceKnown, "resourceKnown")
                .isTrue(missingMetadata.isEmpty(), "metadataKnown"))
                .throwWhenInvalid(() -> unknownReferences(entity, missingTerms, resourceKnown, missingMetadata));
        dbo.referTo(ids);
    }

    /** One refusal naming every reference the tables lack. */
    private static ForeignKeyConstraintException unknownReferences(EolTrait entity, List<String> missingTerms,
                                                                   boolean resourceKnown, List<String> missingMetadata) {
        Map<String, Object> unknown = new LinkedHashMap<>();
        if (!missingTerms.isEmpty()) unknown.put("term", missingTerms);
        if (!resourceKnown) unknown.put("resource", NamedValues.value(entity.resource()));
        if (!missingMetadata.isEmpty()) unknown.put("metadata", missingMetadata);
        return new ForeignKeyConstraintException(entity, String.join(", ", unknown.keySet()), unknown);
    }

    /** One new row per text the record holds. */
    private void writeTexts(MethodObserver methodObserver, EolTraitDbo dbo) {
        try {
            dbo.literalId = texts.literal(dbo.literal);
            dbo.subjectNameId = texts.subjectName(dbo.scientificName);
            dbo.sourceId = texts.source(dbo.source);
            dbo.citationId = texts.citation(dbo.citation);
            dbo.remarkId = texts.remark(dbo.remarks);
            dbo.methodId = texts.method(dbo.method);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlInsertText", e, Handling.RETHROWN);
            throw e;
        }
    }

    /** Links the written record to its people and its metadata, which refer() found. */
    private void link(MethodObserver methodObserver, EolTrait entity, EolTraitDbo dbo) {
        int linked;
        try {
            linkPeople(dbo.id, COMPILER, dbo.compilerUris);
            linkPeople(dbo.id, CONTRIBUTOR, dbo.contributorUris);
            linkPeople(dbo.id, DETERMINED_BY, dbo.determinedByUris);
            linked = dbo.metadataNames.isEmpty() ? 0 : mapper.insertMetadata(dbo.id, dbo.metadataNames);
        } catch (RuntimeException e) {
            methodObserver.noticeError("sqlInsertLinks", e, Handling.RETHROWN);
            throw e;
        }
        // A guard: refer() found every metadata record, so each name links one row.
        methodObserver.state(i -> i.isTrue(linked == dbo.metadataNames.size(), "metadataLinked"))
                .throwWhenInvalid(() -> new ForeignKeyConstraintException(entity, "metadata", entity.metadata()));
    }

    private void linkPeople(Long traitId, String role, List<String> uris) {
        if (!uris.isEmpty()) mapper.insertPeople(traitId, role, uris);
    }

    @Override
    protected EolTrait doSave(EolTrait entity) {
        if (mapper.selectIdBySlug(NamedValues.value(entity.name())) != null) doUpdate(entity);
        else doInsert(entity);
        return entity;
    }
}
