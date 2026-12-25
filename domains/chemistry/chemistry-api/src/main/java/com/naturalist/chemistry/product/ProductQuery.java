package com.naturalist.chemistry.product;

import com.naturalist.chemistry.compound.CompoundName;
import com.naturalist.data.EntityQuery;

import java.util.Set;

public interface ProductQuery extends EntityQuery<ProductName, Product, ProductCollection> {

    /**
     * Find all products that contain the given compound in their formulation.
     * The relationship is stored on {@link Product#compounds()} — products are the
     * authoritative side of compound↔product. Returns an empty collection when no
     * product references the compound.
     */
    ProductCollection findByCompoundName(CompoundName compoundName);

    /**
     * Find all products that contain any of the given compounds, each product once, in one batched read.
     * Returns an empty collection when no product references any of them.
     */
    ProductCollection findByCompoundNames(Set<CompoundName> compoundNames);
}
