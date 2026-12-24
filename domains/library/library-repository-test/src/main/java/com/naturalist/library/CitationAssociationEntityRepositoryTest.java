package com.naturalist.library;

import com.naturalist.RandomValue;
import com.naturalist.authority.CitationName;
import com.naturalist.catalog.EntityRef;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.EntityName;
import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.InvariantViolationException;
import com.naturalist.exception.UniqueConstraintException;
import com.naturalist.insects.InsectGenusName;
import com.naturalist.insects.InsectOrderName;
import com.naturalist.insects.InsectSpeciesName;
import com.naturalist.insects.InsectsDomain;
import com.naturalist.observability.Observer;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

interface CitationAssociationEntityRepositoryTest
        extends EntityRepositoryTest<CitationAssociationId, CitationAssociation> {

    Observer observer = Observer.forClass(CitationAssociationEntityRepositoryTest.class);

    @Override
    CitationAssociationRepository repository();

    @Override
    default TestEntitySource<CitationAssociationId, CitationAssociation> source() {
        return db.getNamed(CitationAssociationTestEntitySource.class);
    }

    @Override
    default CitationAssociationId notFoundName() {
        return TestLibraryIdentifiers.Citations.Associations.NotFound.id;
    }

    @Override
    default List<CitationAssociationId> knownEntityNames() {
        return List.of(
                TestLibraryIdentifiers.Citations.Associations.EolLepidopteraOnLepidoptera,
                TestLibraryIdentifiers.Citations.Associations.EolSwallowtailOnBattusPhilenor);
    }

    @Override
    default CitationAssociation newEntity() {
        return new CitationAssociation(
                CitationAssociationId.create(),
                TestLibraryIdentifiers.Citations.EolGreenLacewing,
                new EntityRef(new InsectsDomain(), InsectOrderName.of("neuroptera")),
                RandomValue.string());
    }

    @Override
    default CitationAssociation ghostEntity() {
        return new CitationAssociation(
                CitationAssociationId.create(),
                TestLibraryIdentifiers.Citations.EolGreenLacewing,
                new EntityRef(new InsectsDomain(), InsectOrderName.of("neuroptera")),
                null);
    }

    @Override
    default CitationAssociation modifiedEntity(CitationAssociation original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return original.withNote(RandomValue.string());
    }

    // =========================================================================
    // getByCitationName
    // =========================================================================

    @Test
    default void getByCitationName_rejectsNull() {
        assertThatThrownBy(() -> repository().getByCitationName(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("citationName");
    }

    @Test
    default void getByCitationName_unknownName_returnsEmpty() {
        assertThat(repository().getByCitationName(
                TestLibraryIdentifiers.Citations.NotFound.name))
                .isEmpty();
    }

    @Test
    default void getByCitationName_knownName_returnsAssociations() {
        List<CitationAssociation> result = repository().getByCitationName(
                CitationName.of("eol-battus-philenor-130502"));

        assertThat(result).hasSize(1);
    }

    // =========================================================================
    // one association per citation and subject
    // =========================================================================

    @Test
    default void save_aCitationAlreadyOnItsSubject_keepsTheOneAssociation() {
        CitationAssociation existing = repository().getByName(
                TestLibraryIdentifiers.Citations.Associations.EolLepidopteraOnLepidoptera).orElseThrow();
        CitationAssociation again = new CitationAssociation(
                CitationAssociationId.create(), existing.citationName(), existing.subject(), "attributed again");

        CitationAssociation saved = repository().save(again);

        assertThat(saved.id()).isEqualTo(existing.id());
        assertThat(repository().getBySubject(existing.subject()))
                .filteredOn(a -> a.citationName().equals(existing.citationName()))
                .hasSize(1);
    }

    @Test
    default void insert_aCitationAlreadyOnItsSubject_isRefused() {
        CitationAssociation existing = repository().getByName(
                TestLibraryIdentifiers.Citations.Associations.EolLepidopteraOnLepidoptera).orElseThrow();
        CitationAssociation again = new CitationAssociation(
                CitationAssociationId.create(), existing.citationName(), existing.subject(), null);

        assertThatThrownBy(() -> repository().insert(again))
                .isInstanceOf(UniqueConstraintException.class);
    }

    @Test
    default void save_oneCitationOnTwoRanksOfOneName_keepsBothAssociations() {
        CitationAssociation order = onUnobtainium(InsectOrderName.of("unobtainium"));
        CitationAssociation genus = onUnobtainium(InsectGenusName.of("unobtainium"));

        repository().save(order);
        repository().save(genus);

        assertThat(repository().getBySubject(order.subject())).containsExactly(order);
        assertThat(repository().getBySubject(genus.subject())).containsExactly(genus);
    }

    @Test
    default void insert_oneCitationOnTwoRanksOfOneName_isAccepted() {
        CitationAssociation order = onUnobtainium(InsectOrderName.of("unobtainium"));
        CitationAssociation genus = onUnobtainium(InsectGenusName.of("unobtainium"));

        repository().insert(order);
        repository().insert(genus);

        assertThat(repository().getBySubjects(Set.of(order.subject(), genus.subject())))
                .containsExactlyInAnyOrder(order, genus);
    }

    private static CitationAssociation onUnobtainium(EntityName rank) {
        return new CitationAssociation(CitationAssociationId.create(),
                TestLibraryIdentifiers.Citations.EolGreenLacewing, new EntityRef(new InsectsDomain(), rank), null);
    }

    // =========================================================================
    // getBySubject
    // =========================================================================

    @Test
    default void getBySubject_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySubject(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subject");
    }

    @Test
    default void getBySubject_unknownSubject_returnsEmpty() {
        EntityRef unknown = new EntityRef(
                new InsectsDomain(), InsectOrderName.of("zygentoma"));
        assertThat(repository().getBySubject(unknown)).isEmpty();
    }

    @Test
    default void getBySubject_knownSubject_returnsAssociations() {
        EntityRef lepidoptera = new EntityRef(
                new InsectsDomain(), InsectOrderName.of("lepidoptera"));

        List<CitationAssociation> result = repository().getBySubject(lepidoptera);

        assertThat(result).hasSize(1);
        assertThat(NamedValues.value(result.getFirst().citationName()))
                .isEqualTo("eol-lepidoptera-747");
    }

    // =========================================================================
    // getBySubjects
    // =========================================================================

    @Test
    default void getBySubjects_rejectsNull() {
        assertThatThrownBy(() -> repository().getBySubjects(null))
                .isInstanceOf(InvariantViolationException.class)
                .hasMessageContaining("subjects");
    }

    @Test
    default void getBySubjects_noneKnown_returnsEmpty() {
        EntityRef unknown = new EntityRef(
                new InsectsDomain(), InsectOrderName.of("zygentoma"));

        assertThat(repository().getBySubjects(Set.of(unknown))).isEmpty();
    }

    @Test
    default void getBySubjects_partialMatch_returnsOnlyKnownSubjects() {
        EntityRef lepidoptera = new EntityRef(
                new InsectsDomain(), InsectOrderName.of("lepidoptera"));
        EntityRef battusPhilenor = new EntityRef(
                new InsectsDomain(), InsectSpeciesName.of("battus-philenor"));
        EntityRef unknown = new EntityRef(
                new InsectsDomain(), InsectOrderName.of("zygentoma"));

        List<CitationAssociation> result = repository().getBySubjects(
                Set.of(lepidoptera, battusPhilenor, unknown));

        assertThat(result).hasSize(2);
        assertThat(result).extracting(CitationAssociation::subject)
                .containsExactlyInAnyOrder(lepidoptera, battusPhilenor);
    }
}
