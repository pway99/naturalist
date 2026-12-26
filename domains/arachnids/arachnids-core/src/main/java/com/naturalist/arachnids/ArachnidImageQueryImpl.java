package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.ImageCollection;
import com.naturalist.arachnids.ArachnidEntityCollections.ImageGallery;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observation.OrganismImage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@DomainService
class ArachnidImageQueryImpl
        extends AbstractEntityQuery<
        ArachnidImageId,
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>,
        ImageCollection,
        ArachnidRepository.ImageRepository>
        implements ArachnidQuery.ImageQuery {

    private final ArachnidQuery.FamilyQuery familyQuery;
    private final ArachnidQuery.GenusQuery genusQuery;
    private final ArachnidQuery.SpeciesQuery speciesQuery;

    ArachnidImageQueryImpl(ArachnidRepository.ImageRepository repository,
                           ArachnidQuery.FamilyQuery familyQuery,
                           ArachnidQuery.GenusQuery genusQuery,
                           ArachnidQuery.SpeciesQuery speciesQuery) {
        super(repository);
        this.familyQuery = familyQuery;
        this.genusQuery = genusQuery;
        this.speciesQuery = speciesQuery;
    }

    @Override
    public ImageCollection findByNameSet(Set<ArachnidImageId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ImageCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public ImageCollection forParentName(ArachnidRankName parentName) {
        observer().arguments("forParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return ImageCollection.of(repository().getByParentName(parentName));
    }

    @Override
    public ImageCollection forParentNames(Set<ArachnidRankName> parentNames) {
        observer().arguments("forParentNames", i -> i.observableCollection(parentNames, "parentNames"))
                .throwWhenInvalid();
        return ImageCollection.of(repository().getByParentNames(parentNames));
    }

    @Override
    public ImageGallery forRankHierarchies(Set<ArachnidRankName> rankNames) {
        MethodObserver methodObserver = observer().forMethod("forRankHierarchies");
        methodObserver.arguments(i -> i.observableCollection(rankNames, "rankNames")).throwWhenInvalid();

        // Attribute every rank in a root's subtree to that root, one batched taxonomy query per
        // level across the whole forest, never one subtree walk per root.
        Map<ArachnidRankName, ArachnidRankName> rootOf = new LinkedHashMap<>();
        for (ArachnidRankName root : rankNames) {
            rootOf.put(root, root);
        }

        Set<ArachnidOrderName> orderRoots = ofType(rankNames, ArachnidOrderName.class);
        if (!orderRoots.isEmpty()) {
            for (ArachnidFamily family : familyQuery.forOrderNames(orderRoots).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, f) -> c.namedEntity(f, "family"))).toList()) {
                rootOf.putIfAbsent(family.name(), rootOf.get(family.orderName()));
            }
        }

        Set<ArachnidFamilyName> familyNames = ofType(rootOf.keySet(), ArachnidFamilyName.class);
        if (!familyNames.isEmpty()) {
            for (ArachnidGenus genus : genusQuery.forFamilyNames(familyNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, g) -> c.namedEntity(g, "genus"))).toList()) {
                ArachnidRankName root = rootOf.get(genus.familyName());
                if (root != null) {
                    rootOf.putIfAbsent(genus.name(), root);
                }
            }
        }

        Set<ArachnidGenusName> genusNames = ofType(rootOf.keySet(), ArachnidGenusName.class);
        if (!genusNames.isEmpty()) {
            for (ArachnidSpecies species : speciesQuery.forGenusNames(genusNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, sp) -> c.namedEntity(sp, "species"))).toList()) {
                ArachnidRankName root = rootOf.get(species.genusName());
                if (root != null) {
                    rootOf.putIfAbsent(species.name(), root);
                }
            }
        }

        // Every requested root is a key, empty when its subtree has no photos; one image fetch
        // across the whole forest, each photo routed to its root's bucket.
        Map<ArachnidRankName, Collection<OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>>> byRoot =
                new LinkedHashMap<>();
        for (ArachnidRankName root : rankNames) {
            byRoot.put(root, new ArrayList<>());
        }
        if (!rootOf.isEmpty()) {
            for (OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName> image
                    : repository().getByParentNames(new LinkedHashSet<>(rootOf.keySet()))) {
                ArachnidRankName root = rootOf.get(image.parentName());
                if (root != null) {
                    byRoot.get(root).add(image);
                }
            }
        }
        return ImageGallery.grouped(byRoot);
    }

    private static <T extends ArachnidRankName> Set<T> ofType(Set<ArachnidRankName> ranks, Class<T> type) {
        return ranks.stream()
                .filter(type::isInstance)
                .map(type::cast)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
