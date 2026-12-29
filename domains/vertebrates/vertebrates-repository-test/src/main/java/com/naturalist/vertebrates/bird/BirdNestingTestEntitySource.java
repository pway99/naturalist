package com.naturalist.vertebrates.bird;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.vertebrates.BirdNestingId;
import com.naturalist.vertebrates.VertebrateSubjectConstraints;

import java.util.List;

public class BirdNestingTestEntitySource extends TestEntitySource<BirdNestingId, BirdNesting> {

    public BirdNestingTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/bird-nestings.json");
    }

    @Override
    protected List<UniqueConstraint<BirdNesting>> uniqueConstraints() {
        return VertebrateSubjectConstraints.oneFactPerSubject();
    }

    @Override
    protected List<ForeignKeyConstraint<BirdNesting, ?>> foreignKeyConstraints() {
        return VertebrateSubjectConstraints.foreignKeys();
    }
}
