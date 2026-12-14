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
 * Child row for one participant a {@link SightingPhoto} shows, in the order it was tagged. The subject is a
 * cross-domain {@link EntityRef}, stored flat as domain / rank / name (no FK: the subject lives in another
 * domain) and rebuilt through the {@link ParticipantRefCodec}, which also reads the rank on the way in.
 */
@DboSchema(table = "sighting_photo_subject", primaryKey = "photo_id,ordinal",
        foreignKeys = @Fk(columns = "photo_id", references = "sighting_photo(id)"),
        entity = SightingPhoto.class)
final class EcologySightingPhotoSubjectDbo implements Dbo {
    String photoId;        // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String subjectDomain;
    String subjectRank;
    String subjectName;

    private static final Observer observer = Observer.forClass(EcologySightingPhotoSubjectDbo.class);

    static EcologySightingPhotoSubjectDbo from(String photoId, Integer ordinal, EntityRef subject,
                                               ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .notBlank(photoId, "photoId")
                .notNull(ordinal, "ordinal")
                .valueObject(subject, "subject")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologySightingPhotoSubjectDbo d = new EcologySightingPhotoSubjectDbo();
        d.photoId = photoId;
        d.ordinal = ordinal;
        d.subjectDomain = subject.domain().value();
        d.subjectRank = codec.rankOf(subject);
        d.subjectName = NamedValues.value(subject.name());
        return d;
    }

    EntityRef toSubject(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toSubject");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // a subject the codec cannot resolve reads as null: the photo is invalid and its consumer decides
        return codec.resolve(subjectDomain, subjectRank, subjectName);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(photoId, "photoId")
                .notNull(ordinal, "ordinal")
                .notBlank(subjectDomain, "subjectDomain")
                .maxLength(subjectDomain, 64, "subjectDomain")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 32, "subjectRank")
                .notBlank(subjectName, "subjectName")
                .maxLength(subjectName, 128, "subjectName");
    }
}
