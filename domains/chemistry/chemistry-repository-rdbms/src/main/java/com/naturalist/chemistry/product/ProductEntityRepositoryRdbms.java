package com.naturalist.chemistry.product;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.AbstractEntityRepository;
import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.ddd.NamedValues;
import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * RDBMS adapter for the {@link Product} aggregate. Reads assemble the parent with its formulation
 * ({@code product_compound}) and properties loaded one batched query each; writes persist the
 * parent then the children (child inserts nested-select the numeric ids from names). The reverse
 * {@link #getByCompoundName} resolves the product names for a compound, then assembles them.
 *
 * <p>Each write spans several tables, so it runs through {@link ProductTransaction} as one
 * transaction.
 */
@DomainService
class ProductEntityRepositoryRdbms
        extends AbstractEntityRepository<ProductName, Product>
        implements ProductRepository {

    private final ProductMapper mapper;
    private final ProductTransaction transaction;

    ProductEntityRepositoryRdbms(ProductMapper mapper, ProductTransaction transaction) {
        Objects.requireNonNull(mapper, "mapper");
        Objects.requireNonNull(transaction, "transaction");
        this.mapper = mapper;
        this.transaction = transaction;
    }

    @Override
    protected Optional<Product> doGetByName(ProductName name) {
        ProductDbo parent = mapper.selectByName(NamedValues.value(name));
        if (parent == null) return Optional.empty();
        return Optional.of(assemble(List.of(parent), Set.of(NamedValues.value(name))).get(0));
    }

    @Override
    protected List<Product> doGetByNameSet(Set<ProductName> nameSet) {
        if (nameSet.isEmpty()) return List.of();
        Set<String> slugs = nameSet.stream().map(ProductName::value).collect(Collectors.toSet());
        return assemble(mapper.selectByNameSet(slugs), slugs);
    }

    @Override
    protected Page<Product> doGetPage(PageRequest request) {
        int pageSize = request.pageSize();
        List<ProductDbo> rows = mapper.selectPage(pageSize + 1, request.offset());
        boolean immediateMore = rows.size() > pageSize;
        List<ProductDbo> parents = rows.stream().limit(pageSize).toList();
        Set<String> names = parents.stream().map(p -> p.name).collect(Collectors.toSet());
        List<Product> content = assemble(parents, names);

        int pagesAheadKnown = 0;
        boolean moreBeyondLookahead = immediateMore;
        if (request.lookahead() > 0 && immediateMore) {
            int window = request.lookahead() * pageSize + 1;
            int beyond = mapper.countInWindow(request.offset() + pageSize, window);
            pagesAheadKnown = Math.min(request.lookahead(), (beyond + pageSize - 1) / pageSize);
            moreBeyondLookahead = beyond > request.lookahead() * pageSize;
        } else if (request.lookahead() > 0) {
            moreBeyondLookahead = false;
        }
        return new Page<>(content, request.pageNumber(), pageSize, pagesAheadKnown, moreBeyondLookahead);
    }

    @Override
    protected void doInsert(Product entity) {
        transaction.insert(entity);
    }

    @Override
    protected void doUpdate(Product entity) {
        transaction.update(entity);
    }

    @Override
    protected Product doSave(Product entity) {
        transaction.save(entity);
        return entity;
    }

    @Override
    public List<Product> getByCompoundName(CompoundName compoundName) {
        observer().arguments("getByCompoundName", i -> i.identifier(compoundName, "compoundName"))
                .throwWhenInvalid();
        List<String> productNames = mapper.selectProductNamesByCompoundName(NamedValues.value(compoundName));
        if (productNames.isEmpty()) return List.of();
        return assemble(mapper.selectByNameSet(productNames), Set.copyOf(productNames));
    }

    @Override
    public List<Product> getByCompoundNames(Set<CompoundName> compoundNames) {
        observer().arguments("getByCompoundNames", i -> i.identifierSet(compoundNames, "compoundNames"))
                .throwWhenInvalid();
        if (compoundNames.isEmpty()) return List.of();
        List<String> productNames = mapper.selectProductNamesByCompoundNames(
                compoundNames.stream().map(CompoundName::value).toList());
        if (productNames.isEmpty()) return List.of();
        return assemble(mapper.selectByNameSet(productNames), Set.copyOf(productNames));
    }

    private List<Product> assemble(List<ProductDbo> parents, Set<String> names) {
        if (parents.isEmpty()) return List.of();
        Map<String, Set<CompoundName>> compounds = mapper.selectProductCompounds(names).stream()
                .collect(Collectors.groupingBy(pc -> pc.productName,
                        Collectors.mapping(ProductCompoundDbo::toCompoundName, Collectors.toSet())));
        Map<String, Map<String, String>> properties = mapper.selectProductProperties(names).stream()
                .collect(Collectors.groupingBy(pp -> pp.productName,
                        Collectors.toMap(pp -> pp.propertyKey, ProductPropertyDbo::toValue)));
        return parents.stream()
                .map(p -> p.toEntity(
                        compounds.getOrDefault(p.name, Set.of()),
                        properties.getOrDefault(p.name, Map.of())))
                .toList();
    }
}
