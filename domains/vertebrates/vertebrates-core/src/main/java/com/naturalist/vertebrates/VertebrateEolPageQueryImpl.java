package com.naturalist.vertebrates;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Reads the EOL page each catalogued vertebrates rank is named by: one batched select per rank table, never one per
 * rank or page.
 */
@DomainService
class VertebrateEolPageQueryImpl implements VertebrateQuery.EolPageQuery {

    private static final Observer observer = Observer.forClass(VertebrateEolPageQueryImpl.class);

    private final VertebrateRepository.SpeciesRepository species;
    private final VertebrateRepository.GenusRepository genera;
    private final VertebrateRepository.FamilyRepository families;
    private final VertebrateRepository.OrderRepository orders;

    VertebrateEolPageQueryImpl(VertebrateRepository.SpeciesRepository species,
                               VertebrateRepository.GenusRepository genera,
                               VertebrateRepository.FamilyRepository families,
                               VertebrateRepository.OrderRepository orders) {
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
    public Map<EolPageId, VertebrateRankName> ranksOnPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer.forMethod("ranksOnPages");
        methodObserver.arguments(i -> i
                .namedValueCollection(pages, "pages"))
                .throwWhenInvalid();
        Map<EolPageId, VertebrateRankName> ranks = new LinkedHashMap<>();
        if (pages.isEmpty()) {
            return ranks;
        }
        int taken = 0;
        taken += collectRanks(ranks, orders.getByEolPages(pages), VertebrateOrder::eolPage, VertebrateOrder::name);
        taken += collectRanks(ranks, families.getByEolPages(pages), VertebrateFamily::eolPage, VertebrateFamily::name);
        taken += collectRanks(ranks, genera.getByEolPages(pages), VertebrateGenus::eolPage, VertebrateGenus::name);
        taken += collectRanks(ranks, species.getByEolPages(pages), VertebrateSpecies::eolPage, VertebrateSpecies::name);
        if (taken > 0) {
            methodObserver.refused("pageHeldByOneRank").observe(Level.WARN);
        }
        return ranks;
    }

    @Override
    public Map<VertebrateRankName, EolPageId> pagesOf(Set<VertebrateRankName> ranks) {
        observer.arguments("pagesOf", i -> i.identifierSet(ranks, "ranks"))
                .throwWhenInvalid();
        Map<VertebrateRankName, EolPageId> pages = new LinkedHashMap<>();
        if (ranks.isEmpty()) {
            return pages;
        }
        Set<VertebrateOrderName> orderNames = named(ranks, VertebrateOrderName.class);
        Set<VertebrateFamilyName> familyNames = named(ranks, VertebrateFamilyName.class);
        Set<VertebrateGenusName> genusNames = named(ranks, VertebrateGenusName.class);
        Set<VertebrateSpeciesName> speciesNames = named(ranks, VertebrateSpeciesName.class);
        if (!orderNames.isEmpty()) {
            collectPages(pages, orders.getByEntityNameSet(orderNames), VertebrateOrder::name, VertebrateOrder::eolPage);
        }
        if (!familyNames.isEmpty()) {
            collectPages(pages, families.getByEntityNameSet(familyNames), VertebrateFamily::name, VertebrateFamily::eolPage);
        }
        if (!genusNames.isEmpty()) {
            collectPages(pages, genera.getByEntityNameSet(genusNames), VertebrateGenus::name, VertebrateGenus::eolPage);
        }
        if (!speciesNames.isEmpty()) {
            collectPages(pages, species.getByEntityNameSet(speciesNames), VertebrateSpecies::name, VertebrateSpecies::eolPage);
        }
        return pages;
    }

    private static <NAME extends VertebrateRankName> Set<NAME> named(Set<VertebrateRankName> ranks, Class<NAME> type) {
        return ranks.stream().filter(type::isInstance).map(type::cast).collect(Collectors.toSet());
    }

    /**
     * Adds each read rank under its page and answers how many were already taken by a rank read earlier, which keeps
     * the page.
     */
    private static <RANK> int collectRanks(Map<EolPageId, VertebrateRankName> into, List<RANK> read,
                                           Function<RANK, EolPageId> page, Function<RANK, VertebrateRankName> name) {
        int taken = 0;
        for (RANK rank : read) {
            EolPageId held = page.apply(rank);
            if (held != null && into.putIfAbsent(held, name.apply(rank)) != null) {
                taken++;
            }
        }
        return taken;
    }

    private static <RANK> void collectPages(Map<VertebrateRankName, EolPageId> into, List<RANK> read,
                                            Function<RANK, VertebrateRankName> name, Function<RANK, EolPageId> page) {
        for (RANK rank : read) {
            if (page.apply(rank) != null) {
                into.put(name.apply(rank), page.apply(rank));
            }
        }
    }
}
