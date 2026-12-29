package com.naturalist.vertebrates.bird;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.function.Consumer;

/**
 * One row of {@code bird_nesting}: how a rank of birds nests. The subject is a rank discriminator and a slug, with no foreign key since it spans four
 * rank tables; at most one row per subject (a UNIQUE pair, which {@link DboSchema} has no way to declare).
 */
@DboSchema(table = "bird_nesting", primaryKey = "id", entity = BirdNesting.class)
final class BirdNestingDbo implements Dbo {
    String id;            // the BirdNestingId's UUID as text
    String subjectRank;   // ORDER|FAMILY|GENUS|SPECIES
    String subject;       // rank-name slug
    String nest;   // nullable
    String chicks;   // nullable

    private static final Observer observer = Observer.forClass(BirdNestingDbo.class);

    static BirdNestingDbo from(BirdNesting fact) {
        observer.arguments("from", i -> i
                .namedEntity(fact, "fact"))
                .throwWhenInvalid();
        BirdNestingDbo row = new BirdNestingDbo();
        row.id = NamedValues.value(fact.id()).toString();
        row.subjectRank = fact.subject().rank().name();
        row.subject = fact.subject().value();
        row.nest = fact.nest() == null ? null : fact.nest().name();
        row.chicks = fact.chicks() == null ? null : fact.chicks().name();
        return row;
    }

    BirdNesting toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new BirdNesting(
                NamedValues.read(BirdNestingId.class, id),
                VertebrateRankName.read(subjectRank, subject),
                Enums.named(NestType.class, nest),
                Enums.named(ChickDevelopment.class, chicks));
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(BirdNestingId.class, id) != null, "id")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 16, "subjectRank")
                .enumValue(subjectRank, LinealRank.class, "subjectRank")
                .isTrue(VertebrateRankName.isVertebrateRank(Enums.named(LinealRank.class, subjectRank)), "isVertebrateRank")
                .kebabFormat(subject, "subject")
                .maxLength(subject, 64, "subject")
                .whenNotNull(nest, w -> w
                        .enumValue(nest, NestType.class, "nest"))
                .whenNotNull(chicks, w -> w
                        .enumValue(chicks, ChickDevelopment.class, "chicks"));
    }
}
