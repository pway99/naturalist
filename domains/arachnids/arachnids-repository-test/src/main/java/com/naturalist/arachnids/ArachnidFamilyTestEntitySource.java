package com.naturalist.arachnids;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class ArachnidFamilyTestEntitySource extends TestEntitySource<ArachnidFamilyName, ArachnidFamily> {

    public ArachnidFamilyTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-families.json");
    }

    @Override
    protected List<ForeignKeyConstraint<ArachnidFamily, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "orderName",
                ArachnidFamily::orderName,
                ArachnidOrderTestEntitySource.class));
    }
}
