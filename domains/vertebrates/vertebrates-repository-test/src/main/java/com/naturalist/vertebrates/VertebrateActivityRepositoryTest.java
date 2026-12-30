package com.naturalist.vertebrates;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link VertebrateRepository.ActivityRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface VertebrateActivityRepositoryTest extends EntityRepositoryTest<VertebrateActivityId, VertebrateActivity> {

    @Override
    VertebrateRepository.ActivityRepository repository();

    @Override
    default TestEntitySource<VertebrateActivityId, VertebrateActivity> source() {
        return db.getNamed(VertebrateActivityTestEntitySource.class);
    }

    @Override
    default VertebrateActivityId notFoundName() {
        return VertebrateActivityId.create();
    }

    /** Two facts of the seed data, whichever its first two are. */
    @Override
    default List<VertebrateActivityId> knownEntityNames() {
        return source().entityStream()
                .map(VertebrateActivity::id)
                .limit(2)
                .toList();
    }

    /** For an order, which has no fact of its own in the seed data, so one fact per rank holds. */
    @Override
    default VertebrateActivity newEntity() {
        return new VertebrateActivity(VertebrateActivityId.create(), TestVertebratesIdentifiers.VertebrateOrders.Testudines.name, Set.of(ActivityTime.DAY));
    }

    @Override
    default VertebrateActivity ghostEntity() {
        return newEntity();
    }

    @Override
    default VertebrateActivity modifiedEntity(VertebrateActivity original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new VertebrateActivity(original.id(), TestVertebratesIdentifiers.VertebrateOrders.Piciformes.name, Set.of(ActivityTime.NIGHT, ActivityTime.TWILIGHT));
    }

    @Test
    default void getBySubjects_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySubjects(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subjects");
    }

    @Test
    default void getBySubjects_known_leavesOutARankWithNoFact() {
        List<VertebrateActivity> two = source().entityStream()
                .limit(2)
                .toList();

        List<VertebrateActivity> result = repository().getBySubjects(Set.of(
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
                .map(VertebrateActivity::subject)
                .filter(VertebrateSpeciesName.class::isInstance)
                .findFirst()
                .orElseThrow()
                .value();

        assertThat(repository().getBySubjects(Set.of(VertebrateGenusName.of(slug)))).isEmpty();
    }
}
