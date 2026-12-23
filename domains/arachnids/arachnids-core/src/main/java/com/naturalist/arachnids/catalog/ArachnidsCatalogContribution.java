package com.naturalist.arachnids.catalog;

import com.naturalist.arachnids.ArachnidFamily;
import com.naturalist.arachnids.ArachnidFamilyName;
import com.naturalist.arachnids.ArachnidGenus;
import com.naturalist.arachnids.ArachnidGenusName;
import com.naturalist.arachnids.ArachnidOrder;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.arachnids.ArachnidQuery;
import com.naturalist.arachnids.ArachnidSpecies;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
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
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Forward-direction catalog contribution for the arachnids domain: one {@link SearchableEntity} per
 * order, family, genus and species in the live catalog, with the tokens under which a young
 * naturalist might search.
 *
 * <ul>
 *   <li>every rank's slug (the kernel indexes it separately, so an exact slug hit reports as
 *       {@link com.naturalist.catalog.MatchKind#EXACT_SLUG});</li>
 *   <li>the rank's scientific name (order, family or genus epithet);</li>
 *   <li>for a species, its genus alone, the binomial ({@code "Misumessus oblongus"}) and the abbreviated
 *       binomial ({@code "M. oblongus"}) when the parent genus is known;</li>
 *   <li>each common name's label, locale dropped (a presentation concern, not a search concern).</li>
 * </ul>
 *
 * <p>Token collisions are normal: every derivable token is emitted, and ambiguity is the search index's
 * concern. {@link #searchableEntities()} returns a fresh stream on every call, so records added after
 * assembly are reflected.
 */
@DomainService
public class ArachnidsCatalogContribution implements CatalogContribution {

    private static final Observer observer = Observer.forClass(ArachnidsCatalogContribution.class);

    private static final DomainId DOMAIN = new ArachnidsDomain();

    /** Page size for catalog assembly: a bulk read, no horizon needed. */
    private static final int ASSEMBLY_PAGE_SIZE = 1000;

    private final ArachnidQuery.SpeciesQuery species;
    private final ArachnidQuery.FamilyQuery families;
    private final ArachnidQuery.GenusQuery genera;
    private final ArachnidQuery.OrderQuery orders;

    public ArachnidsCatalogContribution(ArachnidQuery.SpeciesQuery species,
                                        ArachnidQuery.FamilyQuery families,
                                        ArachnidQuery.GenusQuery genera,
                                        ArachnidQuery.OrderQuery orders) {
        Objects.requireNonNull(species, "species");
        Objects.requireNonNull(families, "families");
        Objects.requireNonNull(genera, "genera");
        Objects.requireNonNull(orders, "orders");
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
                "arachnid-order", ArachnidOrderName::of,
                "arachnid-family", ArachnidFamilyName::of,
                "arachnid-genus", ArachnidGenusName::of,
                "arachnid-species", ArachnidSpeciesName::of);
    }

    @Override
    public Stream<SearchableEntity> searchableEntities() {
        // The genus lookup is built once per stream so a species' tokens can name its parent genus without a
        // query per species. Each entity is observed at WARN and an invalid one left out, so one bad row
        // cannot fail the whole catalog.
        List<ArachnidGenus> allGenera = Pages.stream(ASSEMBLY_PAGE_SIZE, genera::findPage)
                .filter(observer.validState("searchableEntities", Level.WARN, (s, genus) -> s.namedEntity(genus, "genus")))
                .toList();
        Map<ArachnidGenusName, ArachnidGenus> genusByName = allGenera.stream()
                .collect(Collectors.toMap(ArachnidGenus::name, Function.identity()));
        return Stream.of(
                speciesEntities(genusByName),
                familyEntities(),
                allGenera.stream().map(ArachnidsCatalogContribution::toSearchableGenus),
                orderEntities()
        ).flatMap(s -> s);
    }

    private Stream<SearchableEntity> speciesEntities(Map<ArachnidGenusName, ArachnidGenus> genusByName) {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, species::findPage)
                .filter(observer.validState("speciesEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "species")))
                .map(entity -> new SearchableEntity(new EntityRef(DOMAIN, entity.name()), tokensFor(entity, genusByName)));
    }

    private Stream<SearchableEntity> familyEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, families::findPage)
                .filter(observer.validState("familyEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "family")))
                .map(entity -> new SearchableEntity(new EntityRef(DOMAIN, entity.name()), tokensFor(entity)));
    }

    private Stream<SearchableEntity> orderEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, orders::findPage)
                .filter(observer.validState("orderEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "order")))
                .map(entity -> new SearchableEntity(new EntityRef(DOMAIN, entity.name()), tokensFor(entity)));
    }

    private static SearchableEntity toSearchableGenus(ArachnidGenus entity) {
        return new SearchableEntity(new EntityRef(DOMAIN, entity.name()), tokensFor(entity));
    }

    private static Stream<String> tokensFor(ArachnidSpecies entity, Map<ArachnidGenusName, ArachnidGenus> genusByName) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        // A species' invariants make its genus reference non-null, but the parent record can still be absent
        // from the catalog: counted, and the species keeps only its slug and common-name tokens.
        ArachnidGenus parentGenus = genusByName.get(entity.genusName());
        if (!observer.state("tokensFor", s -> s.namedEntity(parentGenus, "parentGenus"))
                .observe(Level.WARN)
                .isNotValid()) {
            TaxonomicGenus genusEpithet = parentGenus.genus();
            String speciesEpithet = NamedValues.value(entity.epithet());
            tokens.add(NamedValues.value(genusEpithet));
            tokens.add(NamedValues.value(genusEpithet) + " " + speciesEpithet);
            tokens.add(NamedValues.value(genusEpithet).charAt(0) + ". " + speciesEpithet);
        }
        entity.commonNames().forEach(commonName -> tokens.add(commonName.label()));
        return tokens.build();
    }

    private static Stream<String> tokensFor(ArachnidFamily entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.family()));
        entity.commonNames().forEach(commonName -> tokens.add(commonName.label()));
        return tokens.build();
    }

    private static Stream<String> tokensFor(ArachnidGenus entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.genus()));
        entity.commonNames().forEach(commonName -> tokens.add(commonName.label()));
        return tokens.build();
    }

    private static Stream<String> tokensFor(ArachnidOrder entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.order()));
        entity.commonNames().forEach(commonName -> tokens.add(commonName.label()));
        return tokens.build();
    }
}
