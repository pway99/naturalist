package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads the EOL page each catalogued insects rank is named by: one batched select per rank table, never one per
 * rank or page.
 */
@DomainService
class InsectEolPageQueryImpl implements InsectQuery.EolPageQuery {

    private static final Observer observer = Observer.forClass(InsectEolPageQueryImpl.class);

    private final InsectRepository.SpeciesRepository species;
    private final InsectRepository.GenusRepository genera;
    private final InsectRepository.FamilyRepository families;
    private final InsectRepository.OrderRepository orders;

    InsectEolPageQueryImpl(InsectRepository.SpeciesRepository species,
                           InsectRepository.GenusRepository genera,
                           InsectRepository.FamilyRepository families,
                           InsectRepository.OrderRepository orders) {
        Objects.requireNonNull(species, "species");
        Objects.requireNonNull(genera, "genera");
        Objects.requireNonNull(families, "families");
        Objects.requireNonNull(orders, "orders");
        this.species = species;
        this.genera = genera;
        this.families = families;
        this.orders = orders;
    }

    @Override
    public Map<EolPageId, InsectRankName> ranksOnPages(Set<EolPageId> pages) {
        observer.arguments("ranksOnPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        Map<EolPageId, InsectRankName> ranks = new LinkedHashMap<>();
        if (pages.isEmpty()) {
            return ranks;
        }
        collectRanks(ranks, orders.getByEolPages(pages), InsectOrderInfo::eolPage, InsectOrderInfo::name);
        collectRanks(ranks, families.getByEolPages(pages), InsectFamilyInfo::eolPage, InsectFamilyInfo::name);
        collectRanks(ranks, genera.getByEolPages(pages), InsectGenusInfo::eolPage, InsectGenusInfo::name);
        collectRanks(ranks, species.getByEolPages(pages), InsectSpeciesInfo::eolPage, InsectSpeciesInfo::name);
        return ranks;
    }

    @Override
    public Map<InsectRankName, EolPageId> pagesOf(Set<InsectRankName> ranks) {
        observer.arguments("pagesOf", i -> i.identifierSet(ranks, "ranks"))
                .throwWhenInvalid();
        Map<InsectRankName, EolPageId> pages = new LinkedHashMap<>();
        if (ranks.isEmpty()) {
            return pages;
        }
        Set<InsectOrderName> orderNames = named(ranks, InsectOrderName.class);
        Set<InsectFamilyName> familyNames = named(ranks, InsectFamilyName.class);
        Set<InsectGenusName> genusNames = named(ranks, InsectGenusName.class);
        Set<InsectSpeciesName> speciesNames = named(ranks, InsectSpeciesName.class);
        if (!orderNames.isEmpty()) {
            collectPages(pages, orders.getByEntityNameSet(orderNames), InsectOrderInfo::name, InsectOrderInfo::eolPage);
        }
        if (!familyNames.isEmpty()) {
            collectPages(pages, families.getByEntityNameSet(familyNames), InsectFamilyInfo::name, InsectFamilyInfo::eolPage);
        }
        if (!genusNames.isEmpty()) {
            collectPages(pages, genera.getByEntityNameSet(genusNames), InsectGenusInfo::name, InsectGenusInfo::eolPage);
        }
        if (!speciesNames.isEmpty()) {
            collectPages(pages, species.getByEntityNameSet(speciesNames), InsectSpeciesInfo::name, InsectSpeciesInfo::eolPage);
        }
        return pages;
    }

    private static <NAME extends InsectRankName> Set<NAME> named(Set<InsectRankName> ranks, Class<NAME> type) {
        return ranks.stream().filter(type::isInstance).map(type::cast).collect(Collectors.toSet());
    }

    private static <RANK> void collectRanks(Map<EolPageId, InsectRankName> into, List<RANK> read,
                                            Function<RANK, EolPageId> page, Function<RANK, InsectRankName> name) {
        for (RANK rank : read) {
            if (page.apply(rank) != null) {
                into.putIfAbsent(page.apply(rank), name.apply(rank));
            }
        }
    }

    private static <RANK> void collectPages(Map<InsectRankName, EolPageId> into, List<RANK> read,
                                            Function<RANK, InsectRankName> name, Function<RANK, EolPageId> page) {
        for (RANK rank : read) {
            if (page.apply(rank) != null) {
                into.put(name.apply(rank), page.apply(rank));
            }
        }
    }
}
