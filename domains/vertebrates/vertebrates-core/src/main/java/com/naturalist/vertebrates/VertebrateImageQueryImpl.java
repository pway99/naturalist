package com.naturalist.vertebrates;

import com.naturalist.vertebrates.VertebrateEntityCollections.ImageCollection;
import com.naturalist.vertebrates.VertebrateEntityCollections.ImageGallery;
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
class VertebrateImageQueryImpl
        extends AbstractEntityQuery<
        VertebrateImageId,
        OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>,
        ImageCollection,
        VertebrateRepository.ImageRepository>
        implements VertebrateQuery.ImageQuery {

    private final VertebrateQuery.FamilyQuery familyQuery;
    private final VertebrateQuery.GenusQuery genusQuery;
    private final VertebrateQuery.SpeciesQuery speciesQuery;

    VertebrateImageQueryImpl(VertebrateRepository.ImageRepository repository,
                             VertebrateQuery.FamilyQuery familyQuery,
                             VertebrateQuery.GenusQuery genusQuery,
                             VertebrateQuery.SpeciesQuery speciesQuery) {
        super(repository);
        this.familyQuery = familyQuery;
        this.genusQuery = genusQuery;
        this.speciesQuery = speciesQuery;
    }

    @Override
    public ImageCollection findByNameSet(Set<VertebrateImageId> names) {
        observer().arguments("findByNameSet", i -> i.identifierSet(names, "names"))
                .throwWhenInvalid();
        return ImageCollection.of(repository().getByEntityNameSet(names));
    }

    @Override
    public ImageCollection forParentName(VertebrateRankName parentName) {
        observer().arguments("forParentName", i -> i.identifier(parentName, "parentName"))
                .throwWhenInvalid();
        return ImageCollection.of(repository().getByParentName(parentName));
    }

    @Override
    public ImageCollection forParentNames(Set<VertebrateRankName> parentNames) {
        observer().arguments("forParentNames", i -> i.observableCollection(parentNames, "parentNames"))
                .throwWhenInvalid();
        return ImageCollection.of(repository().getByParentNames(parentNames));
    }

    @Override
    public ImageGallery forRankHierarchies(Set<VertebrateRankName> rankNames) {
        MethodObserver methodObserver = observer().forMethod("forRankHierarchies");
        methodObserver.arguments(i -> i.observableCollection(rankNames, "rankNames")).throwWhenInvalid();

        // Attribute every rank in a root's subtree to that root, one batched taxonomy query per
        // level across the whole forest, never one subtree walk per root.
        Map<VertebrateRankName, VertebrateRankName> rootOf = new LinkedHashMap<>();
        for (VertebrateRankName root : rankNames) {
            rootOf.put(root, root);
        }

        Set<VertebrateOrderName> orderRoots = ofType(rankNames, VertebrateOrderName.class);
        if (!orderRoots.isEmpty()) {
            for (VertebrateFamily family : familyQuery.forOrderNames(orderRoots).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, f) -> c.namedEntity(f, "family"))).toList()) {
                rootOf.putIfAbsent(family.name(), rootOf.get(family.orderName()));
            }
        }

        Set<VertebrateFamilyName> familyNames = ofType(rootOf.keySet(), VertebrateFamilyName.class);
        if (!familyNames.isEmpty()) {
            for (VertebrateGenus genus : genusQuery.forFamilyNames(familyNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, g) -> c.namedEntity(g, "genus"))).toList()) {
                VertebrateRankName root = rootOf.get(genus.familyName());
                if (root != null) {
                    rootOf.putIfAbsent(genus.name(), root);
                }
            }
        }

        Set<VertebrateGenusName> genusNames = ofType(rootOf.keySet(), VertebrateGenusName.class);
        if (!genusNames.isEmpty()) {
            for (VertebrateSpecies species : speciesQuery.forGenusNames(genusNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (c, sp) -> c.namedEntity(sp, "species"))).toList()) {
                VertebrateRankName root = rootOf.get(species.genusName());
                if (root != null) {
                    rootOf.putIfAbsent(species.name(), root);
                }
            }
        }

        // Every requested root is a key, empty when its subtree has no photos; one image fetch
        // across the whole forest, each photo routed to its root's bucket.
        Map<VertebrateRankName, Collection<OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName>>> byRoot =
                new LinkedHashMap<>();
        for (VertebrateRankName root : rankNames) {
            byRoot.put(root, new ArrayList<>());
        }
        if (!rootOf.isEmpty()) {
            for (OrganismImage<VertebrateImageId, VertebrateObservationId, VertebrateRankName> image
                    : repository().getByParentNames(new LinkedHashSet<>(rootOf.keySet()))) {
                VertebrateRankName root = rootOf.get(image.parentName());
                if (root != null) {
                    byRoot.get(root).add(image);
                }
            }
        }
        return ImageGallery.grouped(byRoot);
    }

    private static <T extends VertebrateRankName> Set<T> ofType(Set<VertebrateRankName> ranks, Class<T> type) {
        return ranks.stream()
                .filter(type::isInstance)
                .map(type::cast)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
