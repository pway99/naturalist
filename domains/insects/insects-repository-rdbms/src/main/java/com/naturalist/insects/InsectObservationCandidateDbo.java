package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import com.naturalist.taxonomy.ScientificName;
import java.util.function.Consumer;

/**
 * Child row for one runner-up {@link Identification.Candidate} of an insect observation's vision
 * identification, ordered within its parent by {@code ordinal}. The parent is a surrogate-UUID entity, so
 * the row carries the observation's UUID directly (FK-enforced).
 */
@DboSchema(table = "insect_observation_candidate", primaryKey = "observation_id,ordinal",
        foreignKeys = @Fk(columns = "observation_id", references = "insect_observation(id)"),
        entity = OrganismObservation.class)
final class InsectObservationCandidateDbo implements Dbo {
    String observationId;
    Integer ordinal;
    String scientificName;
    String commonName;
    Double confidence;

    private static final Observer observer = Observer.forClass(InsectObservationCandidateDbo.class);

    static InsectObservationCandidateDbo from(String observationId, Integer ordinal, Identification.Candidate candidate) {
        observer.arguments("from", i -> i
                .notBlank(observationId, "observationId")
                .atLeast(ordinal, 0, "ordinal")
                .valueObject(candidate, "candidate"))
                .throwWhenInvalid();
        InsectObservationCandidateDbo d = new InsectObservationCandidateDbo();
        d.observationId = observationId;
        d.ordinal = ordinal;
        d.scientificName = NamedValues.value(candidate.scientificName());
        d.commonName = candidate.commonName();
        d.confidence = candidate.confidence();
        return d;
    }

    Identification.Candidate toCandidate() {
        observer.state("toCandidate", s -> s.observable(this, "row")).observe(Level.WARN);
        return new Identification.Candidate(ScientificName.of(scientificName), commonName, confidence);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(observationId, "observationId")
                .notBlank(scientificName, "scientificName")
                .atLeast(ordinal, 0, "ordinal")
                .inRangeOrNull(confidence, 0.0, 1.0, "confidence");
    }
}
