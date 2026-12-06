package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.Optional;

@DomainService
class ArachnidQueryImpl implements ArachnidQuery {

    private static final Observer observer = Observer.forClass(ArachnidQueryImpl.class);

    private final OrderQuery orderQuery;
    private final FamilyQuery familyQuery;
    private final GenusQuery genusQuery;
    private final SpeciesQuery speciesQuery;
    private final ObservationQuery observationQuery;
    private final ImageQuery imageQuery;

    ArachnidQueryImpl(OrderQuery orderQuery,
                      FamilyQuery familyQuery,
                      GenusQuery genusQuery,
                      SpeciesQuery speciesQuery,
                      ObservationQuery observationQuery,
                      ImageQuery imageQuery) {
        Objects.requireNonNull(orderQuery, "orderQuery");
        Objects.requireNonNull(familyQuery, "familyQuery");
        Objects.requireNonNull(genusQuery, "genusQuery");
        Objects.requireNonNull(speciesQuery, "speciesQuery");
        Objects.requireNonNull(observationQuery, "observationQuery");
        Objects.requireNonNull(imageQuery, "imageQuery");
        this.orderQuery = orderQuery;
        this.familyQuery = familyQuery;
        this.genusQuery = genusQuery;
        this.speciesQuery = speciesQuery;
        this.observationQuery = observationQuery;
        this.imageQuery = imageQuery;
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
    public ObservationQuery observations() {
        return observationQuery;
    }

    @Override
    public ImageQuery images() {
        return imageQuery;
    }

    @Override
    public Optional<HuntingStrategy> huntingStrategyOf(ArachnidRankName rankName) {
        observer.arguments("huntingStrategyOf", i -> i.identifier(rankName, "rankName")).throwWhenInvalid();
        return switch (rankName) {
            case ArachnidOrderName ignored -> Optional.empty();
            case ArachnidFamilyName family -> familyStrategy(family);
            case ArachnidGenusName genus -> genusQuery.getByName(genus)
                    .flatMap(found -> familyStrategy(found.familyName()));
            case ArachnidSpeciesName species -> speciesQuery.getByName(species)
                    .flatMap(found -> found.huntingStrategy() != null
                            ? Optional.of(found.huntingStrategy())
                            : genusQuery.getByName(found.genusName())
                            .flatMap(genus -> familyStrategy(genus.familyName())));
        };
    }

    /** One family lookup; a family named by a genus or species that has no record is a dangling reference. */
    private Optional<HuntingStrategy> familyStrategy(ArachnidFamilyName familyName) {
        Optional<ArachnidFamily> family = familyQuery.getByName(familyName);
        observer.state("familyStrategy", i -> i.isPresent(family, "family")).observe(Level.WARN);
        return family.map(ArachnidFamily::huntingStrategy);
    }
}
