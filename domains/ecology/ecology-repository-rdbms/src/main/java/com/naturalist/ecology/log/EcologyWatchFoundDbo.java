package com.naturalist.ecology.log;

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
 * Child row for one {@link Watch.Found} of a watch, in the order it was recorded. The visitor is a cross-domain
 * {@link EntityRef} stored flat (no FK) and rebuilt through the {@link ParticipantRefCodec}.
 */
@DboSchema(table = "watch_found", primaryKey = "watch_id,ordinal",
        foreignKeys = @Fk(columns = "watch_id", references = "watch(id)"),
        entity = Watch.class)
final class EcologyWatchFoundDbo implements Dbo {
    String watchId;        // parent UUID as text; the mapper casts it (::uuid)
    Integer ordinal;
    String subjectDomain;
    String subjectRank;
    String subjectName;
    String kind;           // InteractionKind constant name
    Integer count;

    private static final Observer observer = Observer.forClass(EcologyWatchFoundDbo.class);

    static EcologyWatchFoundDbo from(String watchId, Integer ordinal, Watch.Found found, ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .notBlank(watchId, "watchId")
                .notNull(ordinal, "ordinal")
                .valueObject(found, "found")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologyWatchFoundDbo d = new EcologyWatchFoundDbo();
        d.watchId = watchId;
        d.ordinal = ordinal;
        EntityRef subject = found.subject();
        d.subjectDomain = subject.domain().value();
        d.subjectRank = codec.rankOf(subject);
        d.subjectName = NamedValues.value(subject.name());
        d.kind = found.kind().name();
        d.count = found.count();
        return d;
    }

    Watch.Found toFound(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toFound");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        return new Watch.Found(
                codec.resolve(subjectDomain, subjectRank, subjectName),
                Enums.named(InteractionKind.class, kind),
                count);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .notBlank(watchId, "watchId")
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
                .atLeast(count, 1, "count");
    }
}
