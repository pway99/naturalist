package com.naturalist.insects;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.taxonomy.RankAncestry;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The insects wrapper over {@link RankAncestry}: the single place the insect FK chain
 * (species→genus→family→order) is encoded, as {@link #parentOf}. Shared by
 * {@link InsectCitationQueryImpl} and {@link InsectFeatureQueryImpl}.
 */
@DomainService
class InsectAncestryResolver {

    private static final Observer observer = Observer.forClass(InsectAncestryResolver.class);

    private final InsectQuery.SpeciesQuery speciesQuery;
    private final InsectQuery.GenusQuery genusQuery;
    private final InsectQuery.FamilyQuery familyQuery;

    InsectAncestryResolver(InsectQuery.SpeciesQuery speciesQuery,
                           InsectQuery.GenusQuery genusQuery,
                           InsectQuery.FamilyQuery familyQuery) {
        observer.arguments("constructor", i -> i
                        .notNull(speciesQuery, "speciesQuery")
                        .notNull(genusQuery, "genusQuery")
                        .notNull(familyQuery, "familyQuery"))
                .throwWhenInvalid();
        this.speciesQuery = speciesQuery;
        this.genusQuery = genusQuery;
        this.familyQuery = familyQuery;
    }

    /** The rank's Linnaean ancestry as an ancestor-first ordered set (order → … → subject).
     *  Ordered (LinkedHashSet) so it serves both a batched multi-rank query and ancestor-first
     *  grouping; a Set because the ancestry chain has no duplicate ranks. */
    Set<InsectRankName> ancestry(InsectRankName rankName) {
        observer.arguments("ancestry", i -> i.identifier(rankName, "rankName")).throwWhenInvalid();
        List<InsectRankName> subjectFirst = RankAncestry.ancestry(rankName, this::parentOf); // subject-first
        LinkedHashSet<InsectRankName> ancestorFirst = new LinkedHashSet<>();
        for (int i = subjectFirst.size() - 1; i >= 0; i--) {
            ancestorFirst.add(subjectFirst.get(i));
        }
        return ancestorFirst;
    }

    /** Attributes across the ancestry tagged with source rank (blueprint C2). */
    <A> List<RankAncestry.AtRank<InsectRankName, A>> inherited(
            InsectRankName subject, Function<InsectRankName, List<A>> attributesAt) {
        observer.arguments("inherited", i -> i
                        .identifier(subject, "subject")
                        .notNull(attributesAt, "attributesAt"))
                .throwWhenInvalid();
        return RankAncestry.inherited(subject, this::parentOf, attributesAt);
    }

    /**
     * The insect FK chain: the parent rank of a given rank, empty at the order (or a gap). Each rank read is
     * observed at WARN before its FK is followed; a missing FK still ends the chain.
     */
    private Optional<InsectRankName> parentOf(InsectRankName rankName) {
        MethodObserver methodObserver = observer.forMethod("parentOf");
        return switch (rankName) {
            case InsectSpeciesName s -> speciesQuery.getByName(s).map(species -> {
                methodObserver.state(c -> c.observable(species, "species")).observe(Level.WARN);
                return species.genusName();
            });
            case InsectGenusName g -> genusQuery.getByName(g).map(genus -> {
                methodObserver.state(c -> c.observable(genus, "genus")).observe(Level.WARN);
                return genus.familyName();
            });
            case InsectFamilyName f -> familyQuery.getByName(f).map(family -> {
                methodObserver.state(c -> c.observable(family, "family")).observe(Level.WARN);
                return family.orderName();
            });
            case InsectOrderName o -> Optional.empty();
            case InsectSubspeciesName ss -> Optional.empty();
        };
    }
}
