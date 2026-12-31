package com.naturalist.vertebrates.catalog;

import com.naturalist.vertebrates.VertebrateFamily;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenus;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrder;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateQuery;
import com.naturalist.vertebrates.VertebrateSpecies;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.vertebrates.VertebratesDomain;
import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.Pages;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.TaxonomicGenus;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Forward-direction catalog contribution for the vertebrates domain: one {@link SearchEntry} per
 * order, family, genus and species in the live catalog, with the tokens under which a young
 * naturalist might search.
 *
 * <ul>
 *   <li>every rank's slug (the kernel indexes it separately, so an exact slug hit reports as
 *       {@link com.naturalist.catalog.MatchKind#EXACT_SLUG});</li>
 *   <li>the rank's scientific name (order, family or genus epithet);</li>
 *   <li>for a species, its genus alone, the binomial ({@code "Calypte anna"}) and the abbreviated
 *       binomial ({@code "C. anna"}) when the parent genus is known;</li>
 *   <li>each common name's label, locale dropped (a presentation concern, not a search concern).</li>
 * </ul>
 *
 * <p>Token collisions are normal: every derivable token is emitted, and ambiguity is the search index's
 * concern. {@link #searchEntries()} returns a fresh stream on every call, so records added after
 * assembly are reflected.
 */
@DomainService
public class VertebratesCatalogContribution implements CatalogContribution {

    private static final Observer observer = Observer.forClass(VertebratesCatalogContribution.class);

    private static final DomainId DOMAIN = new VertebratesDomain();

    /** Page size for catalog assembly: a bulk read, no horizon needed. */
    private static final int ASSEMBLY_PAGE_SIZE = 1000;

    private final VertebrateQuery.SpeciesQuery species;
    private final VertebrateQuery.FamilyQuery families;
    private final VertebrateQuery.GenusQuery genera;
    private final VertebrateQuery.OrderQuery orders;

    public VertebratesCatalogContribution(VertebrateQuery.SpeciesQuery species,
                                          VertebrateQuery.FamilyQuery families,
                                          VertebrateQuery.GenusQuery genera,
                                          VertebrateQuery.OrderQuery orders) {
        this.species = species;
        this.families = families;
        this.genera = genera;
        this.orders = orders;
    }

    @Override
    public DomainId domain() {
        return DOMAIN;
    }

    @Override
    public Map<String, Function<String, EntityName>> entityNames() {
        return Map.of(
                "vertebrate-order", VertebrateOrderName::of,
                "vertebrate-family", VertebrateFamilyName::of,
                "vertebrate-genus", VertebrateGenusName::of,
                "vertebrate-species", VertebrateSpeciesName::of);
    }

    @Override
    public Stream<SearchEntry> searchEntries() {
        // The genus lookup is built once per stream so a species' tokens can name its parent genus without a
        // query per species. Each entity is observed at WARN and an invalid one left out, so one bad row
        // cannot fail the whole catalog.
        List<VertebrateGenus> allGenera = Pages.stream(ASSEMBLY_PAGE_SIZE, genera::findPage)
                .filter(observer.validState("searchEntries", Level.WARN, (s, genus) -> s.namedEntity(genus, "genus")))
                .toList();
        Map<VertebrateGenusName, VertebrateGenus> genusByName = allGenera.stream()
                .collect(Collectors.toMap(VertebrateGenus::name, Function.identity()));
        return Stream.of(
                speciesEntities(genusByName),
                familyEntities(),
                allGenera.stream().map(VertebratesCatalogContribution::toSearchableGenus),
                orderEntities()
        ).flatMap(s -> s);
    }

    private Stream<SearchEntry> speciesEntities(Map<VertebrateGenusName, VertebrateGenus> genusByName) {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, species::findPage)
                .filter(observer.validState("speciesEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "species")))
                .map(entity -> new SearchEntry(new EntityRef(DOMAIN, entity.name()), tokensFor(entity, genusByName)));
    }

    private Stream<SearchEntry> familyEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, families::findPage)
                .filter(observer.validState("familyEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "family")))
                .map(entity -> new SearchEntry(new EntityRef(DOMAIN, entity.name()), tokensFor(entity)));
    }

    private Stream<SearchEntry> orderEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, orders::findPage)
                .filter(observer.validState("orderEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "order")))
                .map(entity -> new SearchEntry(new EntityRef(DOMAIN, entity.name()), tokensFor(entity)));
    }

    private static SearchEntry toSearchableGenus(VertebrateGenus entity) {
        return new SearchEntry(new EntityRef(DOMAIN, entity.name()), tokensFor(entity));
    }

    private static Stream<String> tokensFor(VertebrateSpecies entity, Map<VertebrateGenusName, VertebrateGenus> genusByName) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        // A species' invariants make its genus reference non-null, but the parent record can still be absent
        // from the catalog: counted, and the species keeps only its slug and common-name tokens.
        VertebrateGenus parentGenus = genusByName.get(entity.genusName());
        if (!observer.state("tokensFor", s -> s.namedEntity(parentGenus, "parentGenus"))
                .observe(Level.WARN)
                .isNotValid()) {
            TaxonomicGenus genusEpithet = parentGenus.genus();
            String speciesEpithet = NamedValues.value(entity.epithet());
            tokens.add(NamedValues.value(genusEpithet));
            tokens.add(NamedValues.value(genusEpithet) + " " + speciesEpithet);
            tokens.add(NamedValues.value(genusEpithet).charAt(0) + ". " + speciesEpithet);
        }
        entity.commonNames().forEach(commonName -> tokens.add(NamedValues.value(commonName)));
        return tokens.build();
    }

    private static Stream<String> tokensFor(VertebrateFamily entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.family()));
        entity.commonNames().forEach(commonName -> tokens.add(NamedValues.value(commonName)));
        return tokens.build();
    }

    private static Stream<String> tokensFor(VertebrateGenus entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.genus()));
        entity.commonNames().forEach(commonName -> tokens.add(NamedValues.value(commonName)));
        return tokens.build();
    }

    private static Stream<String> tokensFor(VertebrateOrder entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.order()));
        entity.commonNames().forEach(commonName -> tokens.add(NamedValues.value(commonName)));
        return tokens.build();
    }
}
