package com.naturalist.console.ecology;

import com.naturalist.vertebrates.VertebrateCommand;
import com.naturalist.vertebrates.VertebrateFamilyName;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateOrderName;
import com.naturalist.vertebrates.VertebrateQuery;
import com.naturalist.vertebrates.VertebrateRankName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import com.naturalist.vertebrates.VertebratesDomain;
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
 * The vertebrates domain's {@link SharedPhotoReceiver}: the bridge from an approved journal photo to
 * {@link VertebrateCommand.PhotoCommand#share}, so vertebrates never reads ecology. It turns the share's {@link EntityRef} into the
 * {@link VertebrateRankName} it carries and refuses, counted, a reference from another domain or one naming no vertebrate rank;
 * the command checks the rest and writes.
 */
@Component
class VertebrateSharedPhotoReceiver implements SharedPhotoReceiver {

    private static final Observer observer = Observer.forClass(VertebrateSharedPhotoReceiver.class);
    private static final VertebratesDomain VERTEBRATES = new VertebratesDomain();

    private final VertebrateCommand vertebrateCommand;
    private final VertebrateQuery vertebrateQuery;

    VertebrateSharedPhotoReceiver(VertebrateCommand vertebrateCommand, VertebrateQuery vertebrateQuery) {
        this.vertebrateCommand = vertebrateCommand;
        this.vertebrateQuery = vertebrateQuery;
    }

    @Override
    public DomainId domain() {
        return VERTEBRATES;
    }

    @Override
    public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        observer.arguments("share", i -> i
                .valueObject(subject, "subject")
                .isTrue(isVertebrates(subject), "vertebrateDomain")
                .isTrue(namesVertebrateRank(subject), "vertebrateRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        vertebrateCommand.photos().share((VertebrateRankName) subject.name(), photo, naturalist, observedOn);
    }

    @Override
    public void withdraw(EntityRef subject, PhotoId photo, NaturalistName naturalist) {
        observer.arguments("withdraw", i -> i
                .valueObject(subject, "subject")
                .isTrue(isVertebrates(subject), "vertebrateDomain")
                .isTrue(namesVertebrateRank(subject), "vertebrateRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        vertebrateCommand.photos().withdraw((VertebrateRankName) subject.name(), photo, naturalist);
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
                        .isTrue(isVertebrates(subject), "vertebrateDomain")
                        .isTrue(namesVertebrateRank(subject), "vertebrateRankName")))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<VertebrateGenusName> genusNames = namesOf(ours, VertebrateGenusName.class);
        Set<VertebrateFamilyName> familyNames = namesOf(ours, VertebrateFamilyName.class);
        Set<VertebrateOrderName> orderNames = new LinkedHashSet<>();
        Set<VertebrateSpeciesName> speciesNames = namesOf(ours, VertebrateSpeciesName.class);
        Map<EntityName, EntityName> parents = new LinkedHashMap<>();
        if (!speciesNames.isEmpty()) {
            vertebrateQuery.species().findByNameSet(speciesNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "species")))
                    .forEach(species -> {
                        parents.put(species.name(), species.genusName());
                        genusNames.add(species.genusName());
                    });
        }
        Set<EntityName> catalogued = new HashSet<>();
        genusNames.remove(null);
        if (!genusNames.isEmpty()) {
            vertebrateQuery.genera().findByNameSet(genusNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "genus")))
                    .forEach(genus -> {
                        catalogued.add(genus.name());
                        parents.put(genus.name(), genus.familyName());
                        familyNames.add(genus.familyName());
                    });
        }
        familyNames.remove(null);
        if (!familyNames.isEmpty()) {
            vertebrateQuery.families().findByNameSet(familyNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "family")))
                    .forEach(family -> {
                        catalogued.add(family.name());
                        parents.put(family.name(), family.orderName());
                        orderNames.add(family.orderName());
                    });
        }
        orderNames.remove(null);
        if (!orderNames.isEmpty()) {
            vertebrateQuery.orders().findByNameSet(orderNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "order")))
                    .forEach(order -> catalogued.add(order.name()));
        }
        ReceiverAncestors ladder = new ReceiverAncestors(catalogued);
        parents.forEach(ladder::parent);
        return ladder.of(VERTEBRATES, ours);
    }

    /** The names of {@code subjects} of one rank. */
    private static <N extends EntityName> Set<N> namesOf(Set<EntityRef> subjects, Class<N> rank) {
        return subjects.stream()
                .map(EntityRef::name)
                .filter(rank::isInstance)
                .map(rank::cast)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Whether {@code subject} belongs to vertebrates; a null subject or domain does not. */
    private static boolean isVertebrates(EntityRef subject) {
        return subject != null && subject.domain() != null && VERTEBRATES.value().equals(subject.domain().value());
    }

    /** Whether {@code subject} names a vertebrates rank; a null subject or name does not. */
    private static boolean namesVertebrateRank(EntityRef subject) {
        return subject != null && subject.name() instanceof VertebrateRankName;
    }
}
