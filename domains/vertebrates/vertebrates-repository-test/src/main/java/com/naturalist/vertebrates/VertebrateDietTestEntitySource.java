package com.naturalist.vertebrates;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;

public class VertebrateDietTestEntitySource extends TestEntitySource<VertebrateDietId, VertebrateDiet> {

    public VertebrateDietTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/vertebrate-diets.json");
    }

    @Override
    protected List<UniqueConstraint<VertebrateDiet>> uniqueConstraints() {
        return VertebrateSubjectConstraints.oneFactPerSubject();
    }

    @Override
    protected List<ForeignKeyConstraint<VertebrateDiet, ?>> foreignKeyConstraints() {
        return VertebrateSubjectConstraints.foreignKeys();
    }
}
