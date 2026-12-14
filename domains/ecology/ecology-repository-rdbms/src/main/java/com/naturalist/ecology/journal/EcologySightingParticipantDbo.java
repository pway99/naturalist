package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Child row for one {@link Participant} of a sighting, in the order it was recorded. The subject is a
 * cross-domain {@link EntityRef}, stored flat as domain / rank / name (no FK: the subject lives in another
 * domain) and rebuilt through the {@link ParticipantRefCodec}, which also reads the rank on the way in.
 */
@DboSchema(table = "sighting_participant", primaryKey = "sighting_id,ordinal",
        foreignKeys = @Fk(columns = "sighting_id", references = "sighting(id)"),
        entity = Sighting.class)
final class EcologySightingParticipantDbo implements Dbo {
    String sightingId;     // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String subjectDomain;
    String subjectRank;
    String subjectName;
    Integer count;         // nullable
    String stage;          // nullable

    private static final Observer observer = Observer.forClass(EcologySightingParticipantDbo.class);

    static EcologySightingParticipantDbo from(String sightingId, Integer ordinal, Participant participant,
                                              ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .notBlank(sightingId, "sightingId")
                .notNull(ordinal, "ordinal")
                .valueObject(participant, "participant")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologySightingParticipantDbo d = new EcologySightingParticipantDbo();
        d.sightingId = sightingId;
        d.ordinal = ordinal;
        EntityRef subject = participant.subject();
        d.subjectDomain = subject.domain().value();
        d.subjectRank = codec.rankOf(subject);
        d.subjectName = NamedValues.value(subject.name());
        d.count = participant.count();
        d.stage = participant.stage();
        return d;
    }

    Participant toParticipant(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toParticipant");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // a subject the codec cannot resolve reads as null: the participant is invalid and its consumer decides
        return new Participant(codec.resolve(subjectDomain, subjectRank, subjectName), count, stage);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(sightingId, "sightingId")
                .notNull(ordinal, "ordinal")
                .notBlank(subjectDomain, "subjectDomain")
                .maxLength(subjectDomain, 64, "subjectDomain")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 32, "subjectRank")
                .notBlank(subjectName, "subjectName")
                .maxLength(subjectName, 128, "subjectName")
                .atLeastOrNull(count, 1, "count")
                .whenNotNull(stage, s -> s.maxLength(stage, Participant.MAX_STAGE_LENGTH, "stage"));
    }
}
