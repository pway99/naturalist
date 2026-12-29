package com.naturalist.vertebrates.reptile;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.TestVertebratesIdentifiers;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link ReptileRepository.BirthRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface ReptileBirthRepositoryTest extends EntityRepositoryTest<ReptileBirthId, ReptileBirth> {

    @Override
    ReptileRepository.BirthRepository repository();

    @Override
    default TestEntitySource<ReptileBirthId, ReptileBirth> source() {
        return db.getNamed(ReptileBirthTestEntitySource.class);
    }

    @Override
    default ReptileBirthId notFoundName() {
        return ReptileBirthId.create();
    }

    /** Two facts of the seed data, whichever its first two are. */
    @Override
    default List<ReptileBirthId> knownEntityNames() {
        return source().entityStream()
                .map(ReptileBirth::id)
                .limit(2)
                .toList();
    }

    /** For an order, which has no fact of its own in the seed data, so one fact per rank holds. */
    @Override
    default ReptileBirth newEntity() {
        return new ReptileBirth(ReptileBirthId.create(), TestVertebratesIdentifiers.VertebrateOrders.Testudines.name, BirthMode.EGGS);
    }

    @Override
    default ReptileBirth ghostEntity() {
        return newEntity();
    }

    @Override
    default ReptileBirth modifiedEntity(ReptileBirth original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new ReptileBirth(original.id(), TestVertebratesIdentifiers.VertebrateOrders.Squamata.name, BirthMode.LIVE_YOUNG);
    }

    @Test
    default void getBySubjects_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySubjects(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subjects");
    }

    @Test
    default void getBySubjects_known_leavesOutARankWithNoFact() {
        List<ReptileBirth> two = source().entityStream()
                .limit(2)
                .toList();

        List<ReptileBirth> result = repository().getBySubjects(Set.of(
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
                .map(ReptileBirth::subject)
                .filter(VertebrateSpeciesName.class::isInstance)
                .findFirst()
                .orElseThrow()
                .value();

        assertThat(repository().getBySubjects(Set.of(VertebrateGenusName.of(slug)))).isEmpty();
    }
}
