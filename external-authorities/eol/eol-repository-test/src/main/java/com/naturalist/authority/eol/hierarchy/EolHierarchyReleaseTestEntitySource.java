package com.naturalist.authority.eol.hierarchy;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

public class EolHierarchyReleaseTestEntitySource extends TestEntitySource<EolReleaseName, EolHierarchyRelease> {

    public EolHierarchyReleaseTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-releases.json");
    }
}
