package com.naturalist.chemistry.product;

import com.naturalist.chemistry.TestChemistryIdentifiers;
import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.NaturalistTestExtension;
import com.naturalist.test.context.Wired;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ProductQueryImplTest {
    @RegisterExtension
    NaturalistTestExtension nte = NaturalistTestExtension.create();

    @Wired
    ProductRepository repository;
    @Wired
    ProductQuery productQuery;

    @Test
    void findByNameSet_happyPath() {
        Set<ProductName> productNames = Set.of(
                TestChemistryIdentifiers.Products.Apiguard.name,
                TestChemistryIdentifiers.Products.TpsCalmagOac.name
        );
        List<Product> expected = repository.getByEntityNameSet(productNames);
        assertThat(expected)
                .hasSize(2)
                .extracting(Product::name)
                .containsAnyElementsOf(productNames);

        ProductCollection pc = productQuery.findByNameSet(productNames);

        assertThat(pc).isNotNull();
        assertThat(pc.size()).isEqualTo(2);
        assertThat(pc.stream().toList())
                .containsExactlyElementsOf(expected);
    }

    @Test
    void findByCompoundName_happyPath() {
        CompoundName thymol = TestChemistryIdentifiers.Compounds.Thymol.name;

        ProductCollection pc = productQuery.findByCompoundName(thymol);

        assertThat(pc).isNotNull();
        assertThat(pc.stream().toList())
                .extracting(Product::name)
                .contains(TestChemistryIdentifiers.Products.Apiguard.name);
        assertThat(pc.stream().toList()).allSatisfy(product ->
                assertThat(product.compounds()).contains(thymol));
    }

    @Test
    void findByCompoundNames_happyPath() {
        ProductCollection pc = productQuery.findByCompoundNames(Set.of(
                TestChemistryIdentifiers.Compounds.Thymol.name,
                TestChemistryIdentifiers.Compounds.CalciumChloride.name));

        assertThat(pc.stream().toList())
                .extracting(Product::name)
                .contains(TestChemistryIdentifiers.Products.Apiguard.name,
                        TestChemistryIdentifiers.Products.BonideRotStopRtu.name);
    }
}
