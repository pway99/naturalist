package com.naturalist.chemistry.product;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityRepository;

import java.util.List;
import java.util.Set;

interface ProductRepository extends EntityRepository<ProductName, Product> {

    List<Product> getByCompoundName(CompoundName compoundName);

    /** Every product whose formulation includes any of the given compounds, each product once. */
    List<Product> getByCompoundNames(Set<CompoundName> compoundNames);
}
