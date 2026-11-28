package com.naturalist.plants;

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
 * Persistence view of a plant {@link OrganismObservation} — a surrogate-UUID {@code Entity} keyed by
 * {@link PlantObservationId}. Its {@code subject} is a polymorphic {@link PlantRankName} stored as a
 * {@code subject_rank} discriminator + {@code subject} slug (no FK — it spans four rank tables) and
 * rebuilt in-module as the permit its rank names (null for a rank
 * that names none). {@code observedBy} is a
 * cross-domain naturalist slug (no FK). The nullable owned {@link Identification} flattens to the
 * {@code identification_confidence}/{@code identification_evidence} column group (both null when it is
 * absent); its {@code alternatives} are a child table ({@link PlantObservationCandidateDbo}), so the
 * adapter passes them to {@link #toEntity(List)}.
 */
@DboSchema(table = "plant_observation", primaryKey = "id", entity = OrganismObservation.class)
final class PlantObservationDbo implements Dbo {
    String id;             // the PlantObservationId's UUID as text; mapper casts it (::uuid)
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

    private static final Observer observer = Observer.forClass(PlantObservationDbo.class);

    static PlantObservationDbo from(OrganismObservation<PlantObservationId, PlantRankName> o) {
        observer.arguments("from", i -> i
                .namedEntity(o, "o"))
                .throwWhenInvalid();
        PlantObservationDbo d = new PlantObservationDbo();
        d.id = o.id().value().toString();
        d.observedBy = o.observedBy().value();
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

    OrganismObservation<PlantObservationId, PlantRankName> toEntity(List<Identification.Candidate> alternatives) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(alternatives, "alternatives"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // any of the group present builds one, so a half-set group or orphan candidates reach the consumer
        boolean identified = identificationConfidence != null
                || identificationEvidence != null
                || !alternatives.isEmpty();
        Identification identification = !identified ? null
                : new Identification(identificationConfidence, identificationEvidence, alternatives);
        return new OrganismObservation<>(
                NamedValues.read(PlantObservationId.class, id),
                NaturalistName.of(observedBy),
                subjectRankName(),
                observedOn,
                notes,
                location,
                areaLat == null || areaLon == null ? null : GridCell.of(areaLat, areaLon),
                identification);
    }

    /**
     * The observed taxon's typed name, or null when {@code subjectRank} names no rank {@link PlantRankName}
     * accepts. Never throws: an invalid slug is handed on inside the name for the consumer to observe.
     */
    private PlantRankName subjectRankName() {
        LinealRank rank = Enums.named(LinealRank.class, subjectRank);
        if (rank == null) return null;
        return switch (rank) {
            case ORDER -> PlantOrderName.of(subject);
            case FAMILY -> PlantFamilyName.of(subject);
            case GENUS -> PlantGenusName.of(subject);
            case SPECIES -> PlantSpeciesName.of(subject);
            case KINGDOM, PHYLUM, CLASS, SUBSPECIES -> null;
        };
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(PlantObservationId.class, id) != null, "id")
                .kebabFormat(observedBy, "observedBy")
                .maxLength(observedBy, 64, "observedBy")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 16, "subjectRank")
                .enumValue(subjectRank, LinealRank.class, "subjectRank")
                .isTrue(PlantRankName.isPlantRank(Enums.named(LinealRank.class, subjectRank)), "isPlantRank")
                .kebabFormat(subject, "subject")
                .maxLength(subject, 64, "subject")
                .notNull(observedOn, "observedOn")
                .isTrue((areaLat == null) == (areaLon == null), "areaLatAndLonTogether")
                .isTrue((identificationConfidence == null) == (identificationEvidence == null),
                        "identificationConfidenceAndEvidenceTogether");
    }
}
