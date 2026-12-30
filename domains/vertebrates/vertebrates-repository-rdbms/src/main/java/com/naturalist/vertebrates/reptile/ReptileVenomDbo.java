package com.naturalist.vertebrates.reptile;

import com.naturalist.ddd.Enums;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Constraints;
import com.naturalist.observability.Level;
import com.naturalist.observability.Observer;
import com.naturalist.persistence.Dbo;
import com.naturalist.persistence.DboSchema;
import com.naturalist.taxonomy.LinealRank;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateRankName;

import java.util.function.Consumer;

/**
 * One row of {@code reptile_venom}: whether a rank of reptiles is venomous. The subject is a rank discriminator and a slug, with no foreign key since it spans four
 * rank tables; at most one row per subject (a UNIQUE pair, which {@link DboSchema} has no way to declare).
 */
@DboSchema(table = "reptile_venom", primaryKey = "id", entity = ReptileVenom.class)
final class ReptileVenomDbo implements Dbo {
    String id;            // the ReptileVenomId's UUID as text
    String subjectRank;   // ORDER|FAMILY|GENUS|SPECIES
    String subject;       // rank-name slug
    String status;
    String advice;   // nullable

    private static final Observer observer = Observer.forClass(ReptileVenomDbo.class);

    static ReptileVenomDbo from(ReptileVenom fact) {
        observer.arguments("from", i -> i
                .namedEntity(fact, "fact"))
                .throwWhenInvalid();
        ReptileVenomDbo row = new ReptileVenomDbo();
        row.id = NamedValues.value(fact.id()).toString();
        row.subjectRank = fact.subject().rank().name();
        row.subject = fact.subject().value();
        row.status = fact.status().name();
        row.advice = fact.advice();
        return row;
    }

    ReptileVenom toEntity() {
        observer.state("toEntity", s -> s.observable(this, "row")).observe(Level.WARN);
        return new ReptileVenom(
                NamedValues.read(ReptileVenomId.class, id),
                VertebrateRankName.read(subjectRank, subject),
                Enums.named(VenomStatus.class, status),
                advice);
    }

    @Override
    public Consumer<? extends Constraints> invariants() {
        return c -> c
                .isTrue(NamedValues.read(ReptileVenomId.class, id) != null, "id")
                .notBlank(subjectRank, "subjectRank")
                .maxLength(subjectRank, 16, "subjectRank")
                .enumValue(subjectRank, LinealRank.class, "subjectRank")
                .isTrue(VertebrateRankName.isVertebrateRank(Enums.named(LinealRank.class, subjectRank)), "isVertebrateRank")
                .kebabFormat(subject, "subject")
                .maxLength(subject, 64, "subject")
                .notBlank(status, "status")
                .enumValue(status, VenomStatus.class, "status")
                .maxLength(advice, ReptileVenom.MAX_ADVICE_LENGTH, "advice");
    }
}
