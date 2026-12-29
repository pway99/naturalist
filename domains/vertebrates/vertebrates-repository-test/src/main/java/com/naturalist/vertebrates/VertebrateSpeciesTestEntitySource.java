package com.naturalist.vertebrates;

import com.naturalist.data.ForeignKeyConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;
import com.naturalist.data.UniqueConstraint;

import java.util.List;
import java.util.function.Function;

public class VertebrateSpeciesTestEntitySource extends TestEntitySource<VertebrateSpeciesName, VertebrateSpecies> {

    public VertebrateSpeciesTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("vertebrates/vertebrate-species.json");
    }

    @Override
    protected List<ForeignKeyConstraint<VertebrateSpecies, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "genusName",
                VertebrateSpecies::genusName,
                VertebrateGenusTestEntitySource.class));
    }

    /** An EOL page names one rank of a kind, as the table's unique index holds it; a rank may have none. */
    @Override
    protected List<UniqueConstraint<VertebrateSpecies>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<VertebrateSpecies, ?> valueFunction() {
                return VertebrateSpecies::eolPage;
            }
        });
    }
}
