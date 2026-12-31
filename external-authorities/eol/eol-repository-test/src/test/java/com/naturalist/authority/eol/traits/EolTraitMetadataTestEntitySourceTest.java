package com.naturalist.authority.eol.traits;

import com.naturalist.data.TestEntitySourceTest;

class EolTraitMetadataTestEntitySourceTest extends TestEntitySourceTest<EolMetadataName, EolTraitMetadata, EolTraitMetadataTestEntitySource> {

    /** The seed's 53 metadata records. */
    @Override
    protected int minimumEntities() {
        return 53;
    }
}
