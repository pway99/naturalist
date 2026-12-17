package com.naturalist.plants;

import com.naturalist.data.ForeignKeyConstraint;
import java.util.function.Function;
import com.naturalist.data.UniqueConstraint;
import com.naturalist.data.NaturalistDatabase;
import com.naturalist.data.TestEntitySource;

import java.util.List;

public class PlantGenusTestEntitySource extends TestEntitySource<PlantGenusName, PlantGenus> {

    public PlantGenusTestEntitySource(NaturalistDatabase database) {
        super(database);
        loadFile("plants/plant-genera.json");
    }

    @Override
    protected List<ForeignKeyConstraint<PlantGenus, ?>> foreignKeyConstraints() {
        return List.of(ForeignKeyConstraint.of(
                "familyName",
                PlantGenus::familyName,
                PlantFamilyTestEntitySource.class));
    }

    /** A page names one genus, as the rdbms unique index on plant_genus.eol_page_id holds it; many ranks have none. */
    @Override
    protected List<UniqueConstraint<PlantGenus>> uniqueConstraints() {
        return List.of(new UniqueConstraint<>() {
            @Override
            public String name() {
                return "eolPage";
            }

            @Override
            public Function<PlantGenus, ?> valueFunction() {
                return PlantGenus::eolPage;
            }
        });
    }
}
