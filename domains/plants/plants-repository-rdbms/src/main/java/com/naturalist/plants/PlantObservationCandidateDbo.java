package com.naturalist.plants;

import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one runner-up {@link Identification.Candidate} of a plant observation's vision
 * identification. Ordered within its parent by {@code ordinal} so the reconstructed
 * {@code List<Candidate>} preserves the model's ranking. The parent is a surrogate-UUID entity, so the
 * row carries the observation's UUID directly (FK-enforced) — no name indirection.
 */
@DboSchema(table = "plant_observation_candidate", primaryKey = "observation_id,ordinal",
        foreignKeys = @Fk(columns = "observation_id", references = "plant_observation(id)"),
        entity = OrganismObservation.class)
final class PlantObservationCandidateDbo implements Dbo {
    String observationId;  // parent UUID as text; mapper casts it (::uuid)
    Integer ordinal;
    String scientificName;
    String commonName;     // nullable
    Double confidence;

    private static final Observer observer = Observer.forClass(PlantObservationCandidateDbo.class);

    static PlantObservationCandidateDbo from(String observationId, Integer ordinal, Identification.Candidate c) {
        observer.arguments("from", i -> i
                .notBlank(observationId, "observationId")
                .notNull(ordinal, "ordinal")
                .valueObject(c, "c"))
                .throwWhenInvalid();
        PlantObservationCandidateDbo d = new PlantObservationCandidateDbo();
        d.observationId = observationId;
        d.ordinal = ordinal;
        d.scientificName = c.scientificName();
        d.commonName = c.commonName();
        d.confidence = c.confidence();
        return d;
    }

    Identification.Candidate toCandidate() {
        MethodObserver methodObserver = observer.forMethod("toCandidate");
        methodObserver.state(s -> s
                .notNull(confidence, "confidence"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new Identification.Candidate(scientificName, commonName, confidence);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(observationId, "observationId")
                .notNull(ordinal, "ordinal")
                .notBlank(scientificName, "scientificName")
                .notNull(confidence, "confidence");
    }
}
