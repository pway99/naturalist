package com.naturalist.insects;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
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

    /**
     * The catalogued rank on each of {@code pages}; a page no rank holds is absent. A page is held by at most one rank
     * (a unique index in each rank table), so two ranks on one page, across tables, is broken data: it is observed at
     * WARN and the first rank found (order, family, genus, species) is the one answered.
     */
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
        int taken = 0;
        taken += collectRanks(ranks, orders.getByEolPages(pages), InsectOrderInfo::eolPage, InsectOrderInfo::name);
        taken += collectRanks(ranks, families.getByEolPages(pages), InsectFamilyInfo::eolPage, InsectFamilyInfo::name);
        taken += collectRanks(ranks, genera.getByEolPages(pages), InsectGenusInfo::eolPage, InsectGenusInfo::name);
        taken += collectRanks(ranks, species.getByEolPages(pages), InsectSpeciesInfo::eolPage, InsectSpeciesInfo::name);
        if (taken > 0) {
            observer.forMethod("ranksOnPages").refused("pageHeldByOneRank").observe(Level.WARN);
        }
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

    /**
     * Adds each read rank under its page and answers how many were already taken by a rank read earlier, which keeps
     * the page.
     */
    private static <RANK> int collectRanks(Map<EolPageId, InsectRankName> into, List<RANK> read,
                                           Function<RANK, EolPageId> page, Function<RANK, InsectRankName> name) {
        int taken = 0;
        for (RANK rank : read) {
            EolPageId held = page.apply(rank);
            if (held != null && into.putIfAbsent(held, name.apply(rank)) != null) {
                taken++;
            }
        }
        return taken;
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
