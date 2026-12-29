package com.naturalist.authority.eol.traits;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Set;

/**
 * Behavioral contract for {@link EolTraitRepository.TermRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002). A term's name is its URI's hash, so a written term
 * keeps its URI and changes only its label, kind and parents.
 */
interface EolTermRepositoryTest extends EntityRepositoryTest<EolTermName, EolTerm> {

    Observer observer = Observer.forClass(EolTermRepositoryTest.class);

    @Override
    EolTraitRepository.TermRepository repository();

    @Override
    default TestEntitySource<EolTermName, EolTerm> source() {
        return db.getNamed(EolTermTestEntitySource.class);
    }

    @Override
    default EolTermName notFoundName() {
        return TestEolTraitIdentifiers.Terms.NotFound.name;
    }

    @Override
    default List<EolTermName> knownEntityNames() {
        return List.of(
                TestEolTraitIdentifiers.Terms.Habitat.name,
                TestEolTraitIdentifiers.Terms.FirstAppearance.name);
    }

    @Override
    default EolTerm newEntity() {
        return term(EolTermUri.of("http://example.org/terms/test-term-new"));
    }

    @Override
    default EolTerm ghostEntity() {
        return term(EolTermUri.of("http://example.org/terms/test-term-ghost"));
    }

    private static EolTerm term(EolTermUri uri) {
        return new EolTerm(EolTermName.forUri(uri), uri, "test term", EolTerm.Kind.VALUE,
                Set.of(TestEolTraitIdentifiers.Terms.Habitat.uri));
    }

    @Override
    default EolTerm modifiedEntity(EolTerm original) {
        observer.arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolTerm(original.name(), original.uri(), original.label() + " modified", EolTerm.Kind.METADATA,
                Set.of(TestEolTraitIdentifiers.Terms.FirstAppearance.uri));
    }
}
