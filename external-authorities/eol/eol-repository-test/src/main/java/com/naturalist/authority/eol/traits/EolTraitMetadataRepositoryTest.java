package com.naturalist.authority.eol.traits;

import com.naturalist.data.EntityRepositoryTest;
import com.naturalist.data.TestEntitySource;
import com.naturalist.observability.Observer;

import java.util.List;

/**
 * Behavioral contract for {@link EolTraitRepository.MetadataRepository}.
 * <p>
 * Inherits the {@link EntityRepositoryTest} cases (ADR-002).
 */
interface EolTraitMetadataRepositoryTest extends EntityRepositoryTest<EolMetadataName, EolTraitMetadata> {

    Observer observer = Observer.forClass(EolTraitMetadataRepositoryTest.class);

    EolTermUri REFERENCE = EolTermUri.of("http://eol.org/schema/reference/referenceID");

    @Override
    EolTraitRepository.MetadataRepository repository();

    @Override
    default TestEntitySource<EolMetadataName, EolTraitMetadata> source() {
        return db.getNamed(EolTraitMetadataTestEntitySource.class);
    }

    @Override
    default EolMetadataName notFoundName() {
        return TestEolTraitIdentifiers.Metadata.NotFound.name;
    }

    @Override
    default List<EolMetadataName> knownEntityNames() {
        return List.of(
                TestEolTraitIdentifiers.Metadata.ApisDistributionReference.name,
                TestEolTraitIdentifiers.Metadata.ApisDistributionSecondReference.name);
    }

    @Override
    default EolTraitMetadata newEntity() {
        return new EolTraitMetadata(EolMetadataName.of("reference-900000001"), REFERENCE,
                EolTraitValue.Literal.of("Test reference, not EOL data. \"Quoted\", with commas\nand a newline."));
    }

    @Override
    default EolTraitMetadata ghostEntity() {
        return new EolTraitMetadata(EolMetadataName.of("reference-900000002"), REFERENCE,
                EolTraitValue.Literal.of("Ghost reference"));
    }

    @Override
    default EolTraitMetadata modifiedEntity(EolTraitMetadata original) {
        observer.arguments("modifiedEntity", i -> i.namedEntity(original, "original"))
                .throwWhenInvalid();
        return new EolTraitMetadata(original.name(), original.predicate(),
                EolTraitValue.Literal.of("Modified reference text"));
    }
}
