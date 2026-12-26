package com.naturalist.ecology.journal;

import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.observation.Identification;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link Sighting}: the parent row only. Its participants, interactions and the
 * identification's runner-up candidates are child tables the adapter loads in one batched select each and hands
 * to {@link #toEntity}. The naturalist and the sub-zone are cross-domain slugs and the zone a cross-domain UUID (no FK); the nullable
 * owned {@link Identification} flattens to the {@code identification_confidence} / {@code identification_evidence}
 * column group (both null when it is absent), and the nullable {@link GridCell} to a lat/lon pair.
 */
@DboSchema(table = "sighting", primaryKey = "id", entity = Sighting.class)
final class EcologySightingDbo implements Dbo {
    String id;                        // the SightingId's UUID as text; the mapper casts it (::uuid)
    String observedBy;                // naturalist slug (cross-domain, no FK)
    Instant observedOn;
    String zoneId;                  // nullable; the ZoneId's UUID as text; the mapper casts it (::uuid)
    String subZoneName;               // nullable
    Integer areaLat;                  // nullable pair with areaLon
    Integer areaLon;
    String notes;                     // nullable
    Double identificationConfidence;  // nullable group: present iff the sighting has an Identification
    String identificationEvidence;

    private static final Observer observer = Observer.forClass(EcologySightingDbo.class);

    static EcologySightingDbo from(Sighting sighting) {
        observer.arguments("from", i -> i
                .namedEntity(sighting, "sighting"))
                .throwWhenInvalid();
        EcologySightingDbo d = new EcologySightingDbo();
        d.id = NamedValues.value(sighting.id()).toString();
        d.observedBy = NamedValues.value(sighting.observedBy());
        d.observedOn = sighting.observedOn();
        d.zoneId = sighting.zone() == null ? null : NamedValues.value(sighting.zone()).toString();
        d.subZoneName = sighting.subZone() == null ? null : NamedValues.value(sighting.subZone());
        GridCell area = sighting.area();
        if (area != null) {
            d.areaLat = area.latIndex();
            d.areaLon = area.lonIndex();
        }
        d.notes = sighting.notes();
        Identification identification = sighting.identification();
        if (identification != null) {
            d.identificationConfidence = identification.confidence();
            d.identificationEvidence = identification.evidence();
        }
        return d;
    }

    Sighting toEntity(List<Participant> participants, List<Interaction> interactions,
                      List<Identification.Candidate> alternatives) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        List<Participant> participantsOrNone = methodObserver.arguments(i -> i
                .notNull(participants, "participants"))
                .observe(Level.WARN)
                .whenValid(() -> participants)
                .otherwise(List::of);
        List<Interaction> interactionsOrNone = methodObserver.arguments(i -> i
                .notNull(interactions, "interactions"))
                .observe(Level.WARN)
                .whenValid(() -> interactions)
                .otherwise(List::of);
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
        return new Sighting(
                NamedValues.read(SightingId.class, id),
                NaturalistName.of(observedBy),
                participantsOrNone,
                interactionsOrNone,
                observedOn,
                zoneId == null ? null : NamedValues.read(ZoneId.class, zoneId),
                subZoneName == null ? null : SubZoneName.of(subZoneName),
                areaLat == null || areaLon == null ? null : GridCell.of(areaLat, areaLon),
                notes,
                identification);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(SightingId.class, id) != null, "id")
                .kebabFormat(observedBy, "observedBy")
                .maxLength(observedBy, NaturalistName.MAX_LENGTH, "observedBy")
                .notNull(observedOn, "observedOn")
                .whenNotNull(zoneId, z -> z
                        .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId"))
                .whenNotNull(subZoneName, z -> z
                        .kebabFormat(subZoneName, "subZoneName")
                        .maxLength(subZoneName, 64, "subZoneName"))
                .isTrue((areaLat == null) == (areaLon == null), "areaLatAndLonTogether")
                .isTrue((identificationConfidence == null) == (identificationEvidence == null),
                        "identificationConfidenceAndEvidenceTogether");
    }
}
