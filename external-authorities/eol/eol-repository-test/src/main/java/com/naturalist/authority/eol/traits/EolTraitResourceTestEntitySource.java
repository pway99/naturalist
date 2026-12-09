package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

public class EolTraitResourceTestEntitySource extends TestEntitySource<EolResourceName, EolResource> {

    public EolTraitResourceTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-trait-resources.json");
    }
}
