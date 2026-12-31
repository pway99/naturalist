package com.naturalist.ecology.journal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.FileName;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.PendingIdentificationId;
import com.naturalist.ecology.SightingId;
import com.naturalist.naturalist.NaturalistName;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Handling;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.observation.GridCell;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.ScientificName;
import com.naturalist.zone.ZoneId;
import com.naturalist.zone.subzone.SubZoneName;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

/**
 * Persistence view of a {@link PendingIdentification}: one row. The form's participants and interactions and the
 * model's answer are {@code jsonb}, written and read here as text: the participants and interactions as arrays of flat
 * domain / rank / name rows rebuilt through the {@link ParticipantRefCodec}, the answer as one object. The flat columns
 * hold the naturalist and sub-zone slugs and the zone and sighting UUIDs (cross-domain or soft, no FK), the optional
 * {@link GridCell} as a lat/lon pair and the optional failure as a column group (all null unless {@code FAILED}).
 */
@DboSchema(table = "pending_identification", primaryKey = "id", entity = PendingIdentification.class)
final class EcologyPendingIdentificationDbo implements Dbo {
    String id;                  // the PendingIdentificationId's UUID as text; the mapper casts it (::uuid)
    String naturalist;          // naturalist slug (cross-domain, no FK)
    String searched;            // jsonb text: an array of ParticipantRow
    String interactions;        // jsonb text: an array of InteractionRow
    Instant observedOn;
    String zoneId;              // nullable; the ZoneId's UUID as text
    String subZoneName;         // nullable
    Integer areaLat;            // nullable pair with areaLon
    Integer areaLon;
    String notes;               // nullable
    String target;
    Integer count;              // nullable
    String stage;               // nullable
    String location;            // nullable
    String correcting;          // nullable; the SightingId's UUID as text
    String photo;               // nullable; the stored photo's file name
    String status;              // PendingIdentification.Status constant name
    Instant submittedAt;
    Instant attemptedAt;        // nullable
    String answer;              // nullable jsonb text: an AnswerRow, present iff NOT_KEPT
    String failureReason;       // nullable; Failure.Reason constant name, present iff FAILED
    String failureLimit;        // nullable
    Instant failureResetAt;     // nullable

    private static final Observer observer = Observer.forClass(EcologyPendingIdentificationDbo.class);

    private static final ObjectMapper JSON = new ObjectMapper();

    private static final TypeReference<List<ParticipantRow>> PARTICIPANT_ROWS = new TypeReference<>() {
    };

    private static final TypeReference<List<InteractionRow>> INTERACTION_ROWS = new TypeReference<>() {
    };

    private static final TypeReference<AnswerRow> ANSWER_ROW = new TypeReference<>() {
    };

    /** One {@link Participant} as stored: the subject flat, as the sighting's participant rows hold it. */
    private record ParticipantRow(String domain, String rank, String name, Integer count, String stage) {
    }

    /** One {@link Interaction} as stored: both ends flat, the kind by name. */
    private record InteractionRow(String subjectDomain, String subjectRank, String subjectName, String kind,
                                  String objectDomain, String objectRank, String objectName) {
    }

    /** The {@link PendingIdentification.Answer} as stored. */
    private record AnswerRow(String reason, String scientificName, String commonName, String modelNote, String addressSeen,
                             String evidence, List<String> eolLineage) {
    }

    static EcologyPendingIdentificationDbo from(PendingIdentification pending, ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .namedEntity(pending, "pending")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologyPendingIdentificationDbo d = new EcologyPendingIdentificationDbo();
        d.id = NamedValues.value(pending.id()).toString();
        d.naturalist = NamedValues.value(pending.naturalist());
        d.searched = write("writeSearched", pending.searched().stream()
                .map(participant -> participantRow(participant, codec))
                .toList());
        d.interactions = write("writeInteractions", pending.interactions().stream()
                .map(interaction -> interactionRow(interaction, codec))
                .toList());
        d.observedOn = pending.observedOn();
        d.zoneId = pending.zone() == null ? null : NamedValues.value(pending.zone()).toString();
        d.subZoneName = pending.subZone() == null ? null : NamedValues.value(pending.subZone());
        GridCell area = pending.area();
        if (area != null) {
            d.areaLat = area.latIndex();
            d.areaLon = area.lonIndex();
        }
        d.notes = pending.notes();
        d.target = pending.target();
        d.count = pending.count();
        d.stage = pending.stage();
        d.location = pending.location();
        d.correcting = pending.correcting() == null ? null : NamedValues.value(pending.correcting()).toString();
        d.photo = pending.photo() == null ? null : NamedValues.value(pending.photo());
        d.status = pending.status().name();
        d.submittedAt = pending.submittedAt();
        d.attemptedAt = pending.attemptedAt();
        PendingIdentification.Answer answer = pending.answer();
        if (answer != null) {
            d.answer = write("writeAnswer", new AnswerRow(answer.reason(), NamedValues.value(answer.scientificName()),
                    answer.commonName(), answer.modelNote(), answer.addressSeen(), answer.evidence(),
                    answer.eolLineage()));
        }
        PendingIdentification.Failure failure = pending.failure();
        if (failure != null) {
            d.failureReason = failure.reason().name();
            d.failureLimit = failure.limit();
            d.failureResetAt = failure.resetAt();
        }
        return d;
    }

    PendingIdentification toEntity(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // a subject the codec cannot resolve reads as null: the participant is invalid and its consumer decides
        List<Participant> participants = read("readSearched", searched, PARTICIPANT_ROWS).stream()
                .map(row -> new Participant(codec.resolve(row.domain(), row.rank(), row.name()), row.count(),
                        row.stage()))
                .toList();
        List<Interaction> interactionList = read("readInteractions", interactions, INTERACTION_ROWS).stream()
                .map(row -> new Interaction(
                        codec.resolve(row.subjectDomain(), row.subjectRank(), row.subjectName()),
                        Enums.named(InteractionKind.class, row.kind()),
                        codec.resolve(row.objectDomain(), row.objectRank(), row.objectName())))
                .toList();
        PendingIdentification.Answer answerValue = null;
        if (answer != null) {
            AnswerRow row = read("readAnswer", answer, ANSWER_ROW);
            answerValue = new PendingIdentification.Answer(row.reason(),
                    row.scientificName() == null ? null : ScientificName.of(row.scientificName()), row.commonName(),
                    row.modelNote(), row.addressSeen(), row.evidence(), row.eolLineage());
        }
        PendingIdentification.Failure failureValue = failureReason == null ? null
                : new PendingIdentification.Failure(
                Enums.named(PendingIdentification.Failure.Reason.class, failureReason), failureLimit, failureResetAt);
        return new PendingIdentification(
                NamedValues.read(PendingIdentificationId.class, id),
                NaturalistName.of(naturalist),
                participants,
                interactionList,
                observedOn,
                zoneId == null ? null : NamedValues.read(ZoneId.class, zoneId),
                subZoneName == null ? null : SubZoneName.of(subZoneName),
                areaLat == null || areaLon == null ? null : GridCell.of(areaLat, areaLon),
                notes,
                target,
                count,
                stage,
                location,
                correcting == null ? null : NamedValues.read(SightingId.class, correcting),
                photo == null ? null : FileName.of(photo),
                Enums.named(PendingIdentification.Status.class, status),
                submittedAt,
                attemptedAt,
                answerValue,
                failureValue);
    }

    private static ParticipantRow participantRow(Participant participant, ParticipantRefCodec codec) {
        EntityRef subject = participant.subject();
        return new ParticipantRow(subject.domain().value(), codec.rankOf(subject), NamedValues.value(subject.name()),
                participant.count(), participant.stage());
    }

    private static InteractionRow interactionRow(Interaction interaction, ParticipantRefCodec codec) {
        EntityRef subject = interaction.subject();
        EntityRef object = interaction.object();
        return new InteractionRow(subject.domain().value(), codec.rankOf(subject), NamedValues.value(subject.name()),
                interaction.kind().name(), object.domain().value(), codec.rankOf(object),
                NamedValues.value(object.name()));
    }

    private static String write(String operation, Object value) {
        try {
            return JSON.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            observer.noticeError("write", operation, e, Handling.WRAPPED);
            throw new IllegalStateException("Cannot store the pending identification", e);
        }
    }

    private static <T> T read(String operation, String json, TypeReference<T> type) {
        try {
            return JSON.readValue(json, type);
        } catch (JsonProcessingException | RuntimeException e) {
            observer.noticeError("read", operation, e, Handling.WRAPPED);
            throw new IllegalStateException("Cannot read the stored pending identification", e);
        }
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(PendingIdentificationId.class, id) != null, "id")
                .kebabFormat(naturalist, "naturalist")
                .maxLength(naturalist, NaturalistName.MAX_LENGTH, "naturalist")
                .notBlank(searched, "searched")
                .notBlank(interactions, "interactions")
                .notNull(observedOn, "observedOn")
                .whenNotNull(zoneId, z -> z
                        .isTrue(NamedValues.read(ZoneId.class, zoneId) != null, "zoneId"))
                .whenNotNull(subZoneName, z -> z
                        .kebabFormat(subZoneName, "subZoneName")
                        .maxLength(subZoneName, 64, "subZoneName"))
                .isTrue((areaLat == null) == (areaLon == null), "areaLatAndLonTogether")
                .notBlank(target, "target")
                .atLeastOrNull(count, 1, "count")
                .whenNotNull(stage, s -> s.maxLength(stage, Participant.MAX_STAGE_LENGTH, "stage"))
                .whenNotNull(correcting, s -> s
                        .isTrue(NamedValues.read(SightingId.class, correcting) != null, "correcting"))
                .whenNotNull(photo, s -> s.maxLength(photo, 255, "photo"))
                .notBlank(status, "status")
                .maxLength(status, 16, "status")
                .enumValue(status, PendingIdentification.Status.class, "status")
                .notNull(submittedAt, "submittedAt")
                .whenNotNull(failureReason, s -> s
                        .maxLength(failureReason, 32, "failureReason")
                        .enumValue(failureReason, PendingIdentification.Failure.Reason.class, "failureReason"));
    }
}
