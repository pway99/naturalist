package com.naturalist.insects;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.insects.lifestage.InsectLifeStageQuery;
import com.naturalist.insects.lifestage.InsectLifeStages;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.Optional;

@DomainService
class InsectQueryImpl implements InsectQuery {

    private static final Observer observer = Observer.forClass(InsectQueryImpl.class);

    private final EolPageQuery eolPageQuery;

    private final SpeciesQuery speciesQuery;
    private final ImageQuery imageQuery;
    private final ObservationQuery observationQuery;
    private final FamilyQuery familyQuery;
    private final GenusQuery genusQuery;
    private final FunctionalRoleQuery functionalRoleQuery;
    private final OrderQuery orderQuery;
    private final CitationQuery citationQuery;
    private final FeatureQuery featureQuery;
    private final InsectFactory insectFactory;

    InsectQueryImpl(SpeciesQuery speciesQuery,
                    ImageQuery imageQuery,
                    FamilyQuery familyQuery,
                    GenusQuery genusQuery,
                    FunctionalRoleQuery functionalRoleQuery,
                    OrderQuery orderQuery,
                    InsectCitationQueryImpl citationQuery,
                    InsectFeatureQueryImpl featureQuery,
                    InsectLifeStageQuery insectLifeStageQuery,
                    ObservationQuery observationQuery,
                    InsectLifeStages lifeStages,
                    EolPageQuery eolPageQuery) {
        Objects.requireNonNull(speciesQuery, "speciesQuery");
        Objects.requireNonNull(imageQuery, "imageQuery");
        Objects.requireNonNull(familyQuery, "familyQuery");
        Objects.requireNonNull(genusQuery, "genusQuery");
        Objects.requireNonNull(functionalRoleQuery, "functionalRoleQuery");
        Objects.requireNonNull(orderQuery, "orderQuery");
        Objects.requireNonNull(citationQuery, "citationQuery");
        Objects.requireNonNull(featureQuery, "featureQuery");
        Objects.requireNonNull(insectLifeStageQuery, "insectLifeStageQuery");
        Objects.requireNonNull(observationQuery, "observationQuery");
        Objects.requireNonNull(lifeStages, "lifeStages");
        Objects.requireNonNull(eolPageQuery, "eolPageQuery");
        this.eolPageQuery = eolPageQuery;
        this.speciesQuery = speciesQuery;
        this.imageQuery = imageQuery;
        this.observationQuery = observationQuery;
        this.familyQuery = familyQuery;
        this.genusQuery = genusQuery;
        this.functionalRoleQuery = functionalRoleQuery;
        this.orderQuery = orderQuery;
        this.citationQuery = citationQuery;
        this.featureQuery = featureQuery;
        this.insectFactory = new InsectFactory(
                speciesQuery, imageQuery, genusQuery, familyQuery, orderQuery,
                insectLifeStageQuery, citationQuery, featureQuery,
                this.functionalRoleQuery, lifeStages);
    }

    @Override
    public EolPageQuery eolPages() {
        return eolPageQuery;
    }

    @Override
    public SpeciesQuery species() {
        return speciesQuery;
    }

    @Override
    public ImageQuery images() {
        return imageQuery;
    }

    @Override
    public ObservationQuery observations() {
        return observationQuery;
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
    public FunctionalRoleQuery functionalRoles() {
        return functionalRoleQuery;
    }

    @Override
    public OrderQuery orders() {
        return orderQuery;
    }

    @Override
    public CitationQuery citations() {
        return citationQuery;
    }

    @Override
    public FeatureQuery features() {
        return featureQuery;
    }

    @Override
    public Optional<Insect> getByName(InsectRankName name) {
        observer.arguments("getByName", i -> i.identifier(name, "name")).throwWhenInvalid();
        return insectFactory.buildByName(name);
    }
}
