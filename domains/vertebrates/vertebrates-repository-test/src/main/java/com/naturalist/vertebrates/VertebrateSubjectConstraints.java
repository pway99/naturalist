package com.naturalist.vertebrates;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.UniqueConstraint;

import java.util.List;
import java.util.function.Function;

/**
 * The two rules every {@link VertebrateFact} source holds, as the tables hold them: its subject is a catalogued rank,
 * and a rank has one fact of each kind.
 */
public final class VertebrateSubjectConstraints {

    private VertebrateSubjectConstraints() {
    }

    public static <F extends VertebrateFact<?>> List<ForeignKeyConstraint<F, ?>> foreignKeys() {
        return List.of(
                ForeignKeyConstraint.of(
                        "subject (order)",
                        fact -> fact.subject() instanceof VertebrateOrderName order ? order : null,
                        VertebrateOrderTestEntitySource.class),
                ForeignKeyConstraint.of(
                        "subject (family)",
                        fact -> fact.subject() instanceof VertebrateFamilyName family ? family : null,
                        VertebrateFamilyTestEntitySource.class),
                ForeignKeyConstraint.of(
                        "subject (genus)",
                        fact -> fact.subject() instanceof VertebrateGenusName genus ? genus : null,
                        VertebrateGenusTestEntitySource.class),
                ForeignKeyConstraint.of(
                        "subject (species)",
                        fact -> fact.subject() instanceof VertebrateSpeciesName species ? species : null,
                        VertebrateSpeciesTestEntitySource.class));
    }

    public static <F extends VertebrateFact<?>> List<UniqueConstraint<F>> oneFactPerSubject() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "subject";
            }

            @Override
            public Function<F, ?> valueFunction() {
                return VertebrateFact::subject;
            }
        });
    }
}
