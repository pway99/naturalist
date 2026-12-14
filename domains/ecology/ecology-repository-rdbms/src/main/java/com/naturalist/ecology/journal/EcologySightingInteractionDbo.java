package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Enums;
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
 * Child row for one {@link Interaction} of a sighting, in the order it was recorded. Both ends are
 * cross-domain {@link EntityRef}s stored flat (no FK) and rebuilt through the {@link ParticipantRefCodec}.
 */
@DboSchema(table = "sighting_interaction", primaryKey = "sighting_id,ordinal",
        foreignKeys = @Fk(columns = "sighting_id", references = "sighting(id)"),
        entity = Sighting.class)
final class EcologySightingInteractionDbo implements Dbo {
    String sightingId;     // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String subjectDomain;
    String subjectRank;
    String subjectName;
    String kind;           // InteractionKind constant name
    String objectDomain;
    String objectRank;
    String objectName;

    private static final Observer observer = Observer.forClass(EcologySightingInteractionDbo.class);

    static EcologySightingInteractionDbo from(String sightingId, Integer ordinal, Interaction interaction,
                                              ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .notBlank(sightingId, "sightingId")
                .notNull(ordinal, "ordinal")
                .valueObject(interaction, "interaction")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologySightingInteractionDbo d = new EcologySightingInteractionDbo();
        d.sightingId = sightingId;
        d.ordinal = ordinal;
        EntityRef subject = interaction.subject();
        d.subjectDomain = subject.domain().value();
        d.subjectRank = codec.rankOf(subject);
        d.subjectName = NamedValues.value(subject.name());
        d.kind = interaction.kind().name();
        EntityRef object = interaction.object();
        d.objectDomain = object.domain().value();
        d.objectRank = codec.rankOf(object);
        d.objectName = NamedValues.value(object.name());
        return d;
    }

    Interaction toInteraction(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toInteraction");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new Interaction(
                codec.resolve(subjectDomain, subjectRank, subjectName),
                Enums.named(InteractionKind.class, kind),
                codec.resolve(objectDomain, objectRank, objectName));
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
                .notBlank(kind, "kind")
                .maxLength(kind, 32, "kind")
                .enumValue(kind, InteractionKind.class, "kind")
                .notBlank(objectDomain, "objectDomain")
                .maxLength(objectDomain, 64, "objectDomain")
                .notBlank(objectRank, "objectRank")
                .maxLength(objectRank, 32, "objectRank")
                .notBlank(objectName, "objectName")
                .maxLength(objectName, 128, "objectName");
    }
}
