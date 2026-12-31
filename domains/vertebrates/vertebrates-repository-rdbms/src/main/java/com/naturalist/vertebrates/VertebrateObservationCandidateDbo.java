package com.naturalist.vertebrates;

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
 * Child row for one runner-up {@link Identification.Candidate} of a vertebrate observation's vision
 * identification. Ordered within its parent by {@code ordinal} so the reconstructed
 * {@code List<Candidate>} preserves the model's ranking. The parent is a surrogate-UUID entity, so the
 * row carries the observation's UUID directly (FK-enforced) — no name indirection.
 */
@DboSchema(table = "vertebrate_observation_candidate", primaryKey = "observation_id,ordinal",
        foreignKeys = @Fk(columns = "observation_id", references = "vertebrate_observation(id)"),
        entity = OrganismObservation.class)
final class VertebrateObservationCandidateDbo implements Dbo {
    String observationId;  // parent UUID as text; mapper casts it (::uuid)
    Integer ordinal;
    String scientificName;
    String commonName;     // nullable
    Double confidence;     // nullable: the model may name a runner-up without scoring it

    private static final Observer observer = Observer.forClass(VertebrateObservationCandidateDbo.class);

    static VertebrateObservationCandidateDbo from(String observationId, Integer ordinal, Identification.Candidate c) {
        observer.arguments("from", i -> i
                .notBlank(observationId, "observationId")
                .notNull(ordinal, "ordinal")
                .valueObject(c, "c"))
                .throwWhenInvalid();
        VertebrateObservationCandidateDbo d = new VertebrateObservationCandidateDbo();
        d.observationId = observationId;
        d.ordinal = ordinal;
        d.scientificName = NamedValues.value(c.scientificName());
        d.commonName = c.commonName();
        d.confidence = c.confidence();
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
                .notNull(ordinal, "ordinal")
                .notBlank(scientificName, "scientificName")
                .inRangeOrNull(confidence, 0.0, 1.0, "confidence");
    }
}
