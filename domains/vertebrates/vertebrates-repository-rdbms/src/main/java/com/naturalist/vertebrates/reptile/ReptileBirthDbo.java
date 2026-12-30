package com.naturalist.vertebrates.reptile;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.function.Consumer;

/**
 * One row of {@code reptile_birth}: whether a rank of reptiles lays eggs or bears live young. The subject is a rank discriminator and a slug, with no foreign key since it spans four
 * rank tables; at most one row per subject (a UNIQUE pair, which {@link DboSchema} has no way to declare).
 */
@DboSchema(table = "reptile_birth", primaryKey = "id", entity = ReptileBirth.class)
final class ReptileBirthDbo implements Dbo {
    String id;            // the ReptileBirthId's UUID as text
    String subjectRank;   // ORDER|FAMILY|GENUS|SPECIES
    String subject;       // rank-name slug
    String mode;

    private static final Observer observer = Observer.forClass(ReptileBirthDbo.class);

    static ReptileBirthDbo from(ReptileBirth fact) {
        observer.arguments("from", i -> i
                .namedEntity(fact, "fact"))
                .throwWhenInvalid();
        ReptileBirthDbo row = new ReptileBirthDbo();
        row.id = NamedValues.value(fact.id()).toString();
        row.subjectRank = fact.subject().rank().name();
        row.subject = fact.subject().value();
        row.mode = fact.mode().name();
        return row;
    }

    ReptileBirth toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ReptileBirth(
                NamedValues.read(ReptileBirthId.class, id),
                VertebrateRankName.read(subjectRank, subject),
                Enums.named(BirthMode.class, mode));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(ReptileBirthId.class, id) != null, "id")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 16, "subjectRank")
                .enumValue(subjectRank, LinealRank.class, "subjectRank")
                .isTrue(VertebrateRankName.isVertebrateRank(Enums.named(LinealRank.class, subjectRank)), "isVertebrateRank")
                .kebabFormat(subject, "subject")
                .maxLength(subject, 64, "subject")
                .notBlank(mode, "mode")
                .enumValue(mode, BirthMode.class, "mode");
    }
}
