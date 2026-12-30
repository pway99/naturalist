package com.naturalist.vertebrates;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.LinealRank;

import java.util.Set;
import java.util.function.Consumer;

/**
 * One row of {@code vertebrate_activity}: when a rank is active. The subject is a rank discriminator and a slug, with no foreign key since it spans four
 * rank tables; at most one row per subject (a UNIQUE pair, which {@link DboSchema} has no way to declare). Its times are rows of {@code vertebrate_activity_time}.
 */
@DboSchema(table = "vertebrate_activity", primaryKey = "id", entity = VertebrateActivity.class)
final class VertebrateActivityDbo implements Dbo {
    String id;            // the VertebrateActivityId's UUID as text
    String subjectRank;   // ORDER|FAMILY|GENUS|SPECIES
    String subject;       // rank-name slug

    private static final Observer observer = Observer.forClass(VertebrateActivityDbo.class);

    static VertebrateActivityDbo from(VertebrateActivity fact) {
        observer.arguments("from", i -> i
                .namedEntity(fact, "fact"))
                .throwWhenInvalid();
        VertebrateActivityDbo row = new VertebrateActivityDbo();
        row.id = NamedValues.value(fact.id()).toString();
        row.subjectRank = fact.subject().rank().name();
        row.subject = fact.subject().value();
        return row;
    }

    VertebrateActivity toEntity(Set<ActivityTime> times) {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new VertebrateActivity(
                NamedValues.read(VertebrateActivityId.class, id),
                VertebrateRankName.read(subjectRank, subject),
                times);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(VertebrateActivityId.class, id) != null, "id")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 16, "subjectRank")
                .enumValue(subjectRank, LinealRank.class, "subjectRank")
                .isTrue(VertebrateRankName.isVertebrateRank(Enums.named(LinealRank.class, subjectRank)), "isVertebrateRank")
                .kebabFormat(subject, "subject")
                .maxLength(subject, 64, "subject");
    }
}
