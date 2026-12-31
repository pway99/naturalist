package com.naturalist.insects.catalog;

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
import com.naturalist.insects.InsectFamilyInfo;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusInfo;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderInfo;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectSpeciesInfo;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;

import com.naturalist.taxonomy.ScientificName;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Which catalogued insect stands on an EOL page.
 *
 * <h2>Batched</h2>
 * {@link #onPages} reads each rank table at most twice whatever the number of pages: once by page, to learn which ranks
 * stand on them, and once by name, for the ranks' own names and the genera that name the species.
 */
@DomainService
@ResilienceExempt(reason = "The caller holds the time limit and the circuit breaker this call runs in (see OrganismPages), so the provider injects nothing.")
public class InsectsOrganismPages implements OrganismPages {

    private static final Observer observer = Observer.forClass(InsectsOrganismPages.class);

    private static final DomainId INSECTS = new InsectsDomain();

    private final InsectQuery.SpeciesQuery species;
    private final InsectQuery.GenusQuery genera;
    private final InsectQuery.FamilyQuery families;
    private final InsectQuery.OrderQuery orders;
    private final InsectQuery.EolPageQuery eolPages;

    public InsectsOrganismPages(InsectQuery.SpeciesQuery species,
                                InsectQuery.GenusQuery genera,
                                InsectQuery.FamilyQuery families,
                                InsectQuery.OrderQuery orders,
                                InsectQuery.EolPageQuery eolPages) {
        this.species = species;
        this.genera = genera;
        this.families = families;
        this.orders = orders;
        this.eolPages = eolPages;
    }

    @Override
    public DomainId domain() {
        return INSECTS;
    }

    @Override
    public Optional<CataloguedOrganism> species(String slug) {
        MethodObserver methodObserver = observer.forMethod("species");
        // the edge lets only well-formed slugs in
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        InsectSpeciesName name = InsectSpeciesName.of(slug);
        // a well-formed slug typed into a URL can still be too long for a name: expected, and no such species
        if (methodObserver.arguments(i -> i.entityName(name, "slug")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        Optional<InsectSpeciesInfo> found = species.getByName(name);
        // a species nobody has catalogued yet: expected traffic
        if (methodObserver.state(s -> s.isPresent(found, "speciesCatalogued")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        InsectSpeciesInfo info = found.get();
        if (methodObserver.state(s -> s.namedEntity(info, "info")).observe(Level.WARN).isNotValid()
                || info.eolPage() == null) {
            return Optional.empty();
        }
        InsectGenusInfo genus = genera.getByName(info.genusName()).orElse(null);
        if (methodObserver.state(s -> s.namedEntity(genus, "genus")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(organism(info.name(), info.eolPage(), info.commonNames(), latinName(genus, info)));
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
        Set<InsectRankName> onPage = eolPages.ranksOnPages(asked).values().stream()
                .filter(methodObserver.validState(Level.WARN, (s, rank) -> s.identifier(rank, "rank")))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        List<InsectSpeciesInfo> speciesInfos = read(methodObserver, "species", named(onPage, InsectSpeciesName.class), species);
        // a species is named by its genus, so the genera read covers the asked genera and those of the species
        Set<InsectGenusName> neededGenera = named(onPage, InsectGenusName.class);
        speciesInfos.forEach(info -> neededGenera.add(info.genusName()));
        Map<InsectGenusName, InsectGenusInfo> genusByName = byName(read(methodObserver, "genus", neededGenera, genera));
        List<InsectFamilyInfo> familyInfos = read(methodObserver, "family", named(onPage, InsectFamilyName.class), families);
        List<InsectOrderInfo> orderInfos = read(methodObserver, "order", named(onPage, InsectOrderName.class), orders);

        Map<EolPageId, CataloguedOrganism> organisms = new LinkedHashMap<>();
        // a species whose genus is missing or broken has no Latin name: counted and left out
        speciesInfos.stream()
                .filter(methodObserver.validState(Level.WARN,
                        (s, info) -> s.namedEntity(genusByName.get(info.genusName()), "genus")))
                .forEach(info -> organisms.put(info.eolPage(), organism(info.name(), info.eolPage(), info.commonNames(),
                        latinName(genusByName.get(info.genusName()), info))));
        for (InsectGenusInfo info : genusByName.values()) {
            if (onPage.contains(info.name())) {
                organisms.put(info.eolPage(), organism(info.name(), info.eolPage(), info.commonNames(),
                        ScientificName.of(NamedValues.value(info.genus()))));
            }
        }
        for (InsectFamilyInfo info : familyInfos) {
            organisms.put(info.eolPage(), organism(info.name(), info.eolPage(), info.commonNames(),
                    ScientificName.of(NamedValues.value(info.family()))));
        }
        for (InsectOrderInfo info : orderInfos) {
            organisms.put(info.eolPage(), organism(info.name(), info.eolPage(), info.commonNames(),
                    ScientificName.of(NamedValues.value(info.order()))));
        }
        return organisms;
    }

    private static CataloguedOrganism organism(EntityName name, EolPageId page, Set<CommonName> commonNames,
                                               ScientificName scientificName) {
        return new CataloguedOrganism(new EntityRef(INSECTS, name), page, OrganismGroup.INSECT,
                DisplayName.ofOrganism(commonNames, scientificName), scientificName);
    }

    private static ScientificName latinName(InsectGenusInfo genus, InsectSpeciesInfo species) {
        return ScientificName.ofSpecies(genus.genus(), species.epithet());
    }

    private static <NAME extends InsectRankName> Set<NAME> named(Set<InsectRankName> ranks, Class<NAME> type) {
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
