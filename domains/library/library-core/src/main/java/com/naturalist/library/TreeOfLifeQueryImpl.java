package com.naturalist.library;

import com.naturalist.clades.CladeName;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Optional;

@DomainService
class TreeOfLifeQueryImpl implements TreeOfLifeQuery {

    private static final Observer observer = Observer.forClass(TreeOfLifeQueryImpl.class);
    private final CladeViewFactory factory;

    TreeOfLifeQueryImpl() {
        this.factory = new CladeViewFactory();
    }

    @Override
    public Optional<CladeView> getByName(CladeName name) {
        observer.arguments("getByName", i -> i.entityName(name, "name")).throwWhenInvalid();
        return factory.buildByName(name);
    }

    @Override
    public List<CladeStep> ancestry(CladeName name) {
        observer.arguments("ancestry", i -> i.entityName(name, "name")).throwWhenInvalid();
        return factory.buildAncestry(name);
    }

    @Override
    public CladeTreeNode tree() {
        return factory.buildTree();
    }
}
