package com.naturalist.chemistry.catalog;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.catalog.EntityRelations;
import com.naturalist.catalog.NodeSummary;
import com.naturalist.catalog.Relation;
import com.naturalist.chemistry.ChemistryDomain;
import com.naturalist.chemistry.compound.Compound;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.chemistry.compound.CompoundQuery;
import com.naturalist.chemistry.product.Product;
import com.naturalist.chemistry.product.ProductName;
import com.naturalist.chemistry.product.ProductQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.resilience.ResilienceExempt;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * The chemistry domain's share of the cross-domain relationship graph. It owns one link, {@code contains} (a
 * product to a compound in its formulation); the plants and insects that make or store a compound own theirs.
 * It describes its compounds and products, so a node carries its name and way back to the chemistry page, and
 * a compound its formula.
 *
 * <h2>Batched</h2>
 * Each call reads each query at most once, over sets.
 */
@DomainService
@ResilienceExempt(reason = "RelationshipGraph wraps each call to this provider in the catalog.fanout timeout and breaker, so the provider injects nothing (the caller-side shape of EntityReferences).")
public class ChemistryRelations implements EntityRelations {

    private static final Observer observer = Observer.forClass(ChemistryRelations.class);

    private static final DomainId CHEMISTRY = new ChemistryDomain();
    private static final String COMPOUND_KIND = "compound";
    private static final String PRODUCT_KIND = "product";
    private static final String CONTAINS = "contains";

    private final CompoundQuery.CompoundEntityQuery compounds;
    private final ProductQuery products;

    public ChemistryRelations(CompoundQuery.CompoundEntityQuery compounds, ProductQuery products) {
        Objects.requireNonNull(compounds, "compounds");
        Objects.requireNonNull(products, "products");
        this.compounds = compounds;
        this.products = products;
    }

    @Override
    public DomainId domain() {
        return CHEMISTRY;
    }

    /** The catalogued compound with this slug or, when there is none, the product. */
    @Override
    public Optional<EntityRef> resolve(String slug) {
        MethodObserver methodObserver = observer.forMethod("resolve");
        // a slug typed into a URL is not always a name: counted, and answered as no such compound
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        CompoundName name = CompoundName.of(slug);
        if (methodObserver.state(s -> s.entityName(name, "name")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        Optional<EntityRef> compound = compounds.getByName(name).map(found -> new EntityRef(CHEMISTRY, found.name()));
        if (compound.isPresent()) {
            return compound;
        }
        ProductName productName = ProductName.of(slug);
        if (methodObserver.state(s -> s.entityName(productName, "productName")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return products.getByName(productName).map(found -> new EntityRef(CHEMISTRY, found.name()));
    }

    /** The {@code CompoundName} a link names by slug, catalogued or not: what the graph may centre on before anyone catalogues it. */
    @Override
    public Optional<EntityRef> named(String slug) {
        MethodObserver methodObserver = observer.forMethod("named");
        // a slug typed into a URL is not always a name: counted, and answered as naming nothing
        if (methodObserver.arguments(i -> i.kebabFormat(slug, "slug")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        CompoundName name = CompoundName.of(slug);
        if (methodObserver.state(s -> s.entityName(name, "name")).observe(Level.WARN).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(new EntityRef(CHEMISTRY, name));
    }

    @Override
    public Stream<Relation> relationsTouching(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("relationsTouching");
        if (methodObserver.arguments(i -> i.notNull(refs, "refs")).observe(Level.WARN).isNotValid()) {
            return Stream.empty();
        }
        // one broken ref is counted and left out; the rest of the set is still answered
        List<EntityRef> asked = refs.stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, ref) -> s.valueObject(ref, "ref")))
                .toList();
        Set<CompoundName> compoundNames = compoundNamesIn(asked);
        Set<ProductName> productNames = productNamesIn(asked);

        // a product reached both ways, by its own name and by a compound it contains, is linked once
        Map<ProductName, Product> found = new LinkedHashMap<>();
        if (!productNames.isEmpty()) {
            products.findByNameSet(productNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, product) -> s.namedEntity(product, "product")))
                    .forEach(product -> found.putIfAbsent(product.name(), product));
        }
        if (!compoundNames.isEmpty()) {
            products.findByCompoundNames(compoundNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, product) -> s.namedEntity(product, "product")))
                    .forEach(product -> found.putIfAbsent(product.name(), product));
        }

        List<Relation> touching = new ArrayList<>();
        for (Product product : found.values()) {
            for (CompoundName compound : product.compounds()) {
                if (productNames.contains(product.name()) || compoundNames.contains(compound)) {
                    touching.add(new Relation(new EntityRef(CHEMISTRY, product.name()), CONTAINS,
                            new EntityRef(CHEMISTRY, compound), null, null));
                }
            }
        }
        return touching.stream();
    }

    @Override
    public Stream<NodeSummary> describe(Set<EntityRef> refs) {
        MethodObserver methodObserver = observer.forMethod("describe");
        if (methodObserver.arguments(i -> i.notNull(refs, "refs")).observe(Level.WARN).isNotValid()) {
            return Stream.empty();
        }
        // one broken ref is counted and left out; the rest of the set is still answered
        List<EntityRef> asked = refs.stream()
                .filter(methodObserver.validArguments(Level.WARN, (s, ref) -> s.valueObject(ref, "ref")))
                .toList();
        Set<CompoundName> compoundNames = compoundNamesIn(asked);
        Set<ProductName> productNames = productNamesIn(asked);
        List<NodeSummary> summaries = new ArrayList<>();
        if (!compoundNames.isEmpty()) {
            compounds.findByNameSet(compoundNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, compound) -> s.namedEntity(compound, "compound")))
                    .map(ChemistryRelations::summary)
                    .forEach(summaries::add);
        }
        if (!productNames.isEmpty()) {
            products.findByNameSet(productNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, product) -> s.namedEntity(product, "product")))
                    .map(ChemistryRelations::summary)
                    .forEach(summaries::add);
        }
        return summaries.stream();
    }

    private static Set<CompoundName> compoundNamesIn(List<EntityRef> refs) {
        Set<CompoundName> names = new LinkedHashSet<>();
        for (EntityRef ref : refs) {
            if (ref.domain().equals(CHEMISTRY) && ref.name() instanceof CompoundName name) {
                names.add(name);
            }
        }
        return names;
    }

    private static Set<ProductName> productNamesIn(List<EntityRef> refs) {
        Set<ProductName> names = new LinkedHashSet<>();
        for (EntityRef ref : refs) {
            if (ref.domain().equals(CHEMISTRY) && ref.name() instanceof ProductName name) {
                names.add(name);
            }
        }
        return names;
    }

    private static NodeSummary summary(Compound compound) {
        return new NodeSummary(new EntityRef(CHEMISTRY, compound.name()), COMPOUND_KIND, compound.commonName(),
                compound.compoundInfo().formula(), null, true, null);
    }

    private static NodeSummary summary(Product product) {
        return new NodeSummary(new EntityRef(CHEMISTRY, product.name()), PRODUCT_KIND, product.displayName(),
                null, null, true, null);
    }
}
