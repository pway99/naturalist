package com.naturalist.vertebrates;

import com.naturalist.infrastructure.DomainService;

import java.util.List;
import java.util.Optional;

@DomainService
class VertebrateQueryImpl implements VertebrateQuery {

    private final OrderQuery orderQuery;
    private final FamilyQuery familyQuery;
    private final GenusQuery genusQuery;
    private final SpeciesQuery speciesQuery;
    private final DietQuery dietQuery;
    private final ActivityQuery activityQuery;
    private final ObservationQuery observationQuery;
    private final ImageQuery imageQuery;
    private final EolPageQuery eolPageQuery;
    private final VertebrateFactsFactory factsFactory;

    VertebrateQueryImpl(OrderQuery orderQuery,
                        FamilyQuery familyQuery,
                        GenusQuery genusQuery,
                        SpeciesQuery speciesQuery,
                        DietQuery dietQuery,
                        ActivityQuery activityQuery,
                        ObservationQuery observationQuery,
                        ImageQuery imageQuery,
                        EolPageQuery eolPageQuery,
                        VertebrateFactsFactory factsFactory) {
        this.orderQuery = orderQuery;
        this.familyQuery = familyQuery;
        this.genusQuery = genusQuery;
        this.speciesQuery = speciesQuery;
        this.dietQuery = dietQuery;
        this.activityQuery = activityQuery;
        this.observationQuery = observationQuery;
        this.imageQuery = imageQuery;
        this.eolPageQuery = eolPageQuery;
        this.factsFactory = factsFactory;
    }

    @Override
    public OrderQuery orders() {
        return orderQuery;
    }

    @Override
    public FamilyQuery families() {
        return familyQuery;
    }

    @Override
    public GenusQuery genera() {
        return genusQuery;
    }

    @Override
    public SpeciesQuery species() {
        return speciesQuery;
    }

    @Override
    public DietQuery diets() {
        return dietQuery;
    }

    @Override
    public ActivityQuery activities() {
        return activityQuery;
    }

    @Override
    public ObservationQuery observations() {
        return observationQuery;
    }

    @Override
    public ImageQuery images() {
        return imageQuery;
    }

    @Override
    public EolPageQuery eolPages() {
        return eolPageQuery;
    }

    @Override
    public Optional<VertebrateFacts> factsOf(VertebrateRankName rank) {
        return factsFactory.factsOf(rank);
    }

    @Override
    public VertebrateFacts factsOf(VertebrateOrder order, List<VertebrateRankName> ranks) {
        return factsFactory.factsOf(order, ranks);
    }
}
