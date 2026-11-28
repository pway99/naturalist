package com.naturalist.insects;

import com.naturalist.ddd.NamedEntity;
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
import java.util.Objects;
import java.util.Optional;

@DomainService
class InsectSightingCommandImpl implements InsectCommand.SightingCommand {

    private static final Observer observer = Observer.forClass(InsectSightingCommandImpl.class);
    private final InsectCommand.ObservationCommand observations;
    private final InsectQuery.ObservationQuery observationQuery;
    private final InsectSubjects subjects;

    InsectSightingCommandImpl(InsectCommand.ObservationCommand observations,
                              InsectQuery.ObservationQuery observationQuery,
                              InsectSubjects subjects) {
        Objects.requireNonNull(observations, "observations");
        Objects.requireNonNull(observationQuery, "observationQuery");
        Objects.requireNonNull(subjects, "subjects");
        this.observations = observations;
        this.observationQuery = observationQuery;
        this.subjects = subjects;
    }

    @Override
    public InsectObservationId record(InsectRankName subject, NaturalistName naturalist, @Nullable String notes) {
        MethodObserver methodObserver = observer.forMethod("record");
        methodObserver.arguments(i -> i
                .identifier(subject, "subject")
                .entityName(naturalist, "naturalist")
                .maxLength(notes, OrganismObservation.MAX_NOTES_LENGTH, "notes"))
                .throwWhenInvalid();
        Optional<? extends NamedEntity<?>> found = subjects.find(subject);
        // an uncatalogued subject is refused, counted, before anything is written: the caller answers "no such insect"
        InvariantObservation subjectCheck = methodObserver.state(s -> s
                .isPresent(found, "subjectExists"))
                .observe(Level.WARN);
        if (subjectCheck.isNotValid()) {
            throw new UnknownSubjectException(subjectCheck.scope(), subjectCheck.violations());
        }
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
        // A missing observation, or one the viewer did not record, is refused with one answer (insects CLAUDE.md):
        // each case is counted under its own name at WARN, and NotesNotSavedException says neither.
        Optional<OrganismObservation<InsectObservationId, InsectRankName>> found =
                observationQuery.getByName(observationId);
        InvariantObservation presence = methodObserver
                .state(s -> s.isPresent(found, "observationFound"))
                .observe(Level.WARN);
        if (presence.isNotValid()) {
            throw new NotesNotSavedException(presence.scope(), presence.violations());
        }
        OrganismObservation<InsectObservationId, InsectRankName> observation = found.get();
        methodObserver.state(s -> s.namedEntity(observation, "observation")).observe(Level.WARN);
        InvariantObservation ownership = methodObserver
                .state(s -> s.isTrue(viewer.equals(observation.observedBy()), "observedByViewer"))
                .observe(Level.WARN);
        if (ownership.isNotValid()) {
            throw new NotesNotSavedException(ownership.scope(), ownership.violations());
        }
        OrganismObservation<InsectObservationId, InsectRankName> updated = observation.withNotes(blankToNull(notes));
        methodObserver.state(s -> s.namedEntity(updated, "updated")).throwWhenInvalid();
        observations.update(updated);
    }

    private static @Nullable String blankToNull(@Nullable String s) {
        return StringUtils.defaultIfBlank(s, null);
    }
}
