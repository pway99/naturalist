package com.naturalist.vertebrates;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ddd.Enums;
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
import com.naturalist.taxonomy.LinealRank;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Persistence view of a vertebrate {@link OrganismObservation} — a surrogate-UUID {@code Entity} keyed by
 * {@link VertebrateObservationId}. Its {@code subject} is a polymorphic {@link VertebrateRankName} stored as a
 * {@code subject_rank} discriminator + {@code subject} slug (no FK — it spans four rank tables) and
 * rebuilt through {@link VertebrateRankName#read} as the permit its rank names (null for a rank
 * that names none). {@code observedBy} is a
 * cross-domain naturalist slug (no FK). The nullable owned {@link Identification} flattens to the
 * {@code identification_confidence}/{@code identification_evidence} column group (both null when it is
 * absent); its {@code alternatives} are a child table ({@link VertebrateObservationCandidateDbo}), so the
 * adapter passes them to {@link #toEntity(List)}.
 */
@DboSchema(table = "vertebrate_observation", primaryKey = "id", entity = OrganismObservation.class)
final class VertebrateObservationDbo implements Dbo {
    String id;             // the VertebrateObservationId's UUID as text; mapper casts it (::uuid)
    String observedBy;     // naturalist slug (cross-domain, no FK)
    String subjectRank;    // ORDER|FAMILY|GENUS|SPECIES
    String subject;        // rank-name slug (polymorphic, no FK)
    Instant observedOn;
    String notes;          // nullable
    String location;       // nullable
    Integer areaLat;       // nullable pair with areaLon: the GridCell's latIndex
    Integer areaLon;       // GridCell lonIndex; null exactly when areaLat is
    Double identificationConfidence;  // nullable group: present iff the observation has an Identification
    String identificationEvidence;    // nullable group

    private static final Observer observer = Observer.forClass(VertebrateObservationDbo.class);

    static VertebrateObservationDbo from(OrganismObservation<VertebrateObservationId, VertebrateRankName> o) {
        observer.arguments("from", i -> i
                .namedEntity(o, "o"))
                .throwWhenInvalid();
        VertebrateObservationDbo d = new VertebrateObservationDbo();
        d.id = NamedValues.value(o.id()).toString();
        d.observedBy = NamedValues.value(o.observedBy());
        d.subjectRank = o.subject().rank().name();
        d.subject = o.subject().value();
        d.observedOn = o.observedOn();
        d.notes = o.notes();
        d.location = o.location();
        GridCell area = o.area();
        if (area != null) {
            d.areaLat = area.latIndex();
            d.areaLon = area.lonIndex();
        }
        Identification ident = o.identification();
        if (ident != null) {
            d.identificationConfidence = ident.confidence();
            d.identificationEvidence = ident.evidence();
        }
        return d;
    }

    OrganismObservation<VertebrateObservationId, VertebrateRankName> toEntity(List<Identification.Candidate> alternatives) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        List<Identification.Candidate> alternativesOrNone = methodObserver.arguments(i -> i
                .notNull(alternatives, "alternatives"))
                .observe(Level.WARN)
                .whenValid(() -> alternatives)
                .otherwise(List::of);
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // any of the group present builds one, so a half-set group or orphan candidates reach the consumer
        boolean identified = identificationConfidence != null
                || identificationEvidence != null
                || !alternativesOrNone.isEmpty();
        Identification identification = !identified ? null
                : new Identification(identificationConfidence, identificationEvidence, alternativesOrNone);
        return new OrganismObservation<>(
                NamedValues.read(VertebrateObservationId.class, id),
                NaturalistName.of(observedBy),
                VertebrateRankName.read(subjectRank, subject),
                observedOn,
                notes,
                location,
                areaLat == null || areaLon == null ? null : GridCell.of(areaLat, areaLon),
                identification);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(VertebrateObservationId.class, id) != null, "id")
                .kebabFormat(observedBy, "observedBy")
                .maxLength(observedBy, NaturalistName.MAX_LENGTH, "observedBy")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 16, "subjectRank")
                .enumValue(subjectRank, LinealRank.class, "subjectRank")
                .isTrue(VertebrateRankName.isVertebrateRank(Enums.named(LinealRank.class, subjectRank)), "isVertebrateRank")
                .kebabFormat(subject, "subject")
                .maxLength(subject, 64, "subject")
                .notNull(observedOn, "observedOn")
                .isTrue((areaLat == null) == (areaLon == null), "areaLatAndLonTogether")
                .isTrue((identificationConfidence == null) == (identificationEvidence == null),
                        "identificationConfidenceAndEvidenceTogether");
    }
}
