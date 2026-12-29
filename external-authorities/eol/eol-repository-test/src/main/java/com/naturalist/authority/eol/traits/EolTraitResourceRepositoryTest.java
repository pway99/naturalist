package com.naturalist.authority.eol.traits;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.ddd.WebAddress;
import com.naturalist.observability.Observer;

import java.util.List;

/**
 * Behavioral contract for {@link EolTraitRepository.ResourceRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 */
interface EolTraitResourceRepositoryTest extends EntityRepositoryTest<EolResourceName, EolResource> {

    Observer observer = Observer.forClass(EolTraitResourceRepositoryTest.class);

    @Override
    EolTraitRepository.ResourceRepository repository();

    @Override
    default TestEntitySource<EolResourceName, EolResource> source() {
        return db.getNamed(EolTraitResourceTestEntitySource.class);
    }

    @Override
    default EolResourceName notFoundName() {
        return TestEolTraitIdentifiers.Resources.NotFound.name;
    }

    @Override
    default List<EolResourceName> knownEntityNames() {
        return List.of(
                TestEolTraitIdentifiers.Resources.PaleobiologyDatabase.name,
                TestEolTraitIdentifiers.Resources.GlobalBioticInteractions.name);
    }

    @Override
    default EolResource newEntity() {
        return resource(900001);
    }

    @Override
    default EolResource ghostEntity() {
        return resource(900002);
    }

    private static EolResource resource(Integer resourceId) {
        return new EolResource(EolResourceName.forResourceId(resourceId), resourceId, "Test resource, not EOL data",
                "Test partner", WebAddress.of("https://example.org"), "A test resource.", 1, "1",
                EolLicence.CC0_1_0, EolLicence.Origin.CURATED);
    }

    @Override
    default EolResource modifiedEntity(EolResource original) {
        observer.arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolResource(original.name(), original.resourceId(), original.title() + " modified",
                "Modified partner", WebAddress.of("https://example.org/modified"), "Modified description.", 999,
                "99999999", EolLicence.of("cc-by-sa-4.0"), EolLicence.Origin.CURATED);
    }
}
