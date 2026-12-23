package com.naturalist.insects.catalog;

import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.Pages;
import com.naturalist.ddd.EntityName;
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
import com.naturalist.insects.InsectSpeciesInfo;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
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
 * Forward-direction catalog contribution for the insects domain — emits one
 * {@link SearchableEntity} per {@link InsectSpeciesInfo} in the live catalog with
 * the tokens under which a young naturalist might search:
 *
 * <ul>
 *   <li>the species slug (e.g. {@code "hippodamia-convergens"}) — the kernel
 *       indexes this separately so an exact slug hit reports as
 *       {@link com.naturalist.catalog.MatchKind#EXACT_SLUG};</li>
 *   <li>the genus alone when known (e.g. {@code "Hippodamia"});</li>
 *   <li>the scientific binomial when both genus and species are known
 *       (e.g. {@code "Hippodamia convergens"});</li>
 *   <li>the abbreviated binomial when both genus and species are known
 *       (e.g. {@code "H. convergens"});</li>
 *   <li>each {@link CommonName}'s label (e.g. {@code "Convergent Ladybug"})
 *       — locale is a presentation concern, not a search concern, so it
 *       is dropped here.</li>
 * </ul>
 *
 * <h2>Token collisions are normal</h2>
 * Per the redirect plan's M4′ entry, this contribution emits every
 * derivable token unconditionally — ambiguity filtering is the search
 * index's concern, not the contribution's.
 *
 * <h2>Live derivation</h2>
 * {@link #searchableEntities()} returns a fresh stream on every call,
 * reading from the underlying {@link InsectQuery.SpeciesQuery}. Species
 * added to the catalog after assembly are reflected automatically.
 */
@DomainService
public class InsectsCatalogContribution implements CatalogContribution {

    private static final Observer observer = Observer.forClass(InsectsCatalogContribution.class);

    private static final DomainId DOMAIN = new InsectsDomain();

    /**
     * Page size for catalog assembly — bulk read, no horizon needed.
     */
    private static final int ASSEMBLY_PAGE_SIZE = 1000;

    private final InsectQuery.SpeciesQuery species;
    private final InsectQuery.FamilyQuery families;
    private final InsectQuery.GenusQuery genera;
    private final InsectQuery.OrderQuery orders;

    public InsectsCatalogContribution(InsectQuery.SpeciesQuery species,
                                      InsectQuery.FamilyQuery families,
                                      InsectQuery.GenusQuery genera,
                                      InsectQuery.OrderQuery orders) {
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
                "insect-order", InsectOrderName::of,
                "insect-family", InsectFamilyName::of,
                "insect-genus", InsectGenusName::of,
                "insect-species", InsectSpeciesName::of);
    }

    @Override
    public Stream<SearchableEntity> searchableEntities() {
        // Build the genus lookup once per stream so species token assembly can resolve
        // the parent genus's TaxonomicGenus epithet without re-querying per species. Each entity is
        // observed at WARN and an invalid one left out, so one bad row cannot fail the whole catalog.
        List<InsectGenusInfo> allGenera = Pages.stream(ASSEMBLY_PAGE_SIZE, genera::findPage)
                .filter(observer.validState("searchableEntities", Level.WARN, (s, genus) -> s.namedEntity(genus, "genus")))
                .toList();
        Map<InsectGenusName, InsectGenusInfo> genusByName = allGenera.stream()
                .collect(Collectors.toMap(InsectGenusInfo::name, Function.identity()));
        return Stream.of(
                speciesEntities(genusByName),
                familyEntities(),
                allGenera.stream().map(InsectsCatalogContribution::toSearchableGenus),
                orderEntities()
        ).flatMap(s -> s);
    }

    private Stream<SearchableEntity> speciesEntities(Map<InsectGenusName, InsectGenusInfo> genusByName) {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, species::findPage)
                .filter(observer.validState("speciesEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "species")))
                .map(entity -> toSearchableSpecies(entity, genusByName));
    }

    private Stream<SearchableEntity> familyEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, families::findPage)
                .filter(observer.validState("familyEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "family")))
                .map(InsectsCatalogContribution::toSearchableFamily);
    }

    private static SearchableEntity toSearchableSpecies(InsectSpeciesInfo entity,
                                                        Map<InsectGenusName, InsectGenusInfo> genusByName) {
        EntityRef target = new EntityRef(DOMAIN, entity.name());
        return new SearchableEntity(target, tokensFor(entity, genusByName));
    }

    private static SearchableEntity toSearchableFamily(InsectFamilyInfo entity) {
        EntityRef target = new EntityRef(DOMAIN, entity.name());
        return new SearchableEntity(target, tokensFor(entity));
    }

    private static SearchableEntity toSearchableGenus(InsectGenusInfo entity) {
        EntityRef target = new EntityRef(DOMAIN, entity.name());
        return new SearchableEntity(target, tokensFor(entity));
    }

    private static Stream<String> tokensFor(InsectSpeciesInfo entity,
                                            Map<InsectGenusName, InsectGenusInfo> genusByName) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        // Every species has a non-null genusName + epithet after the TaxonomicClassification
        // collapse — referential integrity to the parent genus record is enforced by the
        // species's invariants. A missing parent here would be a catalog data error: counted, and the
        // species keeps only its slug and common-name tokens.
        InsectGenusInfo parentGenus = genusByName.get(entity.genusName());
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

    private static Stream<String> tokensFor(InsectFamilyInfo entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.family()));
        entity.commonNames().forEach(commonName -> tokens.add(commonName.label()));
        return tokens.build();
    }

    private static Stream<String> tokensFor(InsectGenusInfo entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.genus()));
        entity.commonNames().forEach(commonName -> tokens.add(commonName.label()));
        return tokens.build();
    }

    private Stream<SearchableEntity> orderEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, orders::findPage)
                .filter(observer.validState("orderEntities", Level.WARN, (s, entity) -> s.namedEntity(entity, "order")))
                .map(InsectsCatalogContribution::toSearchableOrder);
    }

    private static SearchableEntity toSearchableOrder(InsectOrderInfo entity) {
        EntityRef target = new EntityRef(DOMAIN, entity.name());
        return new SearchableEntity(target, tokensFor(entity));
    }

    private static Stream<String> tokensFor(InsectOrderInfo entity) {
        Stream.Builder<String> tokens = Stream.builder();
        tokens.add(NamedValues.value(entity.name()));
        tokens.add(NamedValues.value(entity.order()));
        entity.commonNames().forEach(commonName -> tokens.add(commonName.label()));
        return tokens.build();
    }
}
