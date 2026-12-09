package com.naturalist.authority.eol.traits;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class EolInheritedTraitTestEntitySource extends TestEntitySource<EolInheritedTraitName, EolInheritedTrait> {

    public EolInheritedTraitTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("eol/eol-inherited-traits.json");
    }

    @Override
    protected List<ForeignKeyConstraint<EolInheritedTrait, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "trait",
                EolInheritedTrait::trait,
                EolTraitTestEntitySource.class));
    }
}
