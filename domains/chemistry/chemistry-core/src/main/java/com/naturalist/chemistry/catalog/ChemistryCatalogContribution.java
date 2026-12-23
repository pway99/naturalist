package com.naturalist.chemistry.catalog;

import com.naturalist.catalog.CatalogContribution;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.compound.Compound;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.compound.CompoundQuery;
import com.naturalist.chemistry.element.Element;
import com.naturalist.chemistry.element.ElementName;
import com.naturalist.chemistry.element.ElementQuery;
import com.naturalist.chemistry.product.Product;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.chemistry.product.ProductQuery;
import com.naturalist.data.Pages;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * Forward-direction catalog contribution for the chemistry domain. Emits one
 * {@link SearchableEntity} per {@link Compound} and one per {@link Product}
 * with the tokens under which a young naturalist might search:
 *
 * <ul>
 *   <li><b>Compound</b> — slug, {@code commonName}, and chemical formula
 *       (e.g. {@code "calcium-sulfate-dihydrate"}, {@code "Calcium Sulfate
 *       Dihydrate"}, {@code "CaSO4·2H2O"}).</li>
 *   <li><b>Product</b> — slug and {@code displayName} (e.g. {@code "apiguard"},
 *       {@code "Apiguard (Véto-pharma)"}).</li>
 *   <li><b>Element</b> — slug and IUPAC symbol (e.g. {@code "calcium"},
 *       {@code "Ca"}).</li>
 * </ul>
 *
 * <h2>Token collisions are normal</h2>
 * Per the redirect plan's M4′ entry, this contribution emits every derivable
 * token unconditionally — ambiguity filtering is the search index's concern.
 *
 * <h2>Live derivation</h2>
 * {@link #searchableEntities()} returns a fresh stream on every call. Compounds
 * or products added after assembly are reflected automatically.
 */
@DomainService
public class ChemistryCatalogContribution implements CatalogContribution {

    private static final Observer observer = Observer.forClass(ChemistryCatalogContribution.class);

    private static final DomainId DOMAIN = new ChemistryDomain();

    /**
     * Page size for catalog assembly — bulk read, no horizon needed.
     */
    private static final int ASSEMBLY_PAGE_SIZE = 1000;

    private final CompoundQuery.CompoundEntityQuery compounds;
    private final ProductQuery products;
    private final ElementQuery elements;

    public ChemistryCatalogContribution(CompoundQuery.CompoundEntityQuery compounds,
                                        ProductQuery products,
                                        ElementQuery elements) {
        Objects.requireNonNull(compounds, "compounds");
        Objects.requireNonNull(products, "products");
        Objects.requireNonNull(elements, "elements");
        this.compounds = compounds;
        this.products = products;
        this.elements = elements;
    }

    @Override
    public DomainId domain() {
        return DOMAIN;
    }

    @Override
    public Map<String, Function<String, EntityName>> entityNames() {
        return Map.of(
                "element", ElementName::of,
                "compound", CompoundName::of,
                "product", ProductName::of);
    }

    @Override
    public Stream<SearchableEntity> searchableEntities() {
        // Each stored entity is observed at WARN and an invalid one left out, so one bad row cannot
        // fail the whole catalog.
        return Stream.concat(Stream.concat(compoundEntities(), productEntities()), elementEntities());
    }

    private Stream<SearchableEntity> compoundEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, compounds::findPage)
                .filter(observer.validState("compoundEntities", Level.WARN, (s, compound) -> s.namedEntity(compound, "compound")))
                .map(ChemistryCatalogContribution::toSearchableCompound);
    }

    private Stream<SearchableEntity> productEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, products::findPage)
                .filter(observer.validState("productEntities", Level.WARN, (s, product) -> s.namedEntity(product, "product")))
                .map(ChemistryCatalogContribution::toSearchableProduct);
    }

    private Stream<SearchableEntity> elementEntities() {
        return Pages.stream(ASSEMBLY_PAGE_SIZE, elements::findPage)
                .filter(observer.validState("elementEntities", Level.WARN, (s, element) -> s.namedEntity(element, "element")))
                .map(ChemistryCatalogContribution::toSearchableElement);
    }

    private static SearchableEntity toSearchableCompound(Compound compound) {
        EntityRef target = new EntityRef(DOMAIN, compound.name());
        return new SearchableEntity(target, compoundTokens(compound));
    }

    private static SearchableEntity toSearchableProduct(Product product) {
        EntityRef target = new EntityRef(DOMAIN, product.name());
        return new SearchableEntity(target, productTokens(product));
    }

    private static SearchableEntity toSearchableElement(Element element) {
        EntityRef target = new EntityRef(DOMAIN, element.name());
        return new SearchableEntity(target, elementTokens(element));
    }

    private static Stream<String> compoundTokens(Compound compound) {
        return Stream.of(
                NamedValues.value(compound.name()),
                compound.commonName(),
                compound.formula());
    }

    private static Stream<String> productTokens(Product product) {
        return Stream.of(
                NamedValues.value(product.name()),
                product.displayName());
    }

    private static Stream<String> elementTokens(Element element) {
        return Stream.of(
                NamedValues.value(element.name()),
                element.symbol());
    }
}
