package com.naturalist.console;

import com.naturalist.data.PageRequest;
import com.naturalist.ecology.SightingId;
import com.naturalist.ecology.journal.JournalQuery;
import com.naturalist.ecology.journal.PendingIdentification;
import com.naturalist.ecology.journal.Sighting;
import com.naturalist.naturalist.NaturalistName;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.fail;

/**
 * Waits for the sighting an identification submitted through the app records: the model is asked off the request, by
 * the background worker, so a test reads the journal until the new sighting is there.
 */
final class IdentifiedSightings {

    private static final Duration PATIENCE = Duration.ofSeconds(30);

    private IdentifiedSightings() {
    }

    /** The naturalist's sightings now, to tell the one an identification records from those already there. */
    static Set<SightingId> of(JournalQuery journal, NaturalistName naturalist) {
        return journal.sightings().forNaturalist(naturalist, PageRequest.first(PageRequest.MAX_PAGE_SIZE)).content()
                .stream()
                .map(Sighting::id)
                .collect(Collectors.toSet());
    }

    /**
     * The one sighting the worker recorded since {@code before} was read; fails, naming the naturalist's requests, when
     * none is recorded in time.
     */
    static SightingId recordedSince(JournalQuery journal, NaturalistName naturalist, Set<SightingId> before)
            throws InterruptedException {
        Instant deadline = Instant.now().plus(PATIENCE);
        while (Instant.now().isBefore(deadline)) {
            List<SightingId> recorded = of(journal, naturalist).stream()
                    .filter(id -> !before.contains(id))
                    .toList();
            if (recorded.size() == 1) {
                return recorded.getFirst();
            }
            if (recorded.size() > 1) {
                fail("more than one sighting was recorded: " + recorded);
            }
            Thread.sleep(50);
        }
        List<PendingIdentification> requests = journal.identifications()
                .forNaturalist(naturalist, PageRequest.first(PageRequest.MAX_PAGE_SIZE)).stream().toList();
        return fail("no sighting was recorded in " + PATIENCE + "; the naturalist's requests: " + requests);
    }
}
