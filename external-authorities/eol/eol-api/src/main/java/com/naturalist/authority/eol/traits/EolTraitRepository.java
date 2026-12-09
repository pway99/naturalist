package com.naturalist.authority.eol.traits;

import com.naturalist.data.EntityRepository;

import java.util.Optional;

class EolTraitRepository {

    protected interface TraitRepository extends EntityRepository<EolTraitName, EolTrait> {
    }

    protected interface MetadataRepository extends EntityRepository<EolMetadataName, EolTraitMetadata> {
    }

    protected interface TermRepository extends EntityRepository<EolTermName, EolTerm> {
    }

    protected interface ResourceRepository extends EntityRepository<EolResourceName, EolResource> {
    }

    protected interface InheritedTraitRepository extends EntityRepository<EolInheritedTraitName, EolInheritedTrait> {
    }

    protected interface ReleaseRepository extends EntityRepository<EolTraitReleaseName, EolTraitRelease> {

        /** The release with the latest {@code importedAt}; empty when none is imported. */
        Optional<EolTraitRelease> getCurrent();
    }
}
