package com.naturalist.vertebrates;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link VertebrateRepository.DietRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface VertebrateDietRepositoryTest extends EntityRepositoryTest<VertebrateDietId, VertebrateDiet> {

    @Override
    VertebrateRepository.DietRepository repository();

    @Override
    default TestEntitySource<VertebrateDietId, VertebrateDiet> source() {
        return db.getNamed(VertebrateDietTestEntitySource.class);
    }

    @Override
    default VertebrateDietId notFoundName() {
        return VertebrateDietId.create();
    }

    /** Two facts of the seed data, whichever its first two are. */
    @Override
    default List<VertebrateDietId> knownEntityNames() {
        return source().entityStream()
                .map(VertebrateDiet::id)
                .limit(2)
                .toList();
    }

    /** For an order, which has no fact of its own in the seed data, so one fact per rank holds. */
    @Override
    default VertebrateDiet newEntity() {
        return new VertebrateDiet(VertebrateDietId.create(), TestVertebratesIdentifiers.VertebrateOrders.Testudines.name, Set.of(VertebrateFood.SEEDS));
    }

    @Override
    default VertebrateDiet ghostEntity() {
        return newEntity();
    }

    @Override
    default VertebrateDiet modifiedEntity(VertebrateDiet original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new VertebrateDiet(original.id(), TestVertebratesIdentifiers.VertebrateOrders.Piciformes.name, Set.of(VertebrateFood.FISH, VertebrateFood.EGGS));
    }

    @Test
    default void getBySubjects_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySubjects(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subjects");
    }

    @Test
    default void getBySubjects_known_leavesOutARankWithNoFact() {
        List<VertebrateDiet> two = source().entityStream()
                .limit(2)
                .toList();

        List<VertebrateDiet> result = repository().getBySubjects(Set.of(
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
                .map(VertebrateDiet::subject)
                .filter(VertebrateSpeciesName.class::isInstance)
                .findFirst()
                .orElseThrow()
                .value();

        assertThat(repository().getBySubjects(Set.of(VertebrateGenusName.of(slug)))).isEmpty();
    }
}
