package com.naturalist.authority.eol.traits;

import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

public class EolTermTestEntitySource extends TestEntitySource<EolTermName, EolTerm> {

    public EolTermTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-terms.json");
    }
}
