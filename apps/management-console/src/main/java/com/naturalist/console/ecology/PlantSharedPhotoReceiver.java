package com.naturalist.console.ecology;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
import com.naturalist.plants.PlantCommand;
import com.naturalist.plants.PlantFamilyName;
import com.naturalist.plants.PlantGenusName;
import com.naturalist.plants.PlantOrderName;
import com.naturalist.plants.PlantQuery;
import com.naturalist.plants.PlantRankName;
import com.naturalist.plants.PlantSpeciesName;
import com.naturalist.plants.PlantsDomain;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The plants domain's {@link SharedPhotoReceiver}: the bridge from an approved journal photo to
 * {@link PlantCommand.PhotoCommand#share}, so plants never reads ecology. It turns the share's {@link EntityRef} into the
 * {@link PlantRankName} it carries and refuses, counted, a reference from another domain or one naming no plants rank;
 * the command checks the rest and writes.
 */
@Component
class PlantSharedPhotoReceiver implements SharedPhotoReceiver {

    private static final Observer observer = Observer.forClass(PlantSharedPhotoReceiver.class);
    private static final PlantsDomain PLANTS = new PlantsDomain();

    private final PlantCommand plantCommand;
    private final PlantQuery plantQuery;

    PlantSharedPhotoReceiver(PlantCommand plantCommand, PlantQuery plantQuery) {
        this.plantCommand = plantCommand;
        this.plantQuery = plantQuery;
    }

    @Override
    public DomainId domain() {
        return PLANTS;
    }

    @Override
    public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        observer.arguments("share", i -> i
                .valueObject(subject, "subject")
                .isTrue(isPlants(subject), "plantDomain")
                .isTrue(namesPlantRank(subject), "plantRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        plantCommand.photos().share((PlantRankName) subject.name(), photo, naturalist, observedOn);
    }

    @Override
    public void withdraw(EntityRef subject, PhotoId photo, NaturalistName naturalist) {
        observer.arguments("withdraw", i -> i
                .valueObject(subject, "subject")
                .isTrue(isPlants(subject), "plantDomain")
                .isTrue(namesPlantRank(subject), "plantRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        plantCommand.photos().withdraw((PlantRankName) subject.name(), photo, naturalist);
    }

    /**
     * Reads at most one rank level at a time: the species asked about, then the genera of those and of the genera asked
     * about, then their families, then their orders; four reads at most, whatever the number of subjects.
     */
    @Override
    public Map<EntityRef, List<EntityRef>> ancestors(Set<EntityRef> subjects) {
        MethodObserver methodObserver = observer.forMethod("ancestors");
        methodObserver.arguments(i -> i
                .notNull(subjects, "subjects"))
                .throwWhenInvalid();
        // a subject that breaks its own rules is counted and left out, and the others still get their ancestors;
        // another domain's subjects are not this receiver's to answer; the caller groups by domain, so none is expected
        Set<EntityRef> ours = subjects.stream()
                .filter(methodObserver.validArguments(Level.WARN, (a, subject) -> a
                        .valueObject(subject, "subject")
                        .isTrue(isPlants(subject), "plantDomain")
                        .isTrue(namesPlantRank(subject), "plantRankName")))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<PlantGenusName> genusNames = namesOf(ours, PlantGenusName.class);
        Set<PlantFamilyName> familyNames = namesOf(ours, PlantFamilyName.class);
        Set<PlantOrderName> orderNames = new LinkedHashSet<>();
        Set<PlantSpeciesName> speciesNames = namesOf(ours, PlantSpeciesName.class);
        Map<EntityName, EntityName> parents = new LinkedHashMap<>();
        if (!speciesNames.isEmpty()) {
            plantQuery.species().findByNameSet(speciesNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "species")))
                    .forEach(species -> {
                        parents.put(species.name(), species.genusName());
                        genusNames.add(species.genusName());
                    });
        }
        Set<EntityName> catalogued = new HashSet<>();
        genusNames.remove(null);
        if (!genusNames.isEmpty()) {
            plantQuery.genera().findByNameSet(genusNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "genus")))
                    .forEach(genus -> {
                        catalogued.add(genus.name());
                        parents.put(genus.name(), genus.familyName());
                        familyNames.add(genus.familyName());
                    });
        }
        familyNames.remove(null);
        if (!familyNames.isEmpty()) {
            plantQuery.families().findByNameSet(familyNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "family")))
                    .forEach(family -> {
                        catalogued.add(family.name());
                        parents.put(family.name(), family.orderName());
                        orderNames.add(family.orderName());
                    });
        }
        orderNames.remove(null);
        if (!orderNames.isEmpty()) {
            plantQuery.orders().findByNameSet(orderNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "order")))
                    .forEach(order -> catalogued.add(order.name()));
        }
        ReceiverAncestors ladder = new ReceiverAncestors(catalogued);
        parents.forEach(ladder::parent);
        return ladder.of(PLANTS, ours);
    }

    /** The names of {@code subjects} of one rank. */
    private static <N extends EntityName> Set<N> namesOf(Set<EntityRef> subjects, Class<N> rank) {
        return subjects.stream()
                .map(EntityRef::name)
                .filter(rank::isInstance)
                .map(rank::cast)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Whether {@code subject} belongs to plants; a null subject or domain does not. */
    private static boolean isPlants(EntityRef subject) {
        return subject != null && subject.domain() != null && PLANTS.value().equals(subject.domain().value());
    }

    /** Whether {@code subject} names a plants rank; a null subject or name does not. */
    private static boolean namesPlantRank(EntityRef subject) {
        return subject != null && subject.name() instanceof PlantRankName;
    }
}
