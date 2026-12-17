package com.naturalist.authority.eol.hierarchy;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.data.AbstractTestEntityRepository;
import com.naturalist.data.MockDomainService;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@MockDomainService
class EolTaxonRepositoryMock
        extends AbstractTestEntityRepository<EolTaxonName, EolTaxon, EolTaxonTestEntitySource>
        implements EolHierarchyRepository.TaxonRepository {

    /** A lineage longer than this is a parent cycle, not a classification. */
    private static final int MAX_LINEAGE_STEPS = 200;

    EolTaxonRepositoryMock(NaturalistDatabase naturalistDatabase) {
        super(naturalistDatabase);
    }

    @Override
    public Optional<EolTaxon> getByPageId(EolPageId pageId) {
        observer().arguments("getByPageId", i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(taxon -> pageId.equals(taxon.pageId()))
                .findFirst();
    }

    @Override
    public List<EolTaxon> getByPageIds(Set<EolPageId> pageIds) {
        observer().arguments("getByPageIds", i -> i.notNull(pageIds, "pageIds"))
                .throwWhenInvalid();
        return testEntitySource().entityStream()
                .filter(taxon -> taxon.pageId() != null && pageIds.contains(taxon.pageId()))
                .toList();
    }

    @Override
    public List<EolTaxon> getLineage(EolTaxonName name) {
        observer().arguments("getLineage", i -> i.entityName(name, "name"))
                .throwWhenInvalid();
        return lineageOf(byName(), name);
    }

    @Override
    public List<EolTaxon> getLineageByPageId(EolPageId pageId) {
        observer().arguments("getLineageByPageId", i -> i.namedValue(pageId, "pageId"))
                .throwWhenInvalid();
        Map<EolTaxonName, EolTaxon> taxa = byName();
        return taxa.values().stream()
                .filter(taxon -> pageId.equals(taxon.pageId()))
                .findFirst()
                .map(taxon -> lineageOf(taxa, taxon.name()))
                .orElse(List.of());
    }

    @Override
    public Map<EolPageId, List<EolTaxon>> getLineagesByPageIds(Set<EolPageId> pageIds) {
        MethodObserver methodObserver = observer().forMethod("getLineagesByPageIds");
        methodObserver.arguments(i -> i
                .notNull(pageIds, "pageIds")
                .noNullElements(pageIds, "pageIds"))
                .throwWhenInvalid();
        for (EolPageId pageId : pageIds) {
            methodObserver.arguments(i -> i.namedValue(pageId, "pageIds"))
                    .throwWhenInvalid();
        }
        Map<EolPageId, List<EolTaxon>> lineages = new LinkedHashMap<>();
        if (pageIds.isEmpty()) {
            return lineages;
        }
        Observer lineageObserver = observer();
        Map<EolTaxonName, EolTaxon> taxa = byName();
        for (EolTaxon taxon : taxa.values()) {
            if (taxon.pageId() != null && pageIds.contains(taxon.pageId())) {
                lineages.put(taxon.pageId(), Lineages.lineageOf(lineageObserver, taxa, taxon.name()));
            }
        }
        return lineages;
    }

    @Override
    public Page<EolTaxon> getChildren(EolTaxonName parent, PageRequest request) {
        observer().arguments("getChildren", i -> i
                .entityName(parent, "parent")
                .valueObject(request, "request"))
                .throwWhenInvalid();
        List<EolTaxon> children = testEntitySource().entityStream()
                .filter(taxon -> parent.equals(taxon.parent()))
                .sorted(Comparator.comparing(EolTaxon::canonicalName, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(taxon -> NamedValues.value(taxon.name())))
                .toList();
        return EolMockPaging.pageOf(children, request);
    }

    @Override
    public Map<EolPageId, Integer> countChildrenByPageIds(Set<EolPageId> parents) {
        MethodObserver methodObserver = observer().forMethod("countChildrenByPageIds");
        methodObserver.arguments(i -> i
                .notNull(parents, "parents")
                .noNullElements(parents, "parents"))
                .throwWhenInvalid();
        for (EolPageId parent : parents) {
            methodObserver.arguments(i -> i.namedValue(parent, "parents"))
                    .throwWhenInvalid();
        }
        // one pass over the taxa, as the one select it stands for
        Map<EolTaxonName, EolPageId> parentByName = new LinkedHashMap<>();
        Map<EolTaxonName, Integer> childrenByParent = new LinkedHashMap<>();
        testEntitySource().entityStream().forEach(taxon -> {
            if (taxon.pageId() != null && parents.contains(taxon.pageId())) {
                parentByName.put(taxon.name(), taxon.pageId());
            }
            if (taxon.parent() != null) {
                childrenByParent.merge(taxon.parent(), 1, Integer::sum);
            }
        });
        Map<EolPageId, Integer> counts = new LinkedHashMap<>();
        parentByName.forEach((name, page) -> counts.put(page, childrenByParent.getOrDefault(name, 0)));
        return counts;
    }

    @Override
    public int countChildren(EolTaxonName parent) {
        observer().arguments("countChildren", i -> i
                .entityName(parent, "parent"))
                .throwWhenInvalid();
        return (int) testEntitySource().entityStream()
                .filter(taxon -> parent.equals(taxon.parent()))
                .count();
    }

    @Override
    public List<EolTaxon> getBySearchName(EolSearchName name, @Nullable EolRank rank) {
        observer().arguments("getBySearchName", i -> i
                .namedValue(name, "name")
                .namedValueOrNull(rank, "rank"))
                .throwWhenInvalid();
        String key = name.matchKey();
        return testEntitySource().entityStream()
                .filter(taxon -> EolSearchName.of(taxon.canonicalName()).matchKey().equals(key))
                .filter(taxon -> rank == null || rank.equals(taxon.rank()))
                .toList();
    }

    @Override
    public List<EolTaxon> getBySearchNames(Set<EolSearchName> names) {
        MethodObserver methodObserver = observer().forMethod("getBySearchNames");
        methodObserver.arguments(i -> i
                .notNull(names, "names")
                .noNullElements(names, "names"))
                .throwWhenInvalid();
        for (EolSearchName name : names) {
            methodObserver.arguments(i -> i.namedValue(name, "names"))
                    .throwWhenInvalid();
        }
        if (names.isEmpty()) {
            return List.of();
        }
        Set<String> keys = names.stream().map(EolSearchName::matchKey).collect(Collectors.toSet());
        return testEntitySource().entityStream()
                .filter(taxon -> keys.contains(EolSearchName.of(taxon.canonicalName()).matchKey()))
                .toList();
    }

    @Override
    public Map<EolTaxonName, List<EolTaxon>> getLineages(Set<EolTaxonName> names) {
        observer().arguments("getLineages", i -> i
                .entityNameCollection(names, "names"))
                .throwWhenInvalid();
        Map<EolTaxonName, List<EolTaxon>> lineages = new LinkedHashMap<>();
        if (names.isEmpty()) {
            return lineages;
        }
        Observer lineageObserver = observer();
        Map<EolTaxonName, EolTaxon> taxa = byName();
        for (EolTaxonName name : names) {
            if (taxa.containsKey(name)) {
                lineages.put(name, Lineages.lineageOf(lineageObserver, taxa, name));
            }
        }
        return lineages;
    }

    private Map<EolTaxonName, EolTaxon> byName() {
        return testEntitySource().entityStream()
                .collect(Collectors.toMap(EolTaxon::name, Function.identity()));
    }

    /** The taxon and its ancestors, root first, walked over {@code taxa}; empty when {@code name} is absent. */
    private List<EolTaxon> lineageOf(Map<EolTaxonName, EolTaxon> taxa, EolTaxonName name) {
        return Lineages.lineageOf(observer(), taxa, name);
    }

    /** The walk itself: a plain helper, not a repository method, so the batched read may call it per page id. */
    private static final class Lineages {

        private Lineages() {
        }

        static List<EolTaxon> lineageOf(Observer observer, Map<EolTaxonName, EolTaxon> taxa, EolTaxonName name) {
            List<EolTaxon> lineage = new ArrayList<>();
            EolTaxon current = taxa.get(name);
            while (current != null && lineage.size() < MAX_LINEAGE_STEPS) {
                lineage.add(current);
                current = current.parent() == null ? null : taxa.get(current.parent());
            }
            boolean lineageWithinLimit = current == null;
            observer.state("lineageOf", i -> i
                    .isTrue(lineageWithinLimit, "lineageWithinLimit"))
                    .throwWhenInvalid();
            Collections.reverse(lineage);
            return lineage;
        }
    }
}
