package com.naturalist.arachnids;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class ArachnidSpeciesTestEntitySource extends TestEntitySource<ArachnidSpeciesName, ArachnidSpecies> {

    public ArachnidSpeciesTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("arachnids/arachnid-species.json");
    }

    @Override
    protected List<ForeignKeyConstraint<ArachnidSpecies, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "genusName",
                ArachnidSpecies::genusName,
                ArachnidGenusTestEntitySource.class));
    }
}
