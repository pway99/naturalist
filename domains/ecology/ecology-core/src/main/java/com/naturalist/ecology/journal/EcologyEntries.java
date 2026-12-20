package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

import static com.naturalist.observability.Rules.only;

/**
 * The owner check every journal command makes before it acts on an entry. A missing entry and another naturalist's
 * entry are refused with one {@link EntryNotFoundException}, each counted under its own name in the calling
 * command's scope ({@code entryFound}, {@code ownedByViewer}).
 */
final class EcologyEntries {

    private static final Observer observer = Observer.forClass(EcologyEntries.class);

    private EcologyEntries() {
    }

    /** The entry, once it is known to exist. */
    static <E> E found(MethodObserver methodObserver, Optional<E> found) {
        methodObserver.arguments(i -> i.notNull(found, "found")).throwWhenInvalid();
        methodObserver
                .state(s -> s.isPresent(found, "entryFound"))
                .throwWhenInvalid(EntryNotFoundException::new);
        return found.get();
    }

    /**
     * The entry when it exists and is the viewer's, else empty: a read's answer, one for both refusals, each
     * observed under its own name ({@code entryFound}, {@code ownedByViewer}) and neither thrown.
     */
    static <E> Optional<E> visibleTo(MethodObserver methodObserver, Optional<E> found,
                                     Function<E, NaturalistName> owner, NaturalistName viewer) {
        methodObserver.arguments(i -> i
                .notNull(found, "found")
                .notNull(owner, "owner")
                .identifier(viewer, "viewer"))
                .throwWhenInvalid();
        if (methodObserver.state(s -> s.isPresent(found, "entryFound")).observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        E entry = found.get();
        if (methodObserver.state(s -> s.isTrue(viewer.equals(owner.apply(entry)), "ownedByViewer"))
                .observe(Level.INFO).isNotValid()) {
            return Optional.empty();
        }
        return Optional.of(entry);
    }

    /** The entry, once it is known to exist and to belong to the viewer. */
    static <E> E ownedBy(MethodObserver methodObserver, Optional<E> found, Function<E, NaturalistName> owner,
                         NaturalistName viewer) {
        methodObserver.arguments(i -> i
                .notNull(found, "found")
                .notNull(owner, "owner")
                .identifier(viewer, "viewer"))
                .throwWhenInvalid();
        E entry = found(methodObserver, found);
        methodObserver
                .state(s -> s.isTrue(viewer.equals(owner.apply(entry)), "ownedByViewer"))
                .throwWhenInvalid(EntryNotFoundException::new);
        return entry;
    }

    /** The subjects of the sighting's participants: what a photo of it may show. */
    static Set<EntityRef> participantSubjects(Sighting sighting) {
        observer.arguments("participantSubjects", i -> i
                .namedEntity(sighting, "sighting", only(Sighting::participants)))
                .throwWhenInvalid();
        Set<EntityRef> subjects = new LinkedHashSet<>();
        sighting.participants().forEach(participant -> subjects.add(participant.subject()));
        return subjects;
    }
}
