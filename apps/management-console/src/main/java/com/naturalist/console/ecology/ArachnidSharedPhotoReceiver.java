package com.naturalist.console.ecology;

import com.naturalist.arachnids.ArachnidCommand;
import com.naturalist.arachnids.ArachnidFamilyName;
import com.naturalist.arachnids.ArachnidGenusName;
import com.naturalist.arachnids.ArachnidOrderName;
import com.naturalist.arachnids.ArachnidQuery;
import com.naturalist.arachnids.ArachnidRankName;
import com.naturalist.arachnids.ArachnidSpeciesName;
import com.naturalist.arachnids.ArachnidsDomain;
import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.photos.PhotoId;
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
 * The arachnids domain's {@link SharedPhotoReceiver}: the bridge from an approved journal photo to
 * {@link ArachnidCommand.PhotoCommand#share}, so arachnids never reads ecology. It turns the share's {@link EntityRef} into the
 * {@link ArachnidRankName} it carries and refuses, counted, a reference from another domain or one naming no arachnids rank;
 * the command checks the rest and writes.
 */
@Component
class ArachnidSharedPhotoReceiver implements SharedPhotoReceiver {

    private static final Observer observer = Observer.forClass(ArachnidSharedPhotoReceiver.class);
    private static final ArachnidsDomain ARACHNIDS = new ArachnidsDomain();

    private final ArachnidCommand arachnidCommand;
    private final ArachnidQuery arachnidQuery;

    ArachnidSharedPhotoReceiver(ArachnidCommand arachnidCommand, ArachnidQuery arachnidQuery) {
        this.arachnidCommand = arachnidCommand;
        this.arachnidQuery = arachnidQuery;
    }

    @Override
    public DomainId domain() {
        return ARACHNIDS;
    }

    @Override
    public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        observer.arguments("share", i -> i
                .valueObject(subject, "subject")
                .isTrue(isArachnids(subject), "arachnidDomain")
                .isTrue(namesArachnidRank(subject), "arachnidRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        arachnidCommand.photos().share((ArachnidRankName) subject.name(), photo, naturalist, observedOn);
    }

    @Override
    public void withdraw(EntityRef subject, PhotoId photo, NaturalistName naturalist) {
        observer.arguments("withdraw", i -> i
                .valueObject(subject, "subject")
                .isTrue(isArachnids(subject), "arachnidDomain")
                .isTrue(namesArachnidRank(subject), "arachnidRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        arachnidCommand.photos().withdraw((ArachnidRankName) subject.name(), photo, naturalist);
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
                        .isTrue(isArachnids(subject), "arachnidDomain")
                        .isTrue(namesArachnidRank(subject), "arachnidRankName")))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<ArachnidGenusName> genusNames = namesOf(ours, ArachnidGenusName.class);
        Set<ArachnidFamilyName> familyNames = namesOf(ours, ArachnidFamilyName.class);
        Set<ArachnidOrderName> orderNames = new LinkedHashSet<>();
        Set<ArachnidSpeciesName> speciesNames = namesOf(ours, ArachnidSpeciesName.class);
        Map<EntityName, EntityName> parents = new LinkedHashMap<>();
        if (!speciesNames.isEmpty()) {
            arachnidQuery.species().findByNameSet(speciesNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "species")))
                    .forEach(species -> {
                        parents.put(species.name(), species.genusName());
                        genusNames.add(species.genusName());
                    });
        }
        Set<EntityName> catalogued = new HashSet<>();
        genusNames.remove(null);
        if (!genusNames.isEmpty()) {
            arachnidQuery.genera().findByNameSet(genusNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "genus")))
                    .forEach(genus -> {
                        catalogued.add(genus.name());
                        parents.put(genus.name(), genus.familyName());
                        familyNames.add(genus.familyName());
                    });
        }
        familyNames.remove(null);
        if (!familyNames.isEmpty()) {
            arachnidQuery.families().findByNameSet(familyNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "family")))
                    .forEach(family -> {
                        catalogued.add(family.name());
                        parents.put(family.name(), family.orderName());
                        orderNames.add(family.orderName());
                    });
        }
        orderNames.remove(null);
        if (!orderNames.isEmpty()) {
            arachnidQuery.orders().findByNameSet(orderNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "order")))
                    .forEach(order -> catalogued.add(order.name()));
        }
        ReceiverAncestors ladder = new ReceiverAncestors(catalogued);
        parents.forEach(ladder::parent);
        return ladder.of(ARACHNIDS, ours);
    }

    /** The names of {@code subjects} of one rank. */
    private static <N extends EntityName> Set<N> namesOf(Set<EntityRef> subjects, Class<N> rank) {
        return subjects.stream()
                .map(EntityRef::name)
                .filter(rank::isInstance)
                .map(rank::cast)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Whether {@code subject} belongs to arachnids; a null subject or domain does not. */
    private static boolean isArachnids(EntityRef subject) {
        return subject != null && subject.domain() != null && ARACHNIDS.value().equals(subject.domain().value());
    }

    /** Whether {@code subject} names an arachnids rank; a null subject or name does not. */
    private static boolean namesArachnidRank(EntityRef subject) {
        return subject != null && subject.name() instanceof ArachnidRankName;
    }
}
