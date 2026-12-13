package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.NameMatchCollection;
import com.naturalist.authority.eol.hierarchy.EolHierarchyEntityCollections.TaxonCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.data.Pages;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@DomainService
class EolTaxonQueryImpl
        extends AbstractEntityQuery<
        EolTaxonName,
        EolTaxon,
        TaxonCollection,
        EolHierarchyRepository.TaxonRepository>
        implements EolHierarchyQuery.TaxonQuery {

    private static final Comparator<EolTaxon> BY_CANONICAL_NAME = Comparator
            .comparing(EolTaxon::canonicalName, Comparator.nullsLast(Comparator.<String>naturalOrder()))
            .thenComparing(taxon -> NamedValues.value(taxon.name()), Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private static final Comparator<EolSynonym> SYNONYM_BY_CANONICAL_NAME = Comparator
            .comparing(EolSynonym::canonicalName, Comparator.nullsLast(Comparator.<String>naturalOrder()))
            .thenComparing(synonym -> NamedValues.value(synonym.name()), Comparator.nullsLast(Comparator.<String>naturalOrder()));

    private final EolHierarchyRepository.SynonymRepository synonyms;

    EolTaxonQueryImpl(EolHierarchyRepository.TaxonRepository repository,
                      EolHierarchyRepository.SynonymRepository synonyms) {
        super(repository);
        Objects.requireNonNull(synonyms, "synonyms");
        this.synonyms = synonyms;
    }

    @Override
    public TaxonCollection findByNameSet(Set<EolTaxonName> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return TaxonCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public Optional<EolTaxon> byPageId(EolPageId pageId) {
        MethodObserver methodObserver = observer().forMethod("byPageId");
        methodObserver.arguments(i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return repository().getByPageId(pageId)
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "taxon")));
    }

    @Override
    public TaxonCollection byPageIds(Set<EolPageId> pageIds) {
        MethodObserver methodObserver = observer().forMethod("byPageIds");
        methodObserver.arguments(i -> i
                .notNull(pageIds, "pageIds")
                .noNullElements(pageIds, "pageIds"))
                .throwWhenInvalid();
        for (EolPageId pageId : pageIds) {
            methodObserver.arguments(i -> i.namedValue(pageId, "pageIds"))
                    .throwWhenInvalid();
        }
        return TaxonCollection.of(repository().getByPageIds(pageIds));
    }

    @Override
    public Optional<EolLineage> lineage(EolPageId pageId) {
        MethodObserver methodObserver = observer().forMethod("lineage");
        methodObserver.arguments(i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return lineageOf(methodObserver, repository().getLineageByPageId(pageId));
    }

    @Override
    public Map<EolPageId, EolLineage> lineages(Set<EolPageId> pageIds) {
        MethodObserver methodObserver = observer().forMethod("lineages");
        methodObserver.arguments(i -> i
                .notNull(pageIds, "pageIds")
                .noNullElements(pageIds, "pageIds"))
                .throwWhenInvalid();
        for (EolPageId pageId : pageIds) {
            methodObserver.arguments(i -> i.namedValue(pageId, "pageIds"))
                    .throwWhenInvalid();
        }
        Map<EolPageId, EolLineage> lineages = new LinkedHashMap<>();
        for (Map.Entry<EolPageId, List<EolTaxon>> found : repository().getLineagesByPageIds(pageIds).entrySet()) {
            if (!found.getValue().isEmpty()) {
                Optional.of(EolLineage.of(found.getValue()))
                        .filter(methodObserver.validState(Level.WARN, (i, lineage) -> i.readModel(lineage, "lineage")))
                        .ifPresent(lineage -> lineages.put(found.getKey(), lineage));
            }
        }
        return lineages;
    }

    @Override
    public Optional<EolLineage> lineage(EolTaxonName name) {
        MethodObserver methodObserver = observer().forMethod("lineage");
        methodObserver.arguments(i -> i.entityName(name, "name"))
                .throwWhenInvalid();
        return lineageOf(methodObserver, repository().getLineage(name));
    }

    private Optional<EolLineage> lineageOf(MethodObserver methodObserver, List<EolTaxon> rootFirst) {
        if (rootFirst.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(EolLineage.of(rootFirst))
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.readModel(found, "lineage")));
    }

    @Override
    public Page<EolTaxon> children(EolTaxonName parent, PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("children");
        methodObserver.arguments(i -> i
                .entityName(parent, "parent")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        return Pages.validRows(methodObserver, request, repository().getChildren(parent, request), "child");
    }

    @Override
    public Page<EolTaxon> children(EolPageId parent, PageRequest request) {
        MethodObserver methodObserver = observer().forMethod("children");
        methodObserver.arguments(i -> i
                .namedValue(parent, "parent")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        Optional<EolTaxon> found = repository().getByPageId(parent)
                .filter(methodObserver.validState(Level.WARN, (i, taxon) -> i.namedEntity(taxon, "parent")));
        if (found.isEmpty()) {
            return new Page<>(List.of(), request.pageNumber(), request.pageSize(), 0, false);
        }
        return Pages.validRows(methodObserver, request, repository().getChildren(found.get().name(), request), "child");
    }

    /** As {@link #matching}: three selects at most. A homonym is counted, and answered empty. */
    @Override
    public Optional<EolPageId> pageFor(EolSearchName name) {
        MethodObserver methodObserver = observer().forMethod("pageFor");
        methodObserver.arguments(i -> i
                .namedValue(name, "name"))
                .throwWhenInvalid();
        List<EolNameMatch> withPages = matching(name, null).stream()
                .filter(match -> match.accepted().pageId() != null)
                .toList();
        List<EolNameMatch> byOwnName = withPages.stream()
                .filter(match -> match.via() == EolNameMatch.Via.ACCEPTED_NAME)
                .toList();
        List<EolNameMatch> candidates = byOwnName.isEmpty() ? withPages : byOwnName;
        if (candidates.size() > 1) {
            // the name alone cannot say which page is meant: counted, and answered as no page
            methodObserver.refused("nameUnambiguous").observe(Level.INFO);
            return Optional.empty();
        }
        return candidates.stream().findFirst().map(match -> match.accepted().pageId());
    }

    /**
     * Three selects at most: the taxa whose name matches, the synonyms whose name matches, and the accepted
     * taxa of those synonyms that the first select did not already return.
     */
    @Override
    public NameMatchCollection matching(EolSearchName name, @Nullable EolRank rank) {
        MethodObserver methodObserver = observer().forMethod("matching");
        methodObserver.arguments(i -> i
                .namedValue(name, "name")
                .namedValueOrNull(rank, "rank"))
                .throwWhenInvalid();
        List<EolTaxon> accepted = repository().getBySearchName(name, rank).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "taxon")))
                .sorted(BY_CANONICAL_NAME)
                .toList();
        List<EolSynonym> viaSynonyms = synonyms.getBySearchName(name, rank).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "synonym")))
                .sorted(SYNONYM_BY_CANONICAL_NAME)
                .toList();

        Set<EolTaxonName> matched = accepted.stream().map(EolTaxon::name).collect(Collectors.toSet());
        Set<EolTaxonName> wanted = new HashSet<>();
        for (EolSynonym synonym : viaSynonyms) {
            if (!matched.contains(synonym.acceptedTaxon())) {
                wanted.add(synonym.acceptedTaxon());
            }
        }
        Map<EolTaxonName, EolTaxon> reached = wanted.isEmpty()
                ? Map.of()
                : repository().getByEntityNameSet(wanted).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "acceptedTaxon")))
                .collect(Collectors.toMap(EolTaxon::name, taxon -> taxon, (first, second) -> first));

        List<EolNameMatch> matches = new ArrayList<>();
        for (EolTaxon taxon : accepted) {
            matches.add(new EolNameMatch(taxon, EolNameMatch.Via.ACCEPTED_NAME, null));
        }
        Map<EolTaxonName, EolNameMatch> bySynonym = new LinkedHashMap<>();
        for (EolSynonym synonym : viaSynonyms) {
            EolTaxon target = reached.get(synonym.acceptedTaxon());
            if (matched.contains(synonym.acceptedTaxon())) {
                continue;
            }
            // a synonym whose accepted taxon is not stored is our own data out of step
            methodObserver.state(i -> i.notNull(target, "acceptedTaxonFound"))
                    .observe(Level.WARN);
            if (target != null) {
                bySynonym.putIfAbsent(target.name(), new EolNameMatch(target, EolNameMatch.Via.SYNONYM, synonym));
            }
        }
        matches.addAll(bySynonym.values());
        return NameMatchCollection.of(matches);
    }
}
