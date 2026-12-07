package com.naturalist.arachnids;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class ArachnidGenusTestEntitySource extends TestEntitySource<ArachnidGenusName, ArachnidGenus> {

    public ArachnidGenusTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-genera.json");
    }

    @Override
    protected List<ForeignKeyConstraint<ArachnidGenus, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "familyName",
                ArachnidGenus::familyName,
                ArachnidFamilyTestEntitySource.class));
    }
}
