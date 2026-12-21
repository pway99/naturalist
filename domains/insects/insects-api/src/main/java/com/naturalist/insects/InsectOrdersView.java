package com.naturalist.insects;

import com.naturalist.ddd.ReadModel;
import com.naturalist.observability.Constraints;

import java.util.List;
import java.util.function.Consumer;

/**
 * The naturalist app's orders screen (ADR-030 D4): how we get to insects, in the console's three tree rows, and a page
 * of the catalogue's orders. Built by {@link InsectViewQuery#ordersView}; never stored.
 *
 * @param trees      the tree rows down to Class Insecta
 * @param orders     the page's orders, in the catalogue's order
 * @param pageNumber which page this is, from 0
 * @param hasMore    whether a page follows
 */
public record InsectOrdersView(InsectTrees trees, List<InsectOrderCard> orders, int pageNumber, boolean hasMore)
        implements ReadModel {

    @Override
    public Consumer<? extends Constraints> invariants() {
        return i -> i
                .readModel(trees, "trees")
                .observableCollection(orders, "orders")
                .atLeast(pageNumber, 0, "pageNumber");
    }
}
