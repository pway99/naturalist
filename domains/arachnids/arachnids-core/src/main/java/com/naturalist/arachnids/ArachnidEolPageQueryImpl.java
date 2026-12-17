package com.naturalist.arachnids;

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
 * Reads the EOL page each catalogued arachnids rank is named by: one batched select per rank table, never one per
 * rank or page.
 */
@DomainService
class ArachnidEolPageQueryImpl implements ArachnidQuery.EolPageQuery {

    private static final Observer observer = Observer.forClass(ArachnidEolPageQueryImpl.class);

    private final ArachnidRepository.SpeciesRepository species;
    private final ArachnidRepository.GenusRepository genera;
    private final ArachnidRepository.FamilyRepository families;
    private final ArachnidRepository.OrderRepository orders;

    ArachnidEolPageQueryImpl(ArachnidRepository.SpeciesRepository species,
                             ArachnidRepository.GenusRepository genera,
                             ArachnidRepository.FamilyRepository families,
                             ArachnidRepository.OrderRepository orders) {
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
    public Map<EolPageId, ArachnidRankName> ranksOnPages(Set<EolPageId> pages) {
        observer.arguments("ranksOnPages", i -> i
                .notNull(pages, "pages")
                .noNullElements(pages, "pages"))
                .throwWhenInvalid();
        Map<EolPageId, ArachnidRankName> ranks = new LinkedHashMap<>();
        if (pages.isEmpty()) {
            return ranks;
        }
        int taken = 0;
        taken += collectRanks(ranks, orders.getByEolPages(pages), ArachnidOrder::eolPage, ArachnidOrder::name);
        taken += collectRanks(ranks, families.getByEolPages(pages), ArachnidFamily::eolPage, ArachnidFamily::name);
        taken += collectRanks(ranks, genera.getByEolPages(pages), ArachnidGenus::eolPage, ArachnidGenus::name);
        taken += collectRanks(ranks, species.getByEolPages(pages), ArachnidSpecies::eolPage, ArachnidSpecies::name);
        if (taken > 0) {
            observer.forMethod("ranksOnPages").refused("pageHeldByOneRank").observe(Level.WARN);
        }
        return ranks;
    }

    @Override
    public Map<ArachnidRankName, EolPageId> pagesOf(Set<ArachnidRankName> ranks) {
        observer.arguments("pagesOf", i -> i.identifierSet(ranks, "ranks"))
                .throwWhenInvalid();
        Map<ArachnidRankName, EolPageId> pages = new LinkedHashMap<>();
        if (ranks.isEmpty()) {
            return pages;
        }
        Set<ArachnidOrderName> orderNames = named(ranks, ArachnidOrderName.class);
        Set<ArachnidFamilyName> familyNames = named(ranks, ArachnidFamilyName.class);
        Set<ArachnidGenusName> genusNames = named(ranks, ArachnidGenusName.class);
        Set<ArachnidSpeciesName> speciesNames = named(ranks, ArachnidSpeciesName.class);
        if (!orderNames.isEmpty()) {
            collectPages(pages, orders.getByEntityNameSet(orderNames), ArachnidOrder::name, ArachnidOrder::eolPage);
        }
        if (!familyNames.isEmpty()) {
            collectPages(pages, families.getByEntityNameSet(familyNames), ArachnidFamily::name, ArachnidFamily::eolPage);
        }
        if (!genusNames.isEmpty()) {
            collectPages(pages, genera.getByEntityNameSet(genusNames), ArachnidGenus::name, ArachnidGenus::eolPage);
        }
        if (!speciesNames.isEmpty()) {
            collectPages(pages, species.getByEntityNameSet(speciesNames), ArachnidSpecies::name, ArachnidSpecies::eolPage);
        }
        return pages;
    }

    private static <NAME extends ArachnidRankName> Set<NAME> named(Set<ArachnidRankName> ranks, Class<NAME> type) {
        return ranks.stream().filter(type::isInstance).map(type::cast).collect(Collectors.toSet());
    }

    /**
     * Adds each read rank under its page and answers how many were already taken by a rank read earlier, which keeps
     * the page.
     */
    private static <RANK> int collectRanks(Map<EolPageId, ArachnidRankName> into, List<RANK> read,
                                           Function<RANK, EolPageId> page, Function<RANK, ArachnidRankName> name) {
        int taken = 0;
        for (RANK rank : read) {
            EolPageId held = page.apply(rank);
            if (held != null && into.putIfAbsent(held, name.apply(rank)) != null) {
                taken++;
            }
        }
        return taken;
    }

    private static <RANK> void collectPages(Map<ArachnidRankName, EolPageId> into, List<RANK> read,
                                            Function<RANK, ArachnidRankName> name, Function<RANK, EolPageId> page) {
        for (RANK rank : read) {
            if (page.apply(rank) != null) {
                into.put(name.apply(rank), page.apply(rank));
            }
        }
    }
}
