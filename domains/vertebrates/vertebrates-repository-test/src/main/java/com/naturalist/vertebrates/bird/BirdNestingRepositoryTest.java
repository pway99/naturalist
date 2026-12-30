package com.naturalist.vertebrates.bird;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.TestVertebratesIdentifiers;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link BirdNestingRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface BirdNestingRepositoryTest extends EntityRepositoryTest<BirdNestingId, BirdNesting> {

    @Override
    BirdNestingRepository repository();

    @Override
    default TestEntitySource<BirdNestingId, BirdNesting> source() {
        return db.getNamed(BirdNestingTestEntitySource.class);
    }

    @Override
    default BirdNestingId notFoundName() {
        return BirdNestingId.create();
    }

    /** Two facts of the seed data, whichever its first two are. */
    @Override
    default List<BirdNestingId> knownEntityNames() {
        return source().entityStream()
                .map(BirdNesting::id)
                .limit(2)
                .toList();
    }

    /** For an order, which has no fact of its own in the seed data, so one fact per rank holds. */
    @Override
    default BirdNesting newEntity() {
        return new BirdNesting(BirdNestingId.create(), TestVertebratesIdentifiers.VertebrateOrders.Passeriformes.name, NestType.CUP, null);
    }

    @Override
    default BirdNesting ghostEntity() {
        return newEntity();
    }

    @Override
    default BirdNesting modifiedEntity(BirdNesting original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new BirdNesting(original.id(), TestVertebratesIdentifiers.VertebrateOrders.Piciformes.name, null, ChickDevelopment.HELPLESS);
    }

    @Test
    default void getBySubjects_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySubjects(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subjects");
    }

    @Test
    default void getBySubjects_known_leavesOutARankWithNoFact() {
        List<BirdNesting> two = source().entityStream()
                .limit(2)
                .toList();

        List<BirdNesting> result = repository().getBySubjects(Set.of(
                two.getFirst().subject(),
                two.getLast().subject(),
                TestVertebratesIdentifiers.Species.NotFound.name));

        assertThat(two).hasSize(2);
        assertEntityListEqualsInAnyOrder(result, two);
    }

    @Test
    default void getBySubjects_notFound() {
        assertThat(repository().getBySubjects(Set.of(TestVertebratesIdentifiers.Species.NotFound.name))).isEmpty();
    }

    /** A slug at another rank is another subject: a genus never answers with a species' fact. */
    @Test
    default void getBySubjects_tellsRanksApart() {
        String slug = source().entityStream()
                .map(BirdNesting::subject)
                .filter(VertebrateSpeciesName.class::isInstance)
                .findFirst()
                .orElseThrow()
                .value();

        assertThat(repository().getBySubjects(Set.of(VertebrateGenusName.of(slug)))).isEmpty();
    }
}
