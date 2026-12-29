package com.naturalist.vertebrates.reptile;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.vertebrates.ReptileBirthId;
import com.naturalist.vertebrates.VertebrateSubjectConstraints;

import java.util.List;

public class ReptileBirthTestEntitySource extends TestEntitySource<ReptileBirthId, ReptileBirth> {

    public ReptileBirthTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/reptile-births.json");
    }

    @Override
    protected List<UniqueConstraint<ReptileBirth>> uniqueConstraints() {
        return VertebrateSubjectConstraints.oneFactPerSubject();
    }

    @Override
    protected List<ForeignKeyConstraint<ReptileBirth, ?>> foreignKeyConstraints() {
        return VertebrateSubjectConstraints.foreignKeys();
    }
}
