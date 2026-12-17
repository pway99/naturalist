package com.naturalist.arachnids;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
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

    /** A page names one species, as the rdbms unique index on arachnid_species.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<ArachnidSpecies>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<ArachnidSpecies, ?> valueFunction() {
                return ArachnidSpecies::eolPage;
            }
        });
    }
}
