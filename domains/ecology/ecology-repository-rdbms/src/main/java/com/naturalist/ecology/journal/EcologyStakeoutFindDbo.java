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
 * organism found is a cross-domain {@link EntityRef} stored flat (no FK) and rebuilt through the
 * {@link ParticipantRefCodec}. A row with a {@code kind} is a {@link Found.Visitor}; one without is a
 * {@link Found.Spotted}.
 */
@DboSchema(table = "stakeout_find", primaryKey = "id",
        foreignKeys = @Fk(columns = "stakeout_id", references = "stakeout(id)"),
        entity = StakeoutFind.class)
final class EcologyStakeoutFindDbo implements Dbo {
    String id;             // the StakeoutFindId's UUID as text; the mapper casts it (::uuid)
    String stakeoutId;     // the stakeout's UUID as text
    String subjectDomain;  // nullable group: the three are null together for something in words only
    String subjectRank;
    String subjectName;
    String kind;           // InteractionKind constant name; null for something spotted
    Integer count;         // nullable for something spotted
    String words;          // nullable
    String lookedWhere;    // nullable; LookedWhere constant name

    private static final Observer observer = Observer.forClass(EcologyStakeoutFindDbo.class);

    static EcologyStakeoutFindDbo from(StakeoutFind find, ParticipantRefCodec codec) {
        observer.arguments("from", i -> i
                .namedEntity(find, "find")
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        EcologyStakeoutFindDbo d = new EcologyStakeoutFindDbo();
        d.id = NamedValues.value(find.id()).toString();
        d.stakeoutId = NamedValues.value(find.stakeoutId()).toString();
        switch (find.found()) {
            case Found.Visitor visitor -> {
                d.subjectDomain = visitor.subject().domain().value();
                d.subjectRank = codec.rankOf(visitor.subject());
                d.subjectName = NamedValues.value(visitor.subject().name());
                d.kind = visitor.kind().name();
                d.count = visitor.count();
            }
            case Found.Spotted spotted -> {
                EntityRef subject = spotted.subject();
                if (subject != null) {
                    d.subjectDomain = subject.domain().value();
                    d.subjectRank = codec.rankOf(subject);
                    d.subjectName = NamedValues.value(subject.name());
                }
                d.words = spotted.words();
                d.lookedWhere = spotted.where() == null ? null : spotted.where().name();
                d.count = spotted.count();
            }
        }
        return d;
    }

    StakeoutFind toEntity(ParticipantRefCodec codec) {
        MethodObserver methodObserver = observer.forMethod("toEntity");
        methodObserver.arguments(s -> s
                .notNull(codec, "codec"))
                .throwWhenInvalid();
        methodObserver.state(s -> s.observable(this, "row")).observe(Level.WARN);
        // what cannot be read makes an invalid find, and its consumer decides
        Found found;
        if (kind != null) {
            // a visitor's subject the codec cannot resolve reads as null
            found = new Found.Visitor(codec.resolve(subjectDomain, subjectRank, subjectName),
                    Enums.named(InteractionKind.class, kind), count);
        } else {
            EntityRef subject = subjectDomain == null ? null : codec.resolve(subjectDomain, subjectRank, subjectName);
            LookedWhere where = Enums.named(LookedWhere.class, lookedWhere);
            // words alone never stand in for a stored name or place that cannot be read: saving would erase it
            boolean unreadable = subjectDomain != null && subject == null || lookedWhere != null && where == null;
            found = unreadable ? null : new Found.Spotted(subject, words, where, count);
        }
        return new StakeoutFind(
                NamedValues.read(StakeoutFindId.class, id),
                NamedValues.read(StakeoutId.class, stakeoutId),
                found);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(StakeoutFindId.class, id) != null, "id")
                .isTrue(NamedValues.read(StakeoutId.class, stakeoutId) != null, "stakeoutId")
                .isTrue(visitorOrSpotted(), "visitorOrSpotted")
                .whenNotNull(subjectDomain, s -> s
                        .notBlank(subjectDomain, "subjectDomain")
                        .maxLength(subjectDomain, 64, "subjectDomain"))
                .whenNotNull(subjectRank, s -> s
                        .notBlank(subjectRank, "subjectRank")
                        .maxLength(subjectRank, 32, "subjectRank"))
                .whenNotNull(subjectName, s -> s
                        .notBlank(subjectName, "subjectName")
                        .maxLength(subjectName, 128, "subjectName"))
                .whenNotNull(kind, k -> k
                        .notBlank(kind, "kind")
                        .maxLength(kind, 32, "kind")
                        .enumValue(kind, InteractionKind.class, "kind"))
                .atLeastOrNull(count, 1, "count")
                .whenNotNull(words, w -> w
                        .notBlank(words, "words")
                        .maxLength(words, Found.Spotted.MAX_WORDS_LENGTH, "words"))
                .whenNotNull(lookedWhere, l -> l
                        .notBlank(lookedWhere, "lookedWhere")
                        .maxLength(lookedWhere, 16, "lookedWhere")
                        .enumValue(lookedWhere, LookedWhere.class, "lookedWhere"));
    }

    /**
     * The table's {@code stakeout_find_visitor_or_spotted}: a visitor has a kind, a count and a whole subject, and
     * neither words nor a place; something spotted has no kind, and a whole subject or words alone.
     */
    private boolean visitorOrSpotted() {
        boolean named = subjectDomain != null && subjectRank != null && subjectName != null;
        if (kind != null) {
            return named && count != null && words == null && lookedWhere == null;
        }
        boolean unnamed = subjectDomain == null && subjectRank == null && subjectName == null;
        return named || unnamed && words != null;
    }
}
