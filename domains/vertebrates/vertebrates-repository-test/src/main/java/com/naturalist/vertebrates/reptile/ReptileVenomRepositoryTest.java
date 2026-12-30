package com.naturalist.vertebrates.reptile;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.TestVertebratesIdentifiers;
import com.naturalist.vertebrates.VertebrateGenusName;
import com.naturalist.vertebrates.VertebrateSpeciesName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every {@link ReptileRepository.VenomRepository} does, in memory or on Postgres, besides the {@link EntityRepositoryTest} cases. */
interface ReptileVenomRepositoryTest extends EntityRepositoryTest<ReptileVenomId, ReptileVenom> {

    @Override
    ReptileRepository.VenomRepository repository();

    @Override
    default TestEntitySource<ReptileVenomId, ReptileVenom> source() {
        return db.getNamed(ReptileVenomTestEntitySource.class);
    }

    @Override
    default ReptileVenomId notFoundName() {
        return ReptileVenomId.create();
    }

    /** Two facts of the seed data, whichever its first two are. */
    @Override
    default List<ReptileVenomId> knownEntityNames() {
        return source().entityStream()
                .map(ReptileVenom::id)
                .limit(2)
                .toList();
    }

    /** For an order, which has no fact of its own in the seed data, so one fact per rank holds. */
    @Override
    default ReptileVenom newEntity() {
        return new ReptileVenom(ReptileVenomId.create(), TestVertebratesIdentifiers.VertebrateOrders.Testudines.name, VenomStatus.NOT_VENOMOUS, null);
    }

    @Override
    default ReptileVenom ghostEntity() {
        return newEntity();
    }

    @Override
    default ReptileVenom modifiedEntity(ReptileVenom original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new ReptileVenom(original.id(), TestVertebratesIdentifiers.VertebrateOrders.Squamata.name, VenomStatus.DANGEROUS, "advice " + RandomValue.string());
    }

    @Test
    default void getBySubjects_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySubjects(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subjects");
    }

    @Test
    default void getBySubjects_known_leavesOutARankWithNoFact() {
        List<ReptileVenom> two = source().entityStream()
                .limit(2)
                .toList();

        List<ReptileVenom> result = repository().getBySubjects(Set.of(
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
                .map(ReptileVenom::subject)
                .filter(VertebrateSpeciesName.class::isInstance)
                .findFirst()
                .orElseThrow()
                .value();

        assertThat(repository().getBySubjects(Set.of(VertebrateGenusName.of(slug)))).isEmpty();
    }
}
