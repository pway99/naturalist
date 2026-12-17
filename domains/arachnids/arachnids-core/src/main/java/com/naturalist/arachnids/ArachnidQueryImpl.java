package com.naturalist.arachnids;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Objects;
import java.util.Optional;

@DomainService
class ArachnidQueryImpl implements ArachnidQuery {

    private static final Observer observer = Observer.forClass(ArachnidQueryImpl.class);

    private final EolPageQuery eolPageQuery;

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
                      ImageQuery imageQuery,
                      EolPageQuery eolPageQuery) {
        Objects.requireNonNull(orderQuery, "orderQuery");
        Objects.requireNonNull(familyQuery, "familyQuery");
        Objects.requireNonNull(genusQuery, "genusQuery");
        Objects.requireNonNull(speciesQuery, "speciesQuery");
        Objects.requireNonNull(observationQuery, "observationQuery");
        Objects.requireNonNull(imageQuery, "imageQuery");
        Objects.requireNonNull(eolPageQuery, "eolPageQuery");
        this.eolPageQuery = eolPageQuery;
        this.orderQuery = orderQuery;
        this.familyQuery = familyQuery;
        this.genusQuery = genusQuery;
        this.speciesQuery = speciesQuery;
        this.observationQuery = observationQuery;
        this.imageQuery = imageQuery;
    }

    @Override
    public EolPageQuery eolPages() {
        return eolPageQuery;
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

    /**
     * Every record read on the way is observed at {@code WARN}, and an invalid one answers empty rather than
     * being followed. A genus or family that a species or genus names but the store lacks is a dangling
     * reference, our own data out of step, and is counted at {@code WARN} too. A rank the caller names that the
     * store lacks is the caller's input: plain empty, not counted.
     */
    @Override
    public Optional<HuntingStrategy> huntingStrategyOf(ArachnidRankName rankName) {
        MethodObserver methodObserver = observer.forMethod("huntingStrategyOf");
        methodObserver.arguments(i -> i
                .identifier(rankName, "rankName"))
                .throwWhenInvalid();
        return switch (rankName) {
            case ArachnidOrderName ignored -> Optional.empty();
            case ArachnidFamilyName family -> familyQuery.getByName(family)
                    .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "family")))
                    .map(ArachnidFamily::huntingStrategy);
            case ArachnidGenusName genus -> genusQuery.getByName(genus)
                    .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "genus")))
                    // a genus hunts as its family does
                    .flatMap(found -> referencedFamily(methodObserver, found.familyName()))
                    .map(ArachnidFamily::huntingStrategy);
            // the genus and family are read only when the species states no strategy of its own
            case ArachnidSpeciesName species -> speciesQuery.getByName(species)
                    .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "species")))
                    .flatMap(found -> found.huntingStrategy() != null
                            ? found.huntingStrategyOr(null)
                            : referencedGenus(methodObserver, found.genusName())
                            .flatMap(genus -> referencedFamily(methodObserver, genus.familyName()))
                            .flatMap(found::huntingStrategyOr));
        };
    }

    /**
     * The genus a species names, counted under the caller's scope: missing is a dangling reference and
     * invalid is left out, both at {@code WARN}.
     */
    private Optional<ArachnidGenus> referencedGenus(MethodObserver methodObserver, ArachnidGenusName genusName) {
        Optional<ArachnidGenus> genus = genusQuery.getByName(genusName);
        methodObserver.state(i -> i
                .isPresent(genus, "genusFound"))
                .observe(Level.WARN);
        return genus.filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "genus")));
    }

    /**
     * The family a genus names, shared by the genus and species branches and counted under the caller's
     * scope: missing is a dangling reference and invalid is left out, both at {@code WARN}.
     */
    private Optional<ArachnidFamily> referencedFamily(MethodObserver methodObserver, ArachnidFamilyName familyName) {
        Optional<ArachnidFamily> family = familyQuery.getByName(familyName);
        methodObserver.state(i -> i
                .isPresent(family, "familyFound"))
                .observe(Level.WARN);
        return family.filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "family")));
    }
}
