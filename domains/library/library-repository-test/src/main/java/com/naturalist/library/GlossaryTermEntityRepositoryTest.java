package com.naturalist.library;

import com.naturalist.RandomValue;
import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.NamedValues;
import com.naturalist.observability.Observer;

import java.util.List;
import java.util.Locale;

interface GlossaryTermEntityRepositoryTest
        extends EntityRepositoryTest<GlossaryTermName, GlossaryTerm> {

    Observer observer = Observer.forClass(GlossaryTermEntityRepositoryTest.class);

    @Override
    GlossaryTermRepository repository();

    @Override
    default TestEntitySource<GlossaryTermName, GlossaryTerm> source() {
        return db.getNamed(GlossaryTermTestEntitySource.class);
    }

    @Override
    default GlossaryTermName notFoundName() {
        return TestLibraryIdentifiers.GlossaryTerms.NotFound.name;
    }

    @Override
    default List<GlossaryTermName> knownEntityNames() {
        return List.of(
                TestLibraryIdentifiers.GlossaryTerms.Conspicuous,
                TestLibraryIdentifiers.GlossaryTerms.Diagnostic
        );
    }

    @Override
    default GlossaryTerm newEntity() {
        // a random string is already lowercase and dashed, so it is its own slug (nameIsSlugOfTerm)
        String slug = RandomValue.string();
        return new GlossaryTerm(
                GlossaryTermName.of(slug),
                slug,
                RandomValue.string(),
                RandomValue.string());
    }

    @Override
    default GlossaryTerm ghostEntity() {
        String slug = RandomValue.string();
        return new GlossaryTerm(
                GlossaryTermName.of(slug),
                slug,
                RandomValue.string(),
                RandomValue.string());
    }

    @Override
    default GlossaryTerm modifiedEntity(GlossaryTerm original) {
        observer.arguments("modifiedEntity", i -> i
                .namedEntity(original, "original"))
                .throwWhenInvalid();
        return new GlossaryTerm(
                original.name(),
                // a different term with the same slug, since the name is immutable (nameIsSlugOfTerm)
                NamedValues.value(original.name()).replace('-', ' ').toUpperCase(Locale.ROOT),
                RandomValue.string(),
                RandomValue.string());
    }
}
