package com.naturalist.insects;

import com.naturalist.ddd.NamedValues;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.observation.OrganismObservation;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Persistence view of an insect {@link OrganismObservation} — a surrogate-UUID {@code Entity} keyed by
 * {@link InsectObservationId}. Polymorphic {@link InsectRankName} subject stored as a {@code subject_rank}
 * discriminator + {@code subject} slug (no FK; up to 96 chars for a subspecies) and rebuilt in-module
 * as the {@link InsectRankName} permit its rank names (null for any other rank). {@code observedBy} is
 * a cross-domain naturalist slug (no FK). The nullable {@link GridCell} area is the {@code area_lat}/{@code area_lon} pair, both null
 * when absent. The nullable owned {@link Identification} flattens to the confidence/evidence column group; its
 * {@code alternatives} are the {@link InsectObservationCandidateDbo} child table.
 */
@DboSchema(table = "insect_observation", primaryKey = "id", entity = OrganismObservation.class)
final class InsectObservationDbo implements Dbo {
    String id;
    String observedBy;
    String subjectRank;
    String subject;
    Instant observedOn;
    String notes;
    String location;
    Integer areaLat;
    Integer areaLon;
    Double identificationConfidence;
    String identificationEvidence;

    private static final Observer observer = Observer.forClass(InsectObservationDbo.class);

    static InsectObservationDbo from(OrganismObservation<InsectObservationId, InsectRankName> observation) {
        observer.arguments("from", i -> i
                .namedEntity(observation, "observation"))
                .throwWhenInvalid();
        InsectObservationDbo d = new InsectObservationDbo();
        d.id = NamedValues.value(observation.id()).toString();
        d.observedBy = NamedValues.value(observation.observedBy());
        d.subjectRank = observation.subject().rank().name();
        d.subject = observation.subject().value();
        d.observedOn = observation.observedOn();
        d.notes = observation.notes();
        d.location = observation.location();
        GridCell area = observation.area();
        if (area != null) {
            d.areaLat = area.latIndex();
            d.areaLon = area.lonIndex();
        }
        Identification ident = observation.identification();
        if (ident != null) {
            d.identificationConfidence = ident.confidence();
            d.identificationEvidence = ident.evidence();
        }
        return d;
    }

    OrganismObservation<InsectObservationId, InsectRankName> toEntity(List<Identification.Candidate> alternatives) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        List<Identification.Candidate> alternativesOrNone = methodObserver.arguments(i -> i
                .notNull(alternatives, "alternatives"))
                .observe(Level.WARN)
                .whenValid(() -> alternatives)
                .otherwise(List::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        Identification identification = identificationConfidence == null ? null
                : new Identification(identificationConfidence, identificationEvidence, alternativesOrNone);
        return new OrganismObservation<>(
                NamedValues.read(InsectObservationId.class, id),
                NaturalistName.of(observedBy),
                InsectRankName.read(subjectRank, subject),
                observedOn,
                notes,
                location,
                areaLat == null || areaLon == null ? null : GridCell.of(areaLat, areaLon),
                identification);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(id, "id")
                .kebabFormat(observedBy, "observedBy")
                .maxLength(observedBy, NaturalistName.MAX_LENGTH, "observedBy")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 16, "subjectRank")
                .isTrue(InsectRankName.read(subjectRank, subject) != null, "isInsectRank")
                .kebabFormat(subject, "subject")
                .maxLength(subject, 96, "subject")
                .notNull(observedOn, "observedOn")
                .isTrue((areaLat == null) == (areaLon == null), "areaLatAndLonTogether")
                .isTrue(NamedValues.read(InsectObservationId.class, id) != null, "idIsUuid")
                .isTrue(identificationEvidence == null || identificationConfidence != null, "evidenceHasConfidence");
    }
}
