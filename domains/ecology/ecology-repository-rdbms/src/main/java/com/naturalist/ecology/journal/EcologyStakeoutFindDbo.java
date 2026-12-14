package com.naturalist.ecology.journal;

import com.naturalist.catalog.EntityRef;
import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.ecology.StakeoutFindId;
import com.naturalist.ecology.StakeoutId;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.MethodObserver;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.persistence.Fk;

import java.util.function.Consumer;

/**
 * Persistence view of a {@link StakeoutFind}: a surrogate-UUID row holding a within-ecology key to its stakeout. The
 * visitor is a cross-domain {@link EntityRef} stored flat (no FK) and rebuilt through the {@link ParticipantRefCodec}.
 */
@DboSchema(table = "stakeout_find", primaryKey = "id",
        foreignKeys = @Fk(columns = "stakeout_id", references = "stakeout(id)"),
        entity = StakeoutFind.class)
final class EcologyStakeoutFindDbo implements Dbo {
    String id;             // the StakeoutFindId's UUID as text; the mapper casts it (::uuid)
    String stakeoutId;     // the stakeout's UUID as text
    String subjectDomain;
    String subjectRank;
    String subjectName;
    String kind;           // InteractionKind constant name
    Integer count;

    private static final Observer observer = Observer.forClass(EcologyStakeoutFindDbo.class);

    static EcologyStakeoutFindDbo from(StakeoutFind find, ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .namedEntity(find, "find")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologyStakeoutFindDbo d = new EcologyStakeoutFindDbo();
        d.id = NamedValues.value(find.id()).toString();
        d.stakeoutId = NamedValues.value(find.stakeoutId()).toString();
        EntityRef subject = find.subject();
        d.subjectDomain = subject.domain().value();
        d.subjectRank = codec.rankOf(subject);
        d.subjectName = NamedValues.value(subject.name());
        d.kind = find.kind().name();
        d.count = find.count();
        return d;
    }

    StakeoutFind toEntity(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // a subject the codec cannot resolve reads as null: the find is invalid and its consumer decides
        return new StakeoutFind(
                NamedValues.read(StakeoutFindId.class, id),
                NamedValues.read(StakeoutId.class, stakeoutId),
                codec.resolve(subjectDomain, subjectRank, subjectName),
                Enums.named(InteractionKind.class, kind),
                count);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(StakeoutFindId.class, id) != null, "id")
                .isTrue(NamedValues.read(StakeoutId.class, stakeoutId) != null, "stakeoutId")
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
