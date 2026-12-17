package com.naturalist.plants;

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
 * Reads the EOL page each catalogued plants rank is named by: one batched select per rank table, never one per
 * rank or page.
 */
@DomainService
class PlantEolPageQueryImpl implements PlantQuery.EolPageQuery {

    private static final Observer observer = Observer.forClass(PlantEolPageQueryImpl.class);

    private final PlantRepository.SpeciesRepository species;
    private final PlantRepository.GenusRepository genera;
    private final PlantRepository.FamilyRepository families;
    private final PlantRepository.OrderRepository orders;

    PlantEolPageQueryImpl(PlantRepository.SpeciesRepository species,
                          PlantRepository.GenusRepository genera,
                          PlantRepository.FamilyRepository families,
                          PlantRepository.OrderRepository orders) {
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
    public Map<EolPageId, PlantRankName> ranksOnPages(Set<EolPageId> pages) {
        observer.arguments("ranksOnPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        Map<EolPageId, PlantRankName> ranks = new LinkedHashMap<>();
        if (pages.isEmpty()) {
            return ranks;
        }
        int taken = 0;
        taken += collectRanks(ranks, orders.getByEolPages(pages), PlantOrder::eolPage, PlantOrder::name);
        taken += collectRanks(ranks, families.getByEolPages(pages), PlantFamily::eolPage, PlantFamily::name);
        taken += collectRanks(ranks, genera.getByEolPages(pages), PlantGenus::eolPage, PlantGenus::name);
        taken += collectRanks(ranks, species.getByEolPages(pages), PlantSpecies::eolPage, PlantSpecies::name);
        if (taken > 0) {
            observer.forMethod("ranksOnPages").refused("pageHeldByOneRank").observe(Level.WARN);
        }
        return ranks;
    }

    @Override
    public Map<PlantRankName, EolPageId> pagesOf(Set<PlantRankName> ranks) {
        observer.arguments("pagesOf", i -> i.identifierSet(ranks, "ranks"))
                .throwWhenInvalid();
        Map<PlantRankName, EolPageId> pages = new LinkedHashMap<>();
        if (ranks.isEmpty()) {
            return pages;
        }
        Set<PlantOrderName> orderNames = named(ranks, PlantOrderName.class);
        Set<PlantFamilyName> familyNames = named(ranks, PlantFamilyName.class);
        Set<PlantGenusName> genusNames = named(ranks, PlantGenusName.class);
        Set<PlantSpeciesName> speciesNames = named(ranks, PlantSpeciesName.class);
        if (!orderNames.isEmpty()) {
            collectPages(pages, orders.getByEntityNameSet(orderNames), PlantOrder::name, PlantOrder::eolPage);
        }
        if (!familyNames.isEmpty()) {
            collectPages(pages, families.getByEntityNameSet(familyNames), PlantFamily::name, PlantFamily::eolPage);
        }
        if (!genusNames.isEmpty()) {
            collectPages(pages, genera.getByEntityNameSet(genusNames), PlantGenus::name, PlantGenus::eolPage);
        }
        if (!speciesNames.isEmpty()) {
            collectPages(pages, species.getByEntityNameSet(speciesNames), PlantSpecies::name, PlantSpecies::eolPage);
        }
        return pages;
    }

    private static <NAME extends PlantRankName> Set<NAME> named(Set<PlantRankName> ranks, Class<NAME> type) {
        return ranks.stream().filter(type::isInstance).map(type::cast).collect(Collectors.toSet());
    }

    /**
     * Adds each read rank under its page and answers how many were already taken by a rank read earlier, which keeps
     * the page.
     */
    private static <RANK> int collectRanks(Map<EolPageId, PlantRankName> into, List<RANK> read,
                                           Function<RANK, EolPageId> page, Function<RANK, PlantRankName> name) {
        int taken = 0;
        for (RANK rank : read) {
            EolPageId held = page.apply(rank);
            if (held != null && into.putIfAbsent(held, name.apply(rank)) != null) {
                taken++;
            }
        }
        return taken;
    }

    private static <RANK> void collectPages(Map<PlantRankName, EolPageId> into, List<RANK> read,
                                            Function<RANK, PlantRankName> name, Function<RANK, EolPageId> page) {
        for (RANK rank : read) {
            if (page.apply(rank) != null) {
                into.put(name.apply(rank), page.apply(rank));
            }
        }
    }
}
