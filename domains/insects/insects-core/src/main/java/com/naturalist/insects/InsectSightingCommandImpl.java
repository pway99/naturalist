package com.naturalist.insects;

import com.naturalist.infrastructure.DomainService;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.InvariantObservation;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.OrganismObservation;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Optional;

@DomainService
class InsectSightingCommandImpl implements InsectCommand.SightingCommand {

    private static final Observer observer = Observer.forClass(InsectSightingCommandImpl.class);
    private final InsectCommand.ObservationCommand observations;
    private final InsectQuery.ObservationQuery observationQuery;

    InsectSightingCommandImpl(InsectCommand.ObservationCommand observations,
                              InsectQuery.ObservationQuery observationQuery) {
        observer.arguments("constructor", i -> i
                .notNull(observations, "observations")
                .notNull(observationQuery, "observationQuery"))
                .throwWhenInvalid();
        this.observations = observations;
        this.observationQuery = observationQuery;
    }

    @Override
    public InsectObservationId record(InsectRankName subject, NaturalistName naturalist, @Nullable String notes) {
        MethodObserver methodObserver = observer.forMethod("record");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .entityName(naturalist, "naturalist")
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .throwWhenInvalid();
        InsectObservationId id = InsectObservationId.create();
        OrganismObservation<InsectObservationId, InsectRankName> observation = new OrganismObservation<>(
                id, naturalist, subject, Instant.now(), blankToNull(notes), null, null, null);
        methodObserver.state(s -> s.namedEntity(observation, "observation")).throwWhenInvalid();
        observations.insert(observation);
        return id;
    }

    @Override
    public void updateNotes(InsectObservationId observationId, NaturalistName viewer, @Nullable String notes) {
        MethodObserver methodObserver = observer.forMethod("updateNotes");
        methodObserver.arguments(i -> i
                .entityId(observationId, "observationId")
                .entityName(viewer, "viewer")
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .throwWhenInvalid();
        // A missing observation, or one the viewer did not record, is a silent no-op (insects CLAUDE.md):
        // both are counted at WARN and skipped.
        Optional<OrganismObservation<InsectObservationId, InsectRankName>> found =
                observationQuery.getByName(observationId);
        if (methodObserver.state(s -> s.isPresent(found, "observationFound"))
                .observe(Level.WARN)
                .isNotValid()) {
            return;
        }
        OrganismObservation<InsectObservationId, InsectRankName> observation = found.get();
        methodObserver.state(s -> s.namedEntity(observation, "observation")).throwWhenInvalid();
        InvariantObservation ownership = methodObserver
                .state(s -> s.isTrue(observation.observedBy().equals(viewer), "observedByViewer"))
                .observe(Level.WARN);
        if (ownership.isNotValid()) {
            return;
        }
        OrganismObservation<InsectObservationId, InsectRankName> updated = observation.withNotes(blankToNull(notes));
        methodObserver.state(s -> s.namedEntity(updated, "updated")).throwWhenInvalid();
        observations.update(updated);
    }

    private static @Nullable String blankToNull(@Nullable String s) {
        return StringUtils.defaultIfBlank(s, null);
    }
}
