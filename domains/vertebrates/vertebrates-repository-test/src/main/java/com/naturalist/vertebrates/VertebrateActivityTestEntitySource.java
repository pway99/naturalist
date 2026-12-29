package com.naturalist.vertebrates;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;

public class VertebrateActivityTestEntitySource extends TestEntitySource<VertebrateActivityId, VertebrateActivity> {

    public VertebrateActivityTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/vertebrate-activities.json");
    }

    @Override
    protected List<UniqueConstraint<VertebrateActivity>> uniqueConstraints() {
        return VertebrateSubjectConstraints.oneFactPerSubject();
    }

    @Override
    protected List<ForeignKeyConstraint<VertebrateActivity, ?>> foreignKeyConstraints() {
        return VertebrateSubjectConstraints.foreignKeys();
    }
}
