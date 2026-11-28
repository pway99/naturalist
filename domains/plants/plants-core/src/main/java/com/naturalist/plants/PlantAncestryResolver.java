package com.naturalist.plants;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.RankAncestry;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The plants wrapper over {@link RankAncestry}: the single place the plant FK chain
 * (species→genus→family→order) is encoded, as {@link #parentOf}. Mirrors
 * {@code InsectAncestryResolver}.
 */
@DomainService
class PlantAncestryResolver {

    private static final Observer observer = Observer.forClass(PlantAncestryResolver.class);

    private final PlantQuery.SpeciesQuery speciesQuery;
    private final PlantQuery.GenusQuery genusQuery;
    private final PlantQuery.FamilyQuery familyQuery;

    PlantAncestryResolver(PlantQuery.SpeciesQuery speciesQuery,
                          PlantQuery.GenusQuery genusQuery,
                          PlantQuery.FamilyQuery familyQuery) {
        observer.arguments("constructor", i -> i
                .notNull(speciesQuery, "speciesQuery")
                .notNull(genusQuery, "genusQuery")
                .notNull(familyQuery, "familyQuery"))
                .throwWhenInvalid();
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
    }

    /** The rank's Linnaean ancestry as an ancestor-first ordered set (order → … → subject). */
    Set<PlantRankName> ancestry(PlantRankName rankName) {
        observer.arguments("ancestry", i -> i.identifier(rankName, "rankName")).throwWhenInvalid();
        List<PlantRankName> subjectFirst = RankAncestry.ancestry(rankName, this::parentOf);
        LinkedHashSet<PlantRankName> ancestorFirst = new LinkedHashSet<>();
        for (int i = subjectFirst.size() - 1; i >= 0; i--) {
            ancestorFirst.add(subjectFirst.get(i));
        }
        return ancestorFirst;
    }

    /**
     * The plant FK chain: the parent rank of a given rank, empty at the order (or a gap). A stored
     * rank record that fails its invariants is observed at WARN and ends the walk there, so its FK
     * is never followed.
     */
    private Optional<PlantRankName> parentOf(PlantRankName rankName) {
        MethodObserver methodObserver = observer.forMethod("parentOf");
        return switch (rankName) {
            case PlantSpeciesName s -> speciesQuery.getByName(s)
                    .filter(species -> !methodObserver.state(i -> i.namedEntity(species, "species"))
                            .observe(Level.WARN)
                            .isNotValid())
                    .map(PlantSpecies::genusName);
            case PlantGenusName g -> genusQuery.getByName(g)
                    .filter(genus -> !methodObserver.state(i -> i.namedEntity(genus, "genus"))
                            .observe(Level.WARN)
                            .isNotValid())
                    .map(PlantGenus::familyName);
            case PlantFamilyName f -> familyQuery.getByName(f)
                    .filter(family -> !methodObserver.state(i -> i.namedEntity(family, "family"))
                            .observe(Level.WARN)
                            .isNotValid())
                    .map(PlantFamily::orderName);
            case PlantOrderName o -> Optional.empty();
        };
    }
}
