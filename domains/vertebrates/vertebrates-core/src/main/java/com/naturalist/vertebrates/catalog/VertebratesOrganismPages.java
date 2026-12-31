package com.naturalist.vertebrates.catalog;

import com.naturalist.authority.eol.EolPageId;
import com.naturalist.catalog.CataloguedOrganism;
import com.naturalist.catalog.DisplayName;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.OrganismGroup;
import com.naturalist.catalog.OrganismPages;
import com.naturalist.data.EntityQuery;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedEntity;
import com.naturalist.ddd.NamedValues;
import com.naturalist.fieldnotes.CommonName;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.vertebrates.VertebrateFamily;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenus;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrder;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateQuery;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.VertebrateSpecies;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.vertebrates.VertebratesDomain;
import org.jspecify.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Which catalogued bird or reptile stands on an EOL page.
 *
 * <h2>Batched</h2>
 * {@link #onPages} reads each rank table at most twice whatever the number of pages: once by page, to learn which ranks
 * stand on them, and once by name, for the ranks' own names, the genera that name the species and the orders that say
 * bird or reptile.
 */
@DomainService
@ResilienceExempt(reason = "The caller holds the time limit and the circuit breaker this call runs in (see OrganismPages), so the provider injects nothing.")
public class VertebratesOrganismPages implements OrganismPages {

    private static final Observer observer = Observer.forClass(VertebratesOrganismPages.class);

    private static final DomainId VERTEBRATES = new VertebratesDomain();

    private final VertebrateQuery.SpeciesQuery species;
    private final VertebrateQuery.GenusQuery genera;
    private final VertebrateQuery.FamilyQuery families;
    private final VertebrateQuery.OrderQuery orders;
    private final VertebrateQuery.EolPageQuery eolPages;

    public VertebratesOrganismPages(VertebrateQuery.SpeciesQuery species,
                                    VertebrateQuery.GenusQuery genera,
                                    VertebrateQuery.FamilyQuery families,
                                    VertebrateQuery.OrderQuery orders,
                                    VertebrateQuery.EolPageQuery eolPages) {
        this.species = species;
        this.genera = genera;
        this.families = families;
        this.orders = orders;
        this.eolPages = eolPages;
    }

    @Override
    public DomainId domain() {
        return VERTEBRATES;
    }

    @Override
    public Optional<CataloguedOrganism> species(String slug) {
        MethodObserver methodObserver = observer.forMethod("species");
        // the edge lets only well-formed slugs in
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        VertebrateSpeciesName name = VertebrateSpeciesName.of(slug);
        // a well-formed slug typed into a URL can still be too long for a name: expected, and no such species
        if (methodObserver.arguments(i -> i.entityName(name, "slug")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        Optional<VertebrateSpecies> found = species.getByName(name);
        // a species nobody has catalogued yet: expected traffic
        if (methodObserver.state(s -> s.isPresent(found, "speciesCatalogued")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        VertebrateSpecies info = found.get();
        if (methodObserver.state(s -> s.namedEntity(info, "info")).observe(Level.WARN).isNotValid()
                || info.eolPage() == null) {
            return Optional.empty();
        }
        VertebrateGenus genus = genera.getByName(info.genusName()).orElse(null);
        if (methodObserver.state(s -> s.namedEntity(genus, "genus")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        VertebrateFamily family = families.getByName(genus.familyName()).orElse(null);
        if (methodObserver.state(s -> s.namedEntity(family, "family")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        VertebrateOrder order = orders.getByName(family.orderName()).orElse(null);
        return organism(methodObserver, info.name(), info.eolPage(), info.commonNames(), latinName(genus, info), order);
    }

    @Override
    public Map<EolPageId, CataloguedOrganism> onPages(Set<EolPageId> pages) {
        MethodObserver methodObserver = observer.forMethod("onPages");
        // a null set answers nothing; one broken page is counted and left out, and the rest of the set is still answered
        Set<EolPageId> asked = methodObserver
                .validArguments(pages, "pages", Level.WARN, (i, page) -> i.namedValue(page, "page"))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (asked.isEmpty()) {
            return Map.of();
        }
        Set<VertebrateRankName> onPage = eolPages.ranksOnPages(asked).values().stream()
                .filter(methodObserver.validState(Level.WARN, (s, rank) -> s.identifier(rank, "rank")))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<VertebrateSpecies> speciesInfos = read(methodObserver, "species", named(onPage, VertebrateSpeciesName.class), species);
        // a species is named by its genus, and every rank takes its group from its order, so each read covers the asked
        // ranks and the parents of the ranks below
        Set<VertebrateGenusName> neededGenera = named(onPage, VertebrateGenusName.class);
        speciesInfos.forEach(info -> neededGenera.add(info.genusName()));
        Map<VertebrateGenusName, VertebrateGenus> genusByName = byName(read(methodObserver, "genus", neededGenera, genera));
        Set<VertebrateFamilyName> neededFamilies = named(onPage, VertebrateFamilyName.class);
        genusByName.values().forEach(info -> neededFamilies.add(info.familyName()));
        Map<VertebrateFamilyName, VertebrateFamily> familyByName = byName(read(methodObserver, "family", neededFamilies, families));
        Set<VertebrateOrderName> neededOrders = named(onPage, VertebrateOrderName.class);
        familyByName.values().forEach(info -> neededOrders.add(info.orderName()));
        Map<VertebrateOrderName, VertebrateOrder> orderByName = byName(read(methodObserver, "order", neededOrders, orders));

        Map<EolPageId, CataloguedOrganism> organisms = new LinkedHashMap<>();
        // a species or genus whose parent is missing or broken has no name or no group: counted and left out
        speciesInfos.stream()
                .filter(methodObserver.validState(Level.WARN,
                        (s, info) -> s.namedEntity(genusByName.get(info.genusName()), "genus")))
                .filter(methodObserver.validState(Level.WARN,
                        (s, info) -> s.namedEntity(familyByName.get(genusByName.get(info.genusName()).familyName()), "family")))
                .forEach(info -> {
                    VertebrateGenus genus = genusByName.get(info.genusName());
                    VertebrateFamily family = familyByName.get(genus.familyName());
                    organism(methodObserver, info.name(), info.eolPage(), info.commonNames(), latinName(genus, info),
                            orderByName.get(family.orderName()))
                            .ifPresent(organism -> organisms.put(organism.page(), organism));
                });
        genusByName.values().stream()
                .filter(info -> onPage.contains(info.name()))
                .filter(methodObserver.validState(Level.WARN,
                        (s, info) -> s.namedEntity(familyByName.get(info.familyName()), "family")))
                .forEach(info -> organism(methodObserver, info.name(), info.eolPage(), info.commonNames(),
                        ScientificName.of(NamedValues.value(info.genus())), orderByName.get(familyByName.get(info.familyName()).orderName()))
                        .ifPresent(organism -> organisms.put(organism.page(), organism)));
        for (VertebrateFamily info : familyByName.values()) {
            if (onPage.contains(info.name())) {
                organism(methodObserver, info.name(), info.eolPage(), info.commonNames(),
                        ScientificName.of(NamedValues.value(info.family())),
                        orderByName.get(info.orderName()))
                        .ifPresent(organism -> organisms.put(organism.page(), organism));
            }
        }
        for (VertebrateOrder info : orderByName.values()) {
            if (onPage.contains(info.name())) {
                organism(methodObserver, info.name(), info.eolPage(), info.commonNames(),
                        ScientificName.of(NamedValues.value(info.order())), info)
                        .ifPresent(organism -> organisms.put(organism.page(), organism));
            }
        }
        return organisms;
    }

    /** The organism, or empty and counted when its order, which alone says its group, could not be read. */
    private static Optional<CataloguedOrganism> organism(MethodObserver methodObserver, EntityName name, EolPageId page,
                                                         Set<CommonName> commonNames, ScientificName scientificName,
                                                         @Nullable VertebrateOrder order) {
        if (methodObserver.state(s -> s.namedEntity(order, "order")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        OrganismGroup group = switch (order.group()) {
            case BIRD -> OrganismGroup.BIRD;
            case REPTILE -> OrganismGroup.REPTILE;
        };
        return Optional.of(new CataloguedOrganism(new EntityRef(VERTEBRATES, name), page, group,
                DisplayName.ofOrganism(commonNames, scientificName), scientificName));
    }

    private static ScientificName latinName(VertebrateGenus genus, VertebrateSpecies species) {
        return ScientificName.ofSpecies(genus.genus(), species.epithet());
    }

    private static <NAME extends VertebrateRankName> Set<NAME> named(Set<VertebrateRankName> ranks, Class<NAME> type) {
        return ranks.stream()
                .filter(type::isInstance)
                .map(type::cast)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** The valid entities of {@code names}, in one read, or in none when there is nothing to ask for. */
    private static <NAME extends EntityName, E extends NamedEntity<NAME>> List<E> read(
            MethodObserver methodObserver, String rank, Set<NAME> names, EntityQuery<NAME, E, ?> query) {
        if (names.isEmpty()) {
            return List.of();
        }
        return query.findByNameSet(names).stream()
                .filter(methodObserver.validState(Level.WARN, (s, entity) -> s.namedEntity(entity, rank)))
                .toList();
    }

    private static <NAME extends EntityName, E extends NamedEntity<NAME>> Map<NAME, E> byName(List<E> entities) {
        return entities.stream().collect(Collectors.toMap(NamedEntity::name, Function.identity()));
    }
}
