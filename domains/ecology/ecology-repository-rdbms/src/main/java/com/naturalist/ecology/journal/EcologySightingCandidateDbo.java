package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.observation.Identification;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import com.naturalist.taxonomy.ScientificName;
import java.util.function.Consumer;

/** Child row for one runner-up {@link Identification.Candidate} of a sighting's identification, in rank order. */
@DboSchema(table = "sighting_candidate", primaryKey = "sighting_id,ordinal",
        foreignKeys = @Fk(columns = "sighting_id", references = "sighting(id)"),
        entity = Sighting.class)
final class EcologySightingCandidateDbo implements Dbo {
    String sightingId;     // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String scientificName;
    String commonName;     // nullable
    Double confidence;     // nullable: the model may name a runner-up without scoring it

    private static final Observer observer = Observer.forClass(EcologySightingCandidateDbo.class);

    static EcologySightingCandidateDbo from(String sightingId, Integer ordinal, Identification.Candidate c) {
        observer.arguments("from", i -> i
                .notBlank(sightingId, "sightingId")
                .notNull(ordinal, "ordinal")
                .valueObject(c, "c"))
                .throwWhenInvalid();
        EcologySightingCandidateDbo d = new EcologySightingCandidateDbo();
        d.sightingId = sightingId;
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
                .notBlank(sightingId, "sightingId")
                .notNull(ordinal, "ordinal")
                .notBlank(scientificName, "scientificName")
                .inRangeOrNull(confidence, 0.0, 1.0, "confidence");
    }
}
