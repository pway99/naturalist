package com.naturalist.catalog.rdbms;

import com.naturalist.catalog.Catalog;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityReferences;
import com.naturalist.catalog.MatchKind;
import com.naturalist.catalog.ReferenceRouting;
import com.naturalist.catalog.SearchHit;
import com.naturalist.catalog.SearchMisses;
import com.naturalist.catalog.SearchResults;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.Resilience;
import com.naturalist.resilience.Resilient;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import org.apache.commons.lang3.StringUtils;

/**
 * Postgres-backed {@link Catalog}. Forward search and slug resolution delegate
 * to {@link CatalogSearchMapper} against the {@code catalog_search_token} view;
 * inverse back-reference routing delegates to the storage-independent
 * {@link ReferenceRouting} shared with the in-memory adapter.
 * <p>
 * Package-private and marked {@link DomainService}, as every rdbms adapter is: an app that has this jar on its
 * classpath gets its {@link Catalog} from the scan, and one that does not has none. Searches read the live rows, so an
 * entity catalogued while the app runs is found at once.
 * <p>
 * Construction reads the entity types the view emits and refuses, counted, one no contribution names, so a domain
 * missing from the wiring stops the app from starting instead of dropping its rows from every search.
 */
@DomainService
final class RdbmsCatalog implements Catalog {

    private static final Observer observer = Observer.forClass(RdbmsCatalog.class);

    private final CatalogSearchMapper mapper;
    private final Map<String, DomainId> domainsBySlug;
    private final Map<String, Function<String, EntityName>> reconstructors;
    private final ReferenceRouting routing;
    private final SearchMisses searchMisses = new SearchMisses();

    RdbmsCatalog(CatalogSearchMapper mapper,
                 List<DomainId> domains,
                 List<CatalogContribution> contributions,
                 List<EntityReferences<?>> providers,
                 Resilience resilience) {
        this.mapper = mapper;
        this.domainsBySlug = bySlug(domains);
        this.reconstructors = reconstructorsOf(contributions);
        this.routing = new ReferenceRouting(providers, resilience);
        refuseUnregisteredTypes();
    }

    private static Map<String, DomainId> bySlug(List<DomainId> domains) {
        Map<String, DomainId> bySlug = new LinkedHashMap<>();
        for (DomainId domain : domains) {
            DomainId previous = bySlug.putIfAbsent(domain.value(), domain);
            observer.state("bySlug", s -> s
                    .isTrue(previous == null || previous.equals(domain), "uniqueDomainSlug"))
                    .throwWhenInvalid();
        }
        return Map.copyOf(bySlug);
    }

    private static Map<String, Function<String, EntityName>> reconstructorsOf(List<CatalogContribution> contributions) {
        Map<String, Function<String, EntityName>> byType = new LinkedHashMap<>();
        for (CatalogContribution contribution : contributions) {
            contribution.entityNames().forEach((entityType, reconstructor) -> {
                Function<String, EntityName> previous = byType.putIfAbsent(entityType, reconstructor);
                observer.state("reconstructorsOf", s -> s
                        .isTrue(previous == null, "uniqueEntityType"))
                        .throwWhenInvalid();
            });
        }
        return Map.copyOf(byType);
    }

    /** Every (domain, entity_type) the view can emit must resolve, or a search would silently drop its rows. */
    private void refuseUnregisteredTypes() {
        for (CatalogTokenRow row : mapper.distinctDomainTypes()) {
            observer.state("refuseUnregisteredTypes", s -> s
                    .isTrue(domainsBySlug.containsKey(row.domain), "registeredDomain")
                    .isTrue(reconstructors.containsKey(row.entityType), "registeredEntityType"))
                    .throwWhenInvalid();
        }
    }

    @Override
    public SearchResults search(String text) {
        MethodObserver methodObserver = observer.forMethod("search");
        // a null text is the caller's mistake, counted; a blank or one-letter one is an empty search
        if (methodObserver.arguments(i -> i
                .notNull(text, "text"))
                .observe(Level.WARN)
                .isNotValid()) {
            return SearchResults.empty();
        }
        if (StringUtils.isBlank(text) || text.trim().length() < 2) return SearchResults.empty();
        String q = text.trim();
        List<CatalogTokenRow> rows = mapper.search(q);

        Map<EntityRef, MatchKind> bestKind = new LinkedHashMap<>();
        Map<EntityRef, String> bestToken = new LinkedHashMap<>();
        Map<EntityRef, Double> bestSim = new LinkedHashMap<>();
        for (CatalogTokenRow row : rows) {
            EntityRef ref = toRef(row);
            if (ref == null) continue;
            if (methodObserver.state(s -> s
                    .notBlank(row.kind, "kind")
                    .enumValue(row.kind, MatchKind.class, "kind"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue; // the mapper's CASE and MatchKind have drifted apart
            }
            MatchKind kind = Enums.named(MatchKind.class, row.kind);
            MatchKind prev = bestKind.get(ref);
            if (prev == null || kind.ordinal() < prev.ordinal()) {
                bestKind.put(ref, kind);
                bestToken.put(ref, row.matchedToken);
                bestSim.put(ref, row.sim == null ? 0.0 : row.sim);
            }
        }

        methodObserver.state(s -> s.isFalse(bestKind.isEmpty(), "resolved")).observe(Level.INFO);
        if (bestKind.isEmpty()) {
            searchMisses.count(q);
            return SearchResults.empty();
        }

        List<SearchHit> hits = bestKind.entrySet().stream()
                .map(e -> new SearchHit(e.getKey(), bestToken.get(e.getKey()), e.getValue()))
                .sorted(Comparator
                        .comparingInt((SearchHit h) -> h.kind().ordinal())
                        .thenComparing(h -> -bestSim.getOrDefault(h.target(), 0.0))
                        .thenComparing(h -> NamedValues.value(h.target().name())))
                .toList();
        return SearchResults.of(hits);
    }

    @Override
    public Optional<EntityRef> findBySlug(String slug) {
        if (observer.arguments("findBySlug", i -> i
                .notNull(slug, "slug"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Optional.empty();
        }
        if (slug.isBlank()) return Optional.empty();
        return Optional.ofNullable(mapper.findBySlug(slug.trim())).map(this::toRef);
    }

    @Override
    public Set<DomainId> domainsReferencing(Class<? extends EntityName> referenceType) {
        if (observer.arguments("domainsReferencing", i -> i
                .notNull(referenceType, "referenceType"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Set.of();
        }
        return routing.domainsReferencing(referenceType);
    }

    @Override
    @Resilient(name = ReferenceRouting.CATALOG_FANOUT)
    public Map<DomainId, List<EntityRef>> findReferencesTo(EntityName target) {
        if (observer.arguments("findReferencesTo", i -> i
                .entityName(target, "target"))
                .observe(Level.WARN)
                .isNotValid()) {
            return Map.of();
        }
        return routing.findReferencesTo(target);
    }

    private EntityRef toRef(CatalogTokenRow row) {
        DomainId domain = domainsBySlug.get(row.domain);
        Function<String, EntityName> fn = reconstructors.get(row.entityType);
        if (domain == null || fn == null) {
            observer.state("toRef", i -> i
                    .notNull(domain, "domain[" + row.domain + "]")
                    .notNull(fn, "reconstructor[" + row.entityType + "]"))
                    .observe(Level.WARN);
            return null; // defensive; startup validation should prevent this
        }
        return new EntityRef(domain, fn.apply(row.slug));
    }
}
