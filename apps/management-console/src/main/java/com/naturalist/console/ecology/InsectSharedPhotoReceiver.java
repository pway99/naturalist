package com.naturalist.console.ecology;

import com.naturalist.catalog.DomainId;
import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.EntityName;
import com.naturalist.ecology.journal.SharedPhotoReceiver;
import com.naturalist.insects.InsectCommand;
import com.naturalist.insects.InsectFamilyName;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectQuery;
import com.naturalist.insects.InsectRankName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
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
 * The insects domain's {@link SharedPhotoReceiver}: the bridge from an approved journal photo to
 * {@link InsectCommand.PhotoCommand#share}, so insects never reads ecology. It turns the share's {@link EntityRef} into the
 * {@link InsectRankName} it carries and refuses, counted, a reference from another domain or one naming no insects rank;
 * the command checks the rest and writes.
 */
@Component
class InsectSharedPhotoReceiver implements SharedPhotoReceiver {

    private static final Observer observer = Observer.forClass(InsectSharedPhotoReceiver.class);
    private static final InsectsDomain INSECTS = new InsectsDomain();

    private final InsectCommand insectCommand;
    private final InsectQuery insectQuery;

    InsectSharedPhotoReceiver(InsectCommand insectCommand, InsectQuery insectQuery) {
        this.insectCommand = insectCommand;
        this.insectQuery = insectQuery;
    }

    @Override
    public DomainId domain() {
        return INSECTS;
    }

    @Override
    public void share(EntityRef subject, PhotoId photo, NaturalistName naturalist, Instant observedOn) {
        observer.arguments("share", i -> i
                .valueObject(subject, "subject")
                .isTrue(isInsects(subject), "insectDomain")
                .isTrue(namesInsectRank(subject), "insectRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist")
                .notNull(observedOn, "observedOn"))
                .throwWhenInvalid();
        insectCommand.photos().share((InsectRankName) subject.name(), photo, naturalist, observedOn);
    }

    @Override
    public void withdraw(EntityRef subject, PhotoId photo, NaturalistName naturalist) {
        observer.arguments("withdraw", i -> i
                .valueObject(subject, "subject")
                .isTrue(isInsects(subject), "insectDomain")
                .isTrue(namesInsectRank(subject), "insectRankName")
                .entityId(photo, "photo")
                .entityName(naturalist, "naturalist"))
                .throwWhenInvalid();
        insectCommand.photos().withdraw((InsectRankName) subject.name(), photo, naturalist);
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
                        .isTrue(isInsects(subject), "insectDomain")
                        .isTrue(namesInsectRank(subject), "insectRankName")))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<InsectGenusName> genusNames = namesOf(ours, InsectGenusName.class);
        Set<InsectFamilyName> familyNames = namesOf(ours, InsectFamilyName.class);
        Set<InsectOrderName> orderNames = new LinkedHashSet<>();
        Set<InsectSpeciesName> speciesNames = namesOf(ours, InsectSpeciesName.class);
        Map<EntityName, EntityName> parents = new LinkedHashMap<>();
        if (!speciesNames.isEmpty()) {
            insectQuery.species().findByNameSet(speciesNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "species")))
                    .forEach(species -> {
                        parents.put(species.name(), species.genusName());
                        genusNames.add(species.genusName());
                    });
        }
        Set<EntityName> catalogued = new HashSet<>();
        genusNames.remove(null);
        if (!genusNames.isEmpty()) {
            insectQuery.genera().findByNameSet(genusNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "genus")))
                    .forEach(genus -> {
                        catalogued.add(genus.name());
                        parents.put(genus.name(), genus.familyName());
                        familyNames.add(genus.familyName());
                    });
        }
        familyNames.remove(null);
        if (!familyNames.isEmpty()) {
            insectQuery.families().findByNameSet(familyNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "family")))
                    .forEach(family -> {
                        catalogued.add(family.name());
                        parents.put(family.name(), family.orderName());
                        orderNames.add(family.orderName());
                    });
        }
        orderNames.remove(null);
        if (!orderNames.isEmpty()) {
            insectQuery.orders().findByNameSet(orderNames).stream()
                    .filter(methodObserver.validState(Level.WARN, (s, x) -> s.namedEntity(x, "order")))
                    .forEach(order -> catalogued.add(order.name()));
        }
        ReceiverAncestors ladder = new ReceiverAncestors(catalogued);
        parents.forEach(ladder::parent);
        return ladder.of(INSECTS, ours);
    }

    /** The names of {@code subjects} of one rank. */
    private static <N extends EntityName> Set<N> namesOf(Set<EntityRef> subjects, Class<N> rank) {
        return subjects.stream()
                .map(EntityRef::name)
                .filter(rank::isInstance)
                .map(rank::cast)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    /** Whether {@code subject} belongs to insects; a null subject or domain does not. */
    private static boolean isInsects(EntityRef subject) {
        return subject != null && subject.domain() != null && INSECTS.value().equals(subject.domain().value());
    }

    /** Whether {@code subject} names an insects rank; a null subject or name does not. */
    private static boolean namesInsectRank(EntityRef subject) {
        return subject != null && subject.name() instanceof InsectRankName;
    }
}
