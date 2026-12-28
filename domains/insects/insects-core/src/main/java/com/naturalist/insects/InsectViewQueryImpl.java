package com.naturalist.insects;

import com.naturalist.data.Page;
import com.naturalist.data.PageRequest;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.library.TreeOfLifeQuery;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Observer;
import org.jspecify.annotations.Nullable;

import java.util.Optional;
import java.util.Set;

@DomainService
class InsectViewQueryImpl implements InsectViewQuery {
    private static final Observer observer = Observer.forClass(InsectViewQueryImpl.class);

    private final InsectViewFactory viewFactory;
    private final InsectSpeciesViews speciesViews;
    private final InsectOrdersViews ordersViews;

    InsectViewQueryImpl(InsectQuery insectQuery, TreeOfLifeQuery treeOfLifeQuery, InsectLifeStages lifeStages) {
        this.viewFactory = new InsectViewFactory(insectQuery);
        InsectTreeBuilder trees = new InsectTreeBuilder(treeOfLifeQuery);
        this.speciesViews = new InsectSpeciesViews(viewFactory, trees);
        this.ordersViews = new InsectOrdersViews(insectQuery, lifeStages, trees);
    }

    @Override
    public Optional<InsectViews.RankPage> rankPage(InsectRankName name, @Nullable NaturalistName viewer) {
        observer.arguments("rankPage", i -> i
                .identifier(name, "name")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        return viewFactory.buildRankPage(name, viewer);
    }

    @Override
    public Optional<InsectSpeciesView> speciesView(InsectSpeciesName species, @Nullable NaturalistName viewer) {
        observer.arguments("speciesView", i -> i
                .entityName(species, "species")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        return speciesViews.of(species, viewer);
    }

    @Override
    public Page<InsectViews.SpeciesCard> speciesCards(PageRequest request, @Nullable NaturalistName viewer) {
        observer.arguments("speciesCards", i -> i
                .criteria(request, "request")
                .entityNameOrNull(viewer, "viewer"))
                .throwWhenInvalid();
        return viewFactory.speciesCards(request, viewer);
    }

    @Override
    public Page<InsectViews.SpeciesCard> collectedBy(NaturalistName viewer, Set<InsectSpeciesName> recordedElsewhere,
                                                     PageRequest request) {
        observer.arguments("collectedBy", i -> i
                .entityName(viewer, "viewer")
                .entityNameCollection(recordedElsewhere, "recordedElsewhere")
                .criteria(request, "request"))
                .throwWhenInvalid();
        return viewFactory.collectedBy(viewer, recordedElsewhere, request);
    }

    @Override
    public InsectOrdersView ordersView(PageRequest request) {
        observer.arguments("ordersView", i -> i.criteria(request, "request")).throwWhenInvalid();
        return ordersViews.of(request);
    }

    @Override
    public Page<InsectViews.RankCard> orderCards(PageRequest request) {
        observer.arguments("orderCards", i -> i.criteria(request, "request")).throwWhenInvalid();
        return viewFactory.orderCards(request);
    }

    @Override
    public Page<InsectViews.RankCard> familyCards(PageRequest request) {
        observer.arguments("familyCards", i -> i.criteria(request, "request")).throwWhenInvalid();
        return viewFactory.familyCards(request);
    }

    @Override
    public Page<InsectViews.RankCard> genusCards(PageRequest request) {
        observer.arguments("genusCards", i -> i.criteria(request, "request")).throwWhenInvalid();
        return viewFactory.genusCards(request);
    }
}
