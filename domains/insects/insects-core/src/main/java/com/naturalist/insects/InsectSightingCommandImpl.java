package com.naturalist.insects;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismObservation;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;

@DomainService
class InsectSightingCommandImpl implements InsectCommand.SightingCommand {

    private static final Observer observer = Observer.forClass(InsectSightingCommandImpl.class);
    private final InsectCommand.ObservationCommand observations;
    private final InsectQuery.ObservationQuery observationQuery;

    InsectSightingCommandImpl(InsectCommand.ObservationCommand observations,
                              InsectQuery.ObservationQuery observationQuery) {
        Objects.requireNonNull(observations, "observations");
        Objects.requireNonNull(observationQuery, "observationQuery");
        this.observations = observations;
        this.observationQuery = observationQuery;
    }

    @Override
    public void updateNotes(InsectObservationId observationId, NaturalistName viewer, @Nullable String notes) {
        MethodObserver methodObserver = observer.forMethod("updateNotes");
        methodObserver.arguments(i -> i
                .entityId(observationId, "observationId")
                .entityName(viewer, "viewer")
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .throwWhenInvalid();
        // A missing observation, or one the viewer did not record, is refused with one answer (insects CLAUDE.md):
        // each case is counted under its own name at ERROR, and NotesNotSavedException says neither.
        Optional<OrganismObservation<InsectObservationId, InsectRankName>> found =
                observationQuery.getByName(observationId);
        methodObserver
                .state(s -> s.isPresent(found, "observationFound"))
                .throwWhenInvalid(NotesNotSavedException::new);
        OrganismObservation<InsectObservationId, InsectRankName> observation = found.get();
        methodObserver.state(s -> s.namedEntity(observation, "observation")).observe(Level.WARN);
        methodObserver
                .state(s -> s.isTrue(viewer.equals(observation.observedBy()), "observedByViewer"))
                .throwWhenInvalid(NotesNotSavedException::new);
        OrganismObservation<InsectObservationId, InsectRankName> updated = observation.withNotes(blankToNull(notes));
        methodObserver.state(s -> s.namedEntity(updated, "updated")).throwWhenInvalid();
        observations.update(updated);
    }

    private static @Nullable String blankToNull(@Nullable String s) {
        return StringUtils.defaultIfBlank(s, null);
    }
}
