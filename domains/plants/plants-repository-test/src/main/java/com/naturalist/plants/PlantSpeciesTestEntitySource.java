package com.naturalist.plants;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class PlantSpeciesTestEntitySource extends TestEntitySource<PlantSpeciesName, PlantSpecies> {

    public PlantSpeciesTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("plants/plant-species.json");
    }

    @Override
    protected List<ForeignKeyConstraint<PlantSpecies, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "genusName",
                PlantSpecies::genusName,
                PlantGenusTestEntitySource.class));
    }

    /** A page names one species, as the rdbms unique index on plant_species.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<PlantSpecies>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<PlantSpecies, ?> valueFunction() {
                return PlantSpecies::eolPage;
            }
        });
    }
}
