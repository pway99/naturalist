package com.naturalist.vertebrates.reptile;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.vertebrates.ReptileVenomId;
import com.naturalist.vertebrates.VertebrateSubjectConstraints;

import java.util.List;

public class ReptileVenomTestEntitySource extends TestEntitySource<ReptileVenomId, ReptileVenom> {

    public ReptileVenomTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/reptile-venoms.json");
    }

    @Override
    protected List<UniqueConstraint<ReptileVenom>> uniqueConstraints() {
        return VertebrateSubjectConstraints.oneFactPerSubject();
    }

    @Override
    protected List<ForeignKeyConstraint<ReptileVenom, ?>> foreignKeyConstraints() {
        return VertebrateSubjectConstraints.foreignKeys();
    }
}
