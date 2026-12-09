package com.naturalist.authority.eol.traits;

import com.naturalist.ddd.NamedValues;
import com.naturalist.exception.ForeignKeyConstraintException;
import com.naturalist.persistence.test.RdbmsTestExtension;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The {@link EolTraitRepositoryTest} behavioral contract re-run against real Postgres, in schema {@code eol_traits}.
 * Requires the standing DB seeded with {@code --only eol}; each test rolls back.
 */
class EolTraitEntityRepositoryRdbmsIT implements EolTraitRepositoryTest {

    /** The person the contract's written record names as a contributor; not in the sample. */
    static final EolTermUri CONTRIBUTOR = EolTermUri.of("https://orcid.org/0000-0002-1825-0097");

    @RegisterExtension
    static RdbmsTestExtension rdbms = RdbmsTestExtension.shared();

    @Override
    public EolTraitRepository.TraitRepository repository() {
        return new EolTraitEntityRepositoryRdbms(rdbms.mapper(EolTraitMapper.class),
                rdbms.mapper(EolTraitTextMapper.class));
    }

    /**
     * The contract writes the record's association term to the in-memory source only; the database adapter refuses
     * a term it does not hold, so that term and the contributor's are written here too, inside the test's
     * rolled-back transaction.
     */
    @Override
    public EolTrait newEntity() {
        EolTrait entity = EolTraitRepositoryTest.super.newEntity();
        writeTermsOf(rdbms.mapper(EolTermMapper.class), EolTraitRepositoryTest.visitsFlowersOf(), person(CONTRIBUTOR));
        return entity;
    }

    /** The contract's modified record names a compiler the sample does not hold; it is written here too. */
    @Override
    public EolTrait modifiedEntity(EolTrait original) {
        writeTermsOf(rdbms.mapper(EolTermMapper.class), person(CONTRIBUTOR));
        return EolTraitRepositoryTest.super.modifiedEntity(original);
    }

    /** The repository never adds a term: a record naming one the table does not hold is refused, and nothing is written. */
    @Test
    void insert_unknownTerm_isAForeignKeyViolation() {
        EolTrait sample = repository().getByName(TestEolTraitIdentifiers.Traits.ApisDistribution.name).orElseThrow();
        EolTrait naming = new EolTrait(EolTraitName.fromTraitPk("R999-PK900000003"), sample.page(), sample.resource(),
                sample.predicate(), sample.value(), null, null, null, null, null, null, null, null, null,
                Set.of(TestEolTraitIdentifiers.Terms.NotFound.uri), Set.of(), Set.of(), List.of());

        assertThatThrownBy(() -> repository().insert(naming)).isInstanceOf(ForeignKeyConstraintException.class);
        assertThat(repository().getByName(naming.name())).isEmpty();
    }

    /** Every missing reference is checked before the refusal, so one refusal names them all. */
    @Test
    void insert_unknownTermAndResource_isRefusedNamingBoth() {
        EolTrait sample = repository().getByName(TestEolTraitIdentifiers.Traits.ApisDistribution.name).orElseThrow();
        EolTrait naming = new EolTrait(EolTraitName.fromTraitPk("R999-PK900000004"), sample.page(),
                TestEolTraitIdentifiers.Resources.NotFound.name, sample.predicate(), sample.value(), null, null, null,
                null, null, null, null, null, null, Set.of(TestEolTraitIdentifiers.Terms.NotFound.uri), Set.of(),
                Set.of(), List.of(TestEolTraitIdentifiers.Metadata.NotFound.name));

        assertThatThrownBy(() -> repository().insert(naming))
                .isInstanceOf(ForeignKeyConstraintException.class)
                .hasMessageContaining("term, resource, metadata")
                .hasMessageContaining(NamedValues.value(TestEolTraitIdentifiers.Terms.NotFound.uri))
                .hasMessageContaining(NamedValues.value(TestEolTraitIdentifiers.Resources.NotFound.name))
                .hasMessageContaining(NamedValues.value(TestEolTraitIdentifiers.Metadata.NotFound.name));
        assertThat(repository().getByName(naming.name())).isEmpty();
    }

    static EolTerm person(EolTermUri uri) {
        return new EolTerm(EolTermName.forUri(uri), uri, null, null, Set.of());
    }

    /** Writes those of {@code terms} the database does not hold yet, through {@code mapper}'s session. */
    static void writeTermsOf(EolTermMapper mapper, EolTerm... terms) {
        EolTermEntityRepositoryRdbms termRepository = new EolTermEntityRepositoryRdbms(mapper);
        Set<EolTermName> held = termRepository.getByEntityNameSet(Arrays.stream(terms).map(EolTerm::name)
                .collect(Collectors.toSet())).stream().map(EolTerm::name).collect(Collectors.toSet());
        Arrays.stream(terms).filter(term -> !held.contains(term.name())).forEach(termRepository::insert);
    }
}
