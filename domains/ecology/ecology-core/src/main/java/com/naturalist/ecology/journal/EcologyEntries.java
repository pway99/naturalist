package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.observability.Observer;

import java.util.LinkedHashSet;
import java.util.Set;

import static com.naturalist.observability.Rules.only;

/** What several journal commands read off an entry. */
final class EcologyEntries {

    private static final Observer observer = Observer.forClass(EcologyEntries.class);

    private EcologyEntries() {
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
