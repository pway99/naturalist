package com.naturalist.authority.eol.traits;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Builds the {@link EolAttribution} of trait records in two selects whatever their number: their resources, then
 * their metadata. Shared by the page view and the trait query.
 */
@DomainService
class EolTraitAttributions {

    private static final Observer observer = Observer.forClass(EolTraitAttributions.class);

    private final EolTraitRepository.ResourceRepository resources;
    private final EolTraitRepository.MetadataRepository metadata;

    EolTraitAttributions(EolTraitRepository.ResourceRepository resources,
                         EolTraitRepository.MetadataRepository metadata) {
        Objects.requireNonNull(resources, "resources");
        Objects.requireNonNull(metadata, "metadata");
        this.resources = resources;
        this.metadata = metadata;
    }

    /**
     * The attribution of each record, by record name, in the records' order. A record whose resource is not stored
     * is our own data out of step (storage holds the foreign key): it is counted at WARN and has no attribution.
     */
    Map<EolTraitName, EolAttribution> of(Collection<EolTrait> traits) {
        MethodObserver methodObserver = observer.forMethod("of");
        methodObserver.arguments(i -> i
                .notNull(traits, "traits")
                .noNullElements(traits, "traits"))
                .throwWhenInvalid();
        List<EolTrait> valid = traits.stream()
                .filter(methodObserver.validArguments(Level.WARN, (i, trait) -> i.namedEntity(trait, "trait")))
                .toList();
        if (valid.isEmpty()) {
            return Map.of();
        }
        Set<EolResourceName> resourceNames = valid.stream().map(EolTrait::resource)
                .filter(Objects::nonNull).collect(Collectors.toSet());
        Map<EolResourceName, EolResource> resourcesByName = resources.getByEntityNameSet(resourceNames).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "resource")))
                .collect(Collectors.toMap(EolResource::name, Function.identity(), (first, second) -> first));
        Set<EolMetadataName> metadataNames = valid.stream().flatMap(trait -> trait.metadata().stream())
                .collect(Collectors.toSet());
        Map<EolMetadataName, EolTraitMetadata> metadataByName = metadataNames.isEmpty()
                ? Map.of()
                : metadata.getByEntityNameSet(metadataNames).stream()
                .filter(methodObserver.validState(Level.WARN, (i, found) -> i.namedEntity(found, "metadata")))
                .collect(Collectors.toMap(EolTraitMetadata::name, Function.identity(), (first, second) -> first));

        Map<EolTraitName, EolAttribution> attributions = new LinkedHashMap<>();
        for (EolTrait trait : valid) {
            EolResource resource = resourcesByName.get(trait.resource());
            if (methodObserver.state(i -> i.notNull(resource, "resourceFound"))
                    .observe(Level.WARN)
                    .isNotValid()) {
                continue;
            }
            EolAttribution attribution = EolAttribution.of(trait, resource, metadataByName);
            // handed on as built; its consumer decides
            methodObserver.state(i -> i.readModel(attribution, "attribution"))
                    .observe(Level.WARN);
            attributions.put(trait.name(), attribution);
        }
        return attributions;
    }
}
