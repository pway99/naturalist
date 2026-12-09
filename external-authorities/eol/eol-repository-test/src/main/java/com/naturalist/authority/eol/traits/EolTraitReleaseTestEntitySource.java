package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

public class EolTraitReleaseTestEntitySource extends TestEntitySource<EolTraitReleaseName, EolTraitRelease> {

    public EolTraitReleaseTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-trait-releases.json");
    }
}
