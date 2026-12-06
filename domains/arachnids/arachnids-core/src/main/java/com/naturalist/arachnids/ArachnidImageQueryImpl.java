package com.naturalist.arachnids;

import com.naturalist.arachnids.ArachnidEntityCollections.ImageCollection;
import com.naturalist.data.AbstractEntityQuery;
import com.naturalist.infrastructure.DomainService;
import com.naturalist.observation.OrganismImage;

import java.util.Set;

@DomainService
class ArachnidImageQueryImpl
        extends AbstractEntityQuery<
        ArachnidImageId,
        OrganismImage<ArachnidImageId, ArachnidObservationId, ArachnidRankName>,
        ImageCollection,
        ArachnidRepository.ImageRepository>
        implements ArachnidQuery.ImageQuery {

    ArachnidImageQueryImpl(ArachnidRepository.ImageRepository repository) {
        super(repository);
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
}
